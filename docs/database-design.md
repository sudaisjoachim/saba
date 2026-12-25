# Saba API Database Design

PostgreSQL schema, Flyway migrations, and transaction-local audit context.

| Property | Value |
|---|---|
| Database | PostgreSQL 16+ |
| Migration tool | Flyway |
| Persistence | Spring Data JPA / Hibernate |
| Schema mode | `ddl-auto: validate`, `open-in-view: false` |
| Client scope | Android kiosks and Web QR ordering |
| Deployment model | Multi-branch restaurant ordering |
| Status | Initial database design baseline |
| Date | 23 December 2026 |

This design is an initial baseline. Pricing, session/payment state rules, audit retention, provider certification, and production database permissions must be reviewed with the business and operations owners before production use.

## 1. Principles

- Use UUID primary keys for domain entities and `BIGINT GENERATED ALWAYS AS IDENTITY` for high-volume append/line tables.
- Store prices and payments as `NUMERIC(10,2)`, rates as `NUMERIC(5,4)`, and timestamps as `TIMESTAMPTZ`.
- Use `VARCHAR` status fields with `CHECK` constraints rather than PostgreSQL enums.
- Snapshot item names, unit prices, tax rates, and selected modifiers onto order lines.
- Treat Flyway as the only schema DDL source. Never edit a migration after it has been applied to a shared database.
- Hibernate validates the migrated schema and does not create or update it.

## 2. Relationships

```text
restaurants 1---N dining_tables
restaurants 1---N menu_categories 1---N menu_items 1---N modifier_groups
restaurants 1---N table_sessions N---1 dining_tables
table_sessions 1---N order_items N---1 menu_items
restaurants 1---N restaurant_payment_providers
table_sessions 1---N payments 1---N fiscal_submissions
audit_logs: append-oriented history populated by database triggers
```

Composite unique keys and foreign keys enforce that menu items belong to the same restaurant as their category, and sessions belong to the same restaurant as their dining table.

## 3. Migrations

Migrations live in `src/main/resources/db/migration/` and run in order:

| Version | File | Contents |
|---|---|---|
| V1 | `V1__create_restaurants_and_tables.sql` | Restaurants and dining tables |
| V2 | `V2__create_menu_catalog.sql` | Categories, menu items, and modifier groups |
| V3 | `V3__create_sessions_and_orders.sql` | Table sessions and order lines |
| V4 | `V4__create_payments.sql` | Payment records and idempotency key |
| V5 | `V5__create_audit_logs.sql` | Audit table and row-change function |
| V6 | `V6__attach_audit_triggers.sql` | Triggers for menu items, sessions, order lines, and payments |
| V7 | `V7__add_payment_providers_and_fiscal_submissions.sql` | Country/tax codes, multiple branch payment providers, asynchronous fiscal queue |
| V8 | `V8__require_explicit_restaurant_country_and_fiscal_provider.sql` | Require jurisdiction and fiscal provider when creating new branches |
| V9–V14 | Subsequent migrations | Order submissions, receipt settings, hours, receipts, outbox, and table QR credentials |
| V15 | `V15__consistent_audit_and_timestamps.sql` | Database-managed update timestamps and expanded audit coverage |
| V16 | `V16__redact_additional_audit_payloads.sql` | Exclude additional integration payloads from new audit snapshots |

The V1 migration provisions `pgcrypto` for `gen_random_uuid()`. The Flyway database role must be allowed to create the extension, or the extension must be provisioned by an administrator before migration.

## 4. Schema details

### Restaurants and dining tables

Restaurants store currency, default tax rate and timezone. Dining tables are unique by restaurant and table number and keep a `qr_token_version` for QR revocation. Active table lookup is supported by a partial index.

### Menu catalog

Menu categories and items are branch-scoped. A composite foreign key prevents an item from referencing another restaurant's category. Prices use fixed-precision decimals; `tax_rate` may be null to inherit restaurant policy. Modifier choices are stored in JSONB and must be validated by the application. Persist the selected modifiers and their exact price deltas in immutable order snapshots.

The current schema stores one `name` and `description` on each menu item. A normalized multilingual translation table is a future migration when the localized catalog contract is finalized.

### Sessions and order lines

Sessions snapshot their tax rate. A partial unique index allows at most one session per table in `OPEN`, `BILLED`, or `REQUESTED`; confirm whether `PAID` should also block turnover. Order lines retain the item name, unit price, tax rate, quantity, client source, modifiers, and workflow status at submission.

### Payments

Each restaurant can enable multiple payment provider codes through `restaurant_payment_providers`; provider credentials belong in environment-specific secret storage, not PostgreSQL or source control. Payment rows snapshot the selected `provider_code`, include a `MOBILE_MONEY` method and allow `PROCESSING` for asynchronous confirmations. The globally unique idempotency key must be reused with the gateway where supported. Split-payment and partial-refund rules remain open decisions.

### Fiscal integrations

`restaurants.country_code` identifies the jurisdiction; `fiscal_provider_code` selects the branch's fiscal adapter (for example `RRA_VSDC`, `RRA_OSDC`, `EXTERNAL_POS`, or `NONE`). Existing rows are backfilled to Japan/`NONE` by V7, but V8 removes those defaults so new branches must explicitly select their country and fiscal path. Menu `tax_code` is optional and is copied onto `order_items` so historical order lines retain the tax classification used at checkout.

`fiscal_submissions` is a durable, idempotent work queue for fiscal receipts. Create its row in the same transaction as the business event that requires a receipt. Workers claim due rows, submit outside the database transaction, and persist the provider receipt number, SDC ID, signature, QR payload, response, and retry schedule. `claimed_until` supports recovering work after a worker crash. The table stores payloads, not provider credentials; redact personal/payment data that is not required by the fiscal protocol.

This schema is a generic integration boundary, not a certified Rwanda EBM implementation. RRA VSDC/OSDC request formats, offline rules, fiscal sequencing, certification, and whether an existing POS already reports invoices must be confirmed with the approved provider. Avoid submitting the same sale through both an existing POS and Saba.

### Audit records

`audit_logs` records before/after JSON images and changed column names for business tables. Receipt settings use `restaurant_id` as their row key; other audited tables use `id`. From V16, the audit function excludes QR token hashes, idempotency keys, request hashes, provider signatures, QR payloads and integration payloads from new audit snapshots. It does not rewrite existing audit records. Other snapshots may contain personal or financial data, so restrict access and establish retention and redaction policies before production. Restrict application-role access to append/read operations; use a separate migration owner role.

Database triggers update `updated_at` on changes to mutable business records, including direct SQL updates. Creation defaults and these triggers apply going forward; pre-V15 `updated_at` values are not reliable evidence of the last edit. Historical receipt-settings creation times and historical update times for modifier groups and operating-hours records were not recorded and remain null until known through a new insert or update. Immutable order submissions and issued receipts retain creation/issuance timestamps rather than a general update timestamp.

## 5. Audit actor context

The audit function reads `app.actor_type`, `app.actor_id`, and `app.request_id` using `current_setting`. `AuditContextSetter` writes them with PostgreSQL `set_config(..., TRUE)`, making the values transaction-local so pooled connections do not leak actor context across transactions.

Call `setActor` at the start of modifying `@Transactional` service methods that change audited rows. `JdbcTemplate` and JPA must use the same `DataSource` and transaction manager, and the setter must execute before the audited writes on the transaction-bound connection. Use actor types such as `STAFF_JWT`, `KIOSK_TOKEN`, `QR_SESSION`, or `SYSTEM`.

## 6. Operational and review notes

- Determine retention, access controls, and handling of existing audit snapshots separately; V15 does not purge or rewrite historical audit data.
- Confirm session state transitions, whether `PAID` blocks a new session, split/partial payments, and payment idempotency scope.
- Define modifier `price_delta` precision and persist the full price/modifier snapshot at order submission.
- Confirm which tax codes, provider IDs, fiscal receipt lifecycle, and payment confirmation callbacks apply in each country. Do not mark a session paid until the configured payment flow confirms completion.
- Support multiple payment providers with `restaurant_payment_providers`; do not store gateway credentials in that table.
- The fiscal submission queue is not the kitchen/POS outbox; add a separate transactional outbox if order delivery to other downstream systems requires durable retries.
- The order schema currently does not enforce that an order line's menu item belongs to the same restaurant as its session; add a denormalized restaurant key and composite constraints if the database must enforce this invariant.
- Apply least-privilege database roles. Revoke `UPDATE` and `DELETE` on `audit_logs` from the application role.
- Define audit/order/payment retention and archival. Evaluate time partitioning and cold storage as audit volume grows.
- Test migrations and trigger behavior on PostgreSQL 16+, including actor-context rollback and connection reuse.
- Use UTC for persisted timestamps and the restaurant timezone for display and time-based business rules.

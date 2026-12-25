# Frontend API contract and delivery plan

Status: agreed working defaults; implemented routes are distinguished from target routes below. This contract is the source of truth for the customer, employee, management, and integration frontends until product decisions change.

## Product and security defaults

1. **Customers are anonymous dine-in guests.** No customer account, profile, or identity API is required for the first release.
2. **A table QR is a shared capability credential.** It identifies one restaurant/table and authorizes guests physically able to scan it to open or access that table's active session. A table UUID alone is never authorization. Generate an opaque 256-bit random token per table, store only its SHA-256 digest, and return the raw token only during initial provisioning/rotation. Increment the existing `qr_token_version` on rotation so old credentials are revoked. Put the token in the QR app URL fragment (not its query string, which is sent to web-server logs); the frontend extracts it and sends it only in the `X-Table-Token` request header, never in API URLs, request bodies, response logs, or audit fields. A guest credential is valid for session history and the receipt for that table; it cannot access another table.
3. **QR bootstrap is a release gate.** Every active table needs a securely provisioned QR credential before guest session opening is enabled. QR creation/rotation is a manager operation; no unauthenticated endpoint may reveal or rotate credentials. The current schema has `qr_token_version`, but the credential issuance/rotation and validation API is not implemented. Do not treat an undocumented UUID or token format as production-ready.
4. **Staff authenticate with restaurant-scoped OIDC/JWT identities.** The API validates issuer/audience and maps a signed `restaurant_roles` claim keyed by restaurant UUID to `EMPLOYEE`, `MANAGER`, or `OWNER`. `EMPLOYEE` can handle orders and in-person payments. `MANAGER` adds restaurant configuration and menu/table management. `OWNER` adds staff and role administration. A valid identity for one restaurant must not operate another restaurant. `sourceClient` is reporting metadata, never identity. Deployment must configure the OIDC issuer/audience and signing keys before exposing staff routes; staff identity lifecycle may be delegated to the IdP.
5. **Guests may browse, order, follow order status, and view the receipt for their table.** Guest payment is not enabled by the current payment implementation: it records a payment as completed without a provider authorization/capture flow. Employees may record cash or externally confirmed in-person payments. Split payments are allowed for staff; overpayment is rejected. Online guest payment requires a provider-backed payment-intent flow and verified asynchronous completion before the session becomes paid or a receipt is issued.
6. **Integrations use separate per-restaurant credentials**, not guest QR credentials or staff JWTs. Kitchen/POS acknowledgements and retries must be authenticated and scoped.
7. **Fail closed.** Management, staff, payment, receipt, and integration operations must not be publicly reachable in any profile. Local developer convenience must not bypass authorization tests for protected routes.
8. **Employees use an in-app restaurant queue.** External POS delivery is an optional adapter, not the only way staff can see orders. The queue shows live session/order/item states and supports the existing order transitions.
9. **Cancellation and settlement are conservative for the first release.** An employee may cancel an item until it is `SERVED`, including after it reaches `KITCHEN`; cancellation reason is not required in V1, but actor and request ID are audited. Refunds, voids, and reopening paid sessions are out of scope until provider reconciliation is designed. Do not expose routes that imply those actions are supported.
10. **Receipts are JSON/API-only in V1.** PDF, email, and fiscal submission are separate features; do not imply they exist in the customer or employee UI.

## Current route inventory

`Implemented` means a controller/service currently exists; it does not imply that authorization is production-ready.

| Actor | Current API | Contract status |
|---|---|---|
| Public guest | `GET /api/v1/restaurants/{restaurantId}/menu` | Implemented; public read. |
| Public guest | `GET /api/v1/restaurants/{restaurantId}/hours` | Implemented; public read. |
| Guest | `POST /api/v1/restaurants/{restaurantId}/tables/{tableId}/sessions` | Implemented, but UUID-only and must require the table QR capability before production. |
| Guest | `POST /api/v1/sessions/{sessionId}/orders` | Implemented with server pricing and idempotency; must validate table capability before any idempotent replay. |
| Guest/staff read | `GET /api/v1/sessions/{sessionId}/orders` | Implemented; target guest reads require table capability, staff reads require staff role. |
| Staff | `PATCH /api/v1/sessions/{sessionId}/orders/{submissionId}/items/{itemId}/status`; `POST .../items/{itemId}/cancel` | Implemented; target is `EMPLOYEE+` scoped to the session restaurant. |
| Staff | `POST /api/v1/sessions/{sessionId}/payments` | Implemented as immediate payment recording; target is employee-only until provider-backed guest payment exists. |
| Guest/staff read | `GET /api/v1/sessions/{sessionId}/receipt`; `GET /api/v1/receipts/{receiptId}` | Implemented; target guest access requires the table capability, including receipt-ID lookup. Staff access is role-scoped. |
| Manager | `GET/PUT /api/v1/restaurants/{restaurantId}/hours` and hours exception routes | Implemented; writes require `MANAGER+`. |
| Manager | `GET/PUT /api/v1/restaurants/{restaurantId}/receipt-settings` | Implemented; require `MANAGER+`. |
| Kitchen/POS | `GET .../integration`, acknowledgement and retry routes; outbound dispatch | Implemented; docs/authentication are incomplete. Target uses integration credentials scoped to restaurant. |

## Required frontend APIs not implemented

### Guest QR flow

- `POST /api/v1/restaurants/{restaurantId}/tables/{tableId}/qr-token/rotate` (manager) securely provisions/rotates the QR credential and returns the raw value once with a QR app URL whose fragment carries the token. It must never be retrievable later.
- Require `X-Table-Token` on session open, guest order submit/list, checkout summary, and receipt reads. Resolve the session's restaurant/table and validate the credential before data access or any idempotent replay. Payment recording requires a restaurant-scoped employee JWT and does not accept guest QR authorization.
- `GET /api/v1/restaurants/{restaurantId}/tables/{tableId}/sessions/active` (table credential) returns the existing `OPEN`, `BILLED`, or `REQUESTED` session for scan/resume, or `404` if there is none. With a valid table credential, a repeated open returns the existing session (`200`) rather than exposing an uncredentialed conflict; only the request that creates the session returns `201`.
- Preserve guest receipt access for the same table after payment, but reject new orders/payments for a paid/closed session. A rotated QR revokes guest access to all older sessions at that table; manager support procedures must account for that.
- A checkout summary endpoint such as `GET /api/v1/sessions/{sessionId}/checkout` returning currency, order total, paid total, remaining balance, and payment availability. Do not accept client-calculated totals.
- Provider-backed guest payment intents and verified provider callbacks before enabling online guest payment.

### Employee operations

- Restaurant-scoped active session/table queue, with pagination/filtering (for example `GET /api/v1/restaurants/{restaurantId}/sessions?status=OPEN,BILLED`).
- Session detail and payment history/balance for an employee; explicit bill/checkout request if the workflow needs it.
- Employee sign-in/token validation is supplied by the selected OIDC provider; API authorization maps claims to restaurant membership and `EMPLOYEE`, `MANAGER`, or `OWNER` roles.
- Employees may cancel up to (but not including) `SERVED`, including `KITCHEN`; no reason field is required in V1. Persist the authenticated employee identity and request ID in audit records.

### Management operations

- Table list/create/update/deactivate and QR provisioning/rotation.
- Menu category/item/modifier create/update/deactivate and availability changes.
- Staff invitations/membership/role management for `OWNER` (or an external identity-admin workflow documented as out of scope).
- Restaurant-wide operational reporting/order queue and payment/refund/void policies.

### Kitchen/POS and receipts

- The in-house kitchen/employee UI consumes the restaurant-scoped employee queue. External POS delivery is an optional parallel adapter; authenticate acknowledgement/retry and document provider configuration, payload, backoff, and operational recovery.
- Receipt retrieval currently returns JSON. PDF/download/email delivery and fiscal submission are not implemented; add only when a channel/format requirement is chosen.

## Implementation sequence and acceptance criteria

### P0 — Guest QR capability and secure session lifecycle

1. Provision 256-bit per-table random credentials for existing and newly created tables, store only SHA-256 verifiers, and increment `qr_token_version` on rotation.
2. Require the credential to open a session and to read/write that session's guest resources. Never disclose it in ordinary session/order/payment/receipt DTOs.
3. Provide an authorized resume path for an active session; define what happens when a session is billed, paid, or closed.
4. Authorize before returning not-found/data or replaying idempotent order/payment responses; reject cross-table credentials consistently.
5. Test absent, malformed, wrong-table, rotated/revoked, valid, and valid-after-payment credentials; verify unauthorized requests cannot create data or retrieve receipts.

### P1 — Staff identity and restaurant scoping

1. Configure OIDC resource-server validation and document required issuer/audience/claim mapping.
2. Add method/route authorization: employee operations require `EMPLOYEE+`; settings/menu/table writes require `MANAGER+`; role administration requires `OWNER`.
3. Default deny for all non-public routes in local, UAT, and production; add explicit test-only credentials rather than a `permitAll` protected-route path.
4. Test no token, invalid/expired token, insufficient role, wrong restaurant, and valid role for each route group.

### P2 — Employee/management frontend completeness

Implement the restaurant queue/session detail, checkout summary/payment history, menu/table CRUD, QR lifecycle UI contract, and owner staff administration. Include pagination, sorting, validation errors, idempotency, audit identity, and lifecycle transitions in OpenAPI and integration tests.

### P3 — Guest online payments and operational integrations

Implement provider-backed payment intents/callback verification, idempotent webhook handling, reconciliation/refund semantics, and only then enable guest online payment. Authenticate and scope Kitchen/POS callbacks/retries; document delivery and support procedures.

## Implementation status update

Implemented in the current codebase:

- Guest table QR provisioning/rotation, session resume, guest order/receipt authorization, and employee JWT restaurant-role checks.
- Fail-closed protected-route security for local/UAT/prod with public menu/hours/session guest allowlists.
- Checkout summary: `GET /api/v1/sessions/{sessionId}/checkout`.
- Employee restaurant session queue/detail and payment-history routes.
- Employee restaurant order queue: `GET /api/v1/restaurants/{restaurantId}/orders`.
- Manager table list/create/update: `GET/POST/PUT /api/v1/restaurants/{restaurantId}/tables[/...]`.
- Manager menu category/item create/update routes under `/api/v1/restaurants/{restaurantId}/menu`.
- Manager menu administration reads: `GET /api/v1/restaurants/{restaurantId}/menu/categories` and `GET /api/v1/restaurants/{restaurantId}/menu/items` include inactive categories and unavailable items. Existing `PUT` routes restore them using `active` or `available`. Table listing already includes inactive tables.
- Table, menu administration, and receipt-settings responses expose creation and update timestamps. `createdAt` for receipt settings predating V15 can be null; pre-V15 update timestamps may not reflect the last historical change.

UAT cleanup and an audit-history API are not implemented. Retention and deletion of UAT financial and audit records require a separate approved policy.

External/launch-dependent slices:

- Staff membership/roles remain delegated to the configured OIDC IdP. The API trusts `restaurant_roles[restaurantId]`; no local password/user database is created.
- Guest provider-backed payments, refund/void APIs, and payment webhooks require a provider contract and secrets.
- Kitchen/POS credentials, provider callback authentication, and PDF/fiscal delivery require provider-specific secrets and certificates.

## Release checklist (no implicit omissions)

- [ ] QR credentials securely provisioned for every table and rotatable/revocable; active-session scan resumes safely.
- [ ] Public route allowlist is explicit; every other route fails closed outside and inside local tests.
- [ ] Guest capability scope is table-bound and checked before reads, writes, and idempotency replay.
- [ ] Staff identity, restaurant membership, role matrix, and audit actor are enforced and tested.
- [ ] Guest and staff payment policies are distinct; no unverified payment can mark a session paid or issue a receipt.
- [ ] Menu/table/staff administration routes have owners, authorization, validation, and frontend contracts—or are explicitly out of scope for launch.
- [ ] Kitchen/POS authentication, payload, retries, acknowledgement, and recovery are documented and tested.
- [ ] OpenAPI, `docs/api.md`, frontend contract types, and integration tests match actual behavior.
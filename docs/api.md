# API

Base path: `/api/v1`

The actor-by-actor route matrix, agreed access/payment defaults, missing frontend APIs, and release checklist are tracked in [the frontend API contract](frontend-api-contract.md).

## Local API documentation and security

With the `local` profile active, Swagger UI is available at `/swagger-ui/index.html` and the OpenAPI document at `/v3/api-docs`. The local profile permits all requests for development; no JWT, table QR capability, or route-role authorization is implemented yet. Other profiles do not use this permissive security configuration, but their framework-default authentication is not a configured staff identity or authorization model.

The shared error handler returns the documented error envelope for not-found, validation, invalid-parameter, duplicate-request, invalid-state, provider, and unexpected errors.

## Persisted state values

The Java session, order-item, payment, and fiscal status enums match the CHECK constraints in the existing migrations. Order items follow `PENDING → SUBMITTED → KITCHEN → SERVED`; cancellation is allowed before `SERVED`.

The existing schema has no persisted dining-table status, and provider codes are free-form strings rather than CHECK-constrained enums. Table status and provider enum modeling are therefore deferred while V1–V8 remain unchanged.

## Pricing rules

`MoneyCalculator` treats menu prices as tax-exclusive, adds modifier deltas per unit, and rounds each line's tax using `HALF_UP` at the ISO currency's minor-unit precision. Order totals aggregate the rounded line taxes by tax code. Callers must resolve an item's tax rate (including any restaurant default) before calculation.

## Restaurant menu

Managers can use `GET /api/v1/restaurants/{restaurantId}/menu/categories` and
`GET /api/v1/restaurants/{restaurantId}/menu/items` to list all categories and items,
including inactive or unavailable records. The existing category and item `PUT` routes
can restore them using `active` and `available`. Table administration `GET` also
includes inactive tables. These management responses include `createdAt` and
`updatedAt`; values predating V15 are subject to the limitations in
[the database design](database-design.md).

`GET /api/v1/restaurants/{restaurantId}/menu` is public and returns the restaurant currency and its active menu categories. Each category contains only available items, ordered by `sortOrder`; each item includes its price, tax metadata, and modifier groups with their stored options.

```json
{
  "restaurantId": "b7f1c2d0-4a11-4b2e-9c01-123456789abc",
  "currencyCode": "RWF",
  "categories": [
    {
      "id": "ef04cd23-12d1-4dcf-9f4e-9cf220741abc",
      "name": "Main dishes",
      "sortOrder": 1,
      "items": [
        {
          "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
          "sku": "RICE-01",
          "name": "Rice bowl",
          "description": "Steamed rice with vegetables",
          "imageUrl": null,
          "price": 2500.00,
          "taxCode": "A",
          "taxRate": 0.1800,
          "modifierGroups": [
            {
              "id": "e1a2b3c4-5678-90ab-cdef-111111111111",
              "name": "Spice level",
              "minSelect": 1,
              "maxSelect": 1,
              "options": [
                { "label": "Mild" }
              ]
            }
          ]
        }
      ]
    }
  ]
}
```

An unknown restaurant returns HTTP `404` using the standard error envelope, with code `RESTAURANT_NOT_FOUND`. Invalid UUID path parameters return HTTP `400`. Menu text is returned as stored; localized translations are not yet represented in the current schema.

Modifier `options` are returned as their stored JSONB value. The database does not yet constrain their shape, so clients should not rely on option fields until that contract is finalized.

## Open a table session

`POST /api/v1/restaurants/{restaurantId}/tables/{tableId}/sessions` opens a session for an active table. The same contract can be called by the QR web client and a physical kiosk/tablet client. `guestCount` is optional and, when supplied, must be positive.

```json
{ "guestCount": 3 }
```

The API responds with HTTP `201` and a session identifier, `OPEN` status, guest count, opening time, and the restaurant tax rate captured as an immutable session snapshot. Unknown or inactive restaurants return `404` (`RESTAURANT_NOT_FOUND`); missing, mismatched, or inactive tables return `404` (`TABLE_NOT_FOUND`). A second active session for the same table returns `409` (`ACTIVE_SESSION_EXISTS`). Invalid guest counts return `400` (`VALIDATION_FAILED`). An optional `X-Request-Id` header is recorded in the audit context.

This endpoint currently identifies a table by its UUID only. QR-token issuance/validation is not implemented; do not treat a table UUID or QR URL as authorization for a production ordering flow. The target capability and provisioning contract is defined in [the frontend API contract](frontend-api-contract.md).

## Submit an order round

`POST /api/v1/sessions/{sessionId}/orders` accepts up to 50 order lines for an open session. Each line contains a menu item UUID, quantity from 1 to 100, optional notes, and optional selections identified by modifier group UUID and option code. The required `Idempotency-Key` header must be 1–128 characters and is scoped to the session.

```json
{
  "sourceClient": "WEB_QR",
  "items": [
    {
      "menuItemId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
      "quantity": 2,
      "modifiers": [
        { "groupId": "e1a2b3c4-5678-90ab-cdef-111111111111", "optionCode": "EXTRA_TOFU" }
      ]
    }
  ]
}
```

The server resolves only currently available items in the session's restaurant, validates modifier group membership and each group's configured selection bounds, and calculates prices/tax using the server-side menu data and session tax snapshot. Client prices and totals are not accepted. Modifier options used for ordering must have unique `code` values and valid `label` and non-negative numeric `price_delta` fields. The response is HTTP `201`, with a submission/round ID, item snapshots, `PENDING` status, currency, and calculated subtotal, tax, and total. `PENDING` means accepted and persisted; a Kitchen/POS outbox dispatcher is implemented, but production delivery configuration and integration authorization remain incomplete.

Repeating the same key with the same request replays the stored submission; reusing that key with a different request returns HTTP `409` (`DUPLICATE_REQUEST`). Unknown sessions return `404` (`SESSION_NOT_FOUND`); foreign or unavailable items return `404` (`MENU_ITEM_NOT_FOUND`); invalid selections return `400` (`INVALID_ORDER_REQUEST`); and sessions that are not `OPEN` return HTTP `409` (`INVALID_STATE_TRANSITION`).

`sourceClient` may be `WEB_QR`, `KIOSK`, or `STAFF`, but it is an audit/reporting label supplied by the caller—not authentication. QR/session credentials and authorization remain unimplemented, so this endpoint is not yet a production-secured public ordering flow.

## Order management

`GET /api/v1/sessions/{sessionId}/orders?page=0&size=20` returns paginated order submissions for a session, newest round first. The page size is limited to 100. Each submission includes its line items, status, currency, totals, tax breakdown, and modifier snapshots.

`PATCH /api/v1/sessions/{sessionId}/orders/{submissionId}/items/{itemId}/status` changes a line item using `{"status":"SUBMITTED|KITCHEN|SERVED"}`. Allowed transitions are `PENDING → SUBMITTED → KITCHEN → SERVED`; setting an item to its existing status is idempotent. Invalid transitions return `409 INVALID_STATE_TRANSITION`.

`POST /api/v1/sessions/{sessionId}/orders/{submissionId}/items/{itemId}/cancel` cancels a `PENDING`, `SUBMITTED`, or `KITCHEN` item. Cancellation is idempotent for an already-cancelled item. Items that are already `SERVED` cannot be cancelled. Unknown or mismatched sessions/submissions/items return `404` with `SESSION_NOT_FOUND`, `ORDER_SUBMISSION_NOT_FOUND`, or `ORDER_ITEM_NOT_FOUND`.

All mutations set audit actor context and accept an optional `X-Request-Id`. Until authentication and staff roles are implemented, management mutations are intentionally unprotected and must not be exposed in production.

## Restaurant receipt settings

`GET /api/v1/restaurants/{restaurantId}/receipt-settings` returns the configured legal/branding details for an active restaurant. It returns `404` (`RECEIPT_SETTINGS_NOT_FOUND`) until settings have been created. `PUT` on the same path creates or fully replaces the settings; omitted optional fields are cleared. `legalName` is required. Optional fields include `displayName`, `logoUrl`, address/contact details, header/footer text, and a country-neutral `taxIdentifierLabel`/`taxIdentifier` pair (for example `TIN`/Rwanda's identifier or `Qualified Invoice Registration Number`/Japan's identifier). The identifier is stored as supplied; the API does not impose country-specific tax-number formats.

```json
{
  "legalName": "Saba Dining Ltd",
  "displayName": "Saba",
  "logoUrl": "https://cdn.example.com/brand/logo.webp",
  "taxIdentifierLabel": "TIN",
  "taxIdentifier": "1234567890",
  "addressText": "Kigali, Rwanda",
  "phone": "+250700000000",
  "email": "hello@example.com",
  "website": "https://example.com",
  "headerText": "Welcome",
  "footerText": "Murakoze!"
}
```

The API stores an HTTPS logo URL; it does not upload, fetch, or proxy image files. Use a managed object-storage/CDN URL with appropriate cache/versioning behavior. The endpoint is intended for restaurant managers/admins, but role-based staff authorization is not implemented yet; do not expose it as a production management API until that access control is added. The local profile permits all requests.

These are current settings for future issuance. Payment completion and immutable receipt snapshots are implemented: the issued receipt stores a JSONB snapshot of the settings and exact order lines at the time of full payment, so later branding changes cannot alter a historical receipt.

## Restaurant operating hours

`GET /api/v1/restaurants/{restaurantId}/hours` returns the restaurant's IANA timezone, weekly schedule, `scheduleConfigured`, current `isOpenNow`/`currentStatus`, and exceptions from today through the next 30 days. An unconfigured schedule is closed by default. `PUT` on the same path replaces the whole weekly schedule; provide all seven days, using one `isClosed: true` row for a closed day and one or more intervals for open days. An empty `weeklyHours` array explicitly closes the restaurant every weekday. Up to 56 weekly rows are accepted. Optional `timezone` updates the restaurant timezone; it must be a valid IANA zone.

```json
{
  "timezone": "Africa/Kigali",
  "weeklyHours": [
    { "dayOfWeek": "MONDAY", "isClosed": false, "openTime": "11:00:00", "closeTime": "14:30:00" },
    { "dayOfWeek": "MONDAY", "isClosed": false, "openTime": "17:00:00", "closeTime": "22:00:00" },
    { "dayOfWeek": "TUESDAY", "isClosed": true }
  ]
}
```

Intervals are local wall-clock times in the restaurant timezone. A close time earlier than an open time means the interval crosses midnight; equal open/close times and overlapping intervals are rejected. Weekly updates replace all previous rows atomically.

`POST /api/v1/restaurants/{restaurantId}/hours/exceptions` creates one exception per date. A closure uses `isClosed: true` with no times; special hours use `isClosed: false` and one open/close interval. `DELETE /api/v1/restaurants/{restaurantId}/hours/exceptions/{exceptionDate}` removes that date's exception. An exception overrides that date's weekly intervals. Overnight hours belong to the date they start on, so a next-day closure does not cancel the previous day's overnight spillover. Duplicate exception dates return `409` (`CALENDAR_EXCEPTION_EXISTS`); missing dates return `404` (`CALENDAR_EXCEPTION_NOT_FOUND`).

Both opening a new table session and submitting a new order are blocked with `409` (`RESTAURANT_CLOSED`) when current local hours are closed. Exact idempotent order retries are replayed before checking current hours. GET is intended to be guest-readable and schedule/exception writes are intended for managers/admins, but no route-specific security/role rules are implemented; only the local profile explicitly permits all requests. Configure access control before production. Business-day accounting semantics are deferred.

## Payments and receipts

`POST /api/v1/sessions/{sessionId}/payments` accepts `amount`, `method`, optional `providerCode` and `externalRef`, and requires `Idempotency-Key` (1–64 characters). Methods are `CASH`, `CARD`, `QR_PAY`, `IC_CARD`, `MOBILE_MONEY`, or `OTHER`. `MOBILE_MONEY` requires `providerCode`; client-amount overpayment is rejected. The remaining balance is calculated server-side from order submission totals minus completed payments. Partial payments leave the session `BILLED`; full payment marks it `PAID` and issues an immutable receipt.

The same payment key replayed for the same session returns the original payment. Reuse for another session returns `409 DUPLICATE_REQUEST`. Missing sessions return `404 SESSION_NOT_FOUND`; invalid amounts/provider combinations return `400 INVALID_PAYMENT_REQUEST`; and already-paid/closed sessions return `409 INVALID_STATE_TRANSITION`.

`GET /api/v1/sessions/{sessionId}/receipt` returns the session's issued receipt. `GET /api/v1/receipts/{receiptId}` retrieves a receipt by ID. Both return a snapshot containing restaurant/legal branding, receipt number, payment/session IDs, issue time, order total and final paid amount. Fiscal-provider submission is separate and not yet implemented.

## Kitchen/POS outbox

Order submission atomically creates a `PENDING` outbox event with a stable idempotency key. When `kitchen-pos.dispatch.enabled` is true and `kitchen-pos.base-url` is configured, the dispatcher sends the event to the provider's `/orders` endpoint. A 2xx response acknowledges the event; errors are retried with bounded exponential backoff and the event is marked failed after the attempt limit. Configure provider settings and credentials through deployment secrets; these routes do not yet have integration-specific authentication.

- `GET /api/v1/sessions/{sessionId}/orders/{submissionId}/integration` returns the event status and delivery metadata.
- `POST /api/v1/integrations/kitchen-pos/acknowledgements` accepts `outboxId`, `providerReference`, `acknowledgedAt`, and optional `status` (only `ACKNOWLEDGED` is accepted).
- `POST /api/v1/integrations/kitchen-pos/outbox/{outboxId}/retry` schedules a manual retry.

These are implemented integration operations, not guest or employee frontend routes. Add provider authentication, restaurant scoping, and operational recovery procedures before production exposure.
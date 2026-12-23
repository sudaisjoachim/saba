# API

Base path: `/api/v1`

## Local API documentation and security

With the `local` profile active, Swagger UI is available at `/swagger-ui/index.html` and the OpenAPI document at `/v3/api-docs`. The local profile permits all requests for development; no JWT or session-token authentication is implemented yet. Other profiles do not use this permissive security configuration.

The shared error handler returns the documented error envelope for not-found, validation, invalid-parameter, duplicate-request, invalid-state, provider, and unexpected errors.

## Persisted state values

The Java session, order-item, payment, and fiscal status enums match the CHECK constraints in the existing migrations. Order items follow `PENDING → SUBMITTED → KITCHEN → SERVED`; cancellation is allowed before `SERVED`.

The existing schema has no persisted dining-table status, and provider codes are free-form strings rather than CHECK-constrained enums. Table status and provider enum modeling are therefore deferred while V1–V8 remain unchanged.

## Pricing rules

`MoneyCalculator` treats menu prices as tax-exclusive, adds modifier deltas per unit, and rounds each line's tax using `HALF_UP` at the ISO currency's minor-unit precision. Order totals aggregate the rounded line taxes by tax code. Callers must resolve an item's tax rate (including any restaurant default) before calculation.

## Restaurant menu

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

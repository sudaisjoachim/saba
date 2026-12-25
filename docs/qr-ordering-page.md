# QR table ordering page

The mobile-first Thymeleaf page is served by the Spring Boot application at:

```text
/order/{restaurantId}/{tableId}/{tableNumber}#token={tableToken}
```

Build the printed QR target using the public application URL and the IDs/table number from the table record. The raw token returned once by the authenticated QR-token rotation endpoint goes after `#token=`. The URL fragment is read by the browser and removed from the address bar; browser API requests send the credential only in `X-Table-Token`. The table number is a display label, not an authorization check.

## Guest flow

1. Scan the table QR and choose **Start ordering**.
2. Select and confirm the party size; the page opens or resumes the table session.
3. Enter the numeric menu item code, review the matched item, set its quantity, and add it to the basket.
4. Adjust quantities, add more items if needed, and confirm **Order now**. The API validates the item IDs, availability, and prices, then returns the authoritative total and order round.
5. The confirmation shows the submitted lines and total. **Orders** reloads recent submissions for the active table session.

For printed-number lookup, assign each orderable item a unique numeric `sku` matching the paper menu. The menu API filters unavailable items. Items with required modifier choices are not supported by this first number-entry flow; the page asks the guest to contact staff instead. Optional modifiers are left unselected.

The QR page does not implement staff calling or guest payment. Payment entry remains staff-authorized; do not treat the page's order confirmation as payment confirmation.
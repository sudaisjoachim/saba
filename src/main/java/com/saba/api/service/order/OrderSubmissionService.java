package com.saba.api.service.order;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.KitchenPosOutbox;
import com.saba.api.domain.entity.MenuItem;
import com.saba.api.domain.entity.ModifierGroup;
import com.saba.api.domain.entity.OrderItem;
import com.saba.api.domain.entity.OrderSubmission;
import com.saba.api.domain.entity.Restaurant;
import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.OrderItemStatus;
import com.saba.api.domain.enums.SessionStatus;
import com.saba.api.dto.request.ModifierSelectionRequest;
import com.saba.api.dto.request.OrderLineRequest;
import com.saba.api.dto.request.OrderSubmissionRequest;
import com.saba.api.dto.response.OrderItemResponse;
import com.saba.api.dto.response.OrderSubmissionResponse;
import com.saba.api.dto.response.SelectedModifierResponse;
import com.saba.api.dto.response.TaxBreakdownResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.DuplicateRequestException;
import com.saba.api.exception.InvalidOrderRequestException;
import com.saba.api.exception.InvalidStateTransitionException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.MenuItemRepository;
import com.saba.api.repository.KitchenPosOutboxRepository;
import com.saba.api.repository.OrderItemRepository;
import com.saba.api.repository.OrderSubmissionRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.service.pricing.MoneyCalculator;
import com.saba.api.service.hours.OperatingHoursService;
import com.saba.api.security.GuestTableAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OrderSubmissionService {

    private static final String OPTION_CODE = "code";
    private static final String OPTION_LABEL = "label";
    private static final String OPTION_PRICE_DELTA = "price_delta";
    private static final String MODIFIER_GROUP_ID = "group_id";
    private static final String MODIFIER_GROUP_NAME = "group_name";
    private static final BigDecimal MAX_PERSISTED_AMOUNT = new BigDecimal("999999999999.99");

    private final TableSessionRepository tableSessionRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderSubmissionRepository orderSubmissionRepository;
    private final OrderItemRepository orderItemRepository;
    private final AuditContextSetter auditContextSetter;
    private final MoneyCalculator moneyCalculator;
    private final ObjectMapper objectMapper;
    private final OperatingHoursService operatingHoursService;
    private final KitchenPosOutboxRepository kitchenPosOutboxRepository;
    private final GuestTableAccessService guestTableAccessService;

    public OrderSubmissionService(
            TableSessionRepository tableSessionRepository,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            OrderSubmissionRepository orderSubmissionRepository,
            OrderItemRepository orderItemRepository,
            AuditContextSetter auditContextSetter,
            MoneyCalculator moneyCalculator,
            ObjectMapper objectMapper,
            OperatingHoursService operatingHoursService,
            KitchenPosOutboxRepository kitchenPosOutboxRepository,
            GuestTableAccessService guestTableAccessService
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderSubmissionRepository = orderSubmissionRepository;
        this.orderItemRepository = orderItemRepository;
        this.auditContextSetter = auditContextSetter;
        this.moneyCalculator = moneyCalculator;
        this.objectMapper = objectMapper;
        this.operatingHoursService = operatingHoursService;
        this.kitchenPosOutboxRepository = kitchenPosOutboxRepository;
        this.guestTableAccessService = guestTableAccessService;
    }

    @Transactional
    public OrderSubmissionResponse submit(
            UUID sessionId,
            String rawIdempotencyKey,
            OrderSubmissionRequest request,
            String tableToken,
            String requestId
    ) {
        String idempotencyKey = validateIdempotencyKey(rawIdempotencyKey);
        String requestHash = fingerprint(request);
        guestTableAccessService.requireValidTableToken(tableToken);
        TableSession session = tableSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.SESSION_NOT_FOUND.name(),
                        "Session was not found."
                ));
        guestTableAccessService.requireSessionAccess(session, tableToken);

        var previousSubmission = orderSubmissionRepository
                .findBySessionIdAndIdempotencyKey(sessionId, idempotencyKey);
        if (previousSubmission.isPresent()) {
            OrderSubmission existing = previousSubmission.get();
            if (!existing.getRequestHash().equals(requestHash)) {
                throw new DuplicateRequestException(
                        "This idempotency key was already used with a different order request."
                );
            }
            return toResponse(existing, orderItemRepository.findBySubmissionIdOrderByIdAsc(existing.getId()));
        }

        if (session.getStatus() != SessionStatus.OPEN) {
            throw new InvalidStateTransitionException("Orders can only be added to an open session.");
        }
        operatingHoursService.assertRestaurantOpen(session.getRestaurantId());

        String currencyCode = restaurantRepository.findById(session.getRestaurantId())
                .map(Restaurant::getCurrencyCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RESTAURANT_NOT_FOUND.name(),
                        "Restaurant was not found."
                ));
        Currency currency = Currency.getInstance(currencyCode.trim());

        List<PreparedLine> preparedLines = request.items().stream()
                .map(line -> prepareLine(line, session))
                .toList();
        MoneyCalculator.OrderTotals totals = moneyCalculator.calculateOrder(
                preparedLines.stream().map(PreparedLine::lineInput).toList(),
                currency
        );
        if (totals.total().compareTo(MAX_PERSISTED_AMOUNT) > 0
                || totals.lines().stream().anyMatch(line -> line.total().compareTo(MAX_PERSISTED_AMOUNT) > 0)) {
            throw new InvalidOrderRequestException("Calculated order amount exceeds the supported limit.");
        }

        int roundNumber = orderSubmissionRepository.findLastRoundNumber(sessionId) + 1;
        auditContextSetter.setActor("GUEST", null, requestId);
        OrderSubmission submission = orderSubmissionRepository.saveAndFlush(new OrderSubmission(
                sessionId,
                roundNumber,
                idempotencyKey,
                requestHash,
                request.sourceClient(),
                currencyCode,
                totals.subtotal(),
                totals.taxAmount(),
                totals.total()
        ));

        List<OrderItem> orderItems = new ArrayList<>();
        for (int index = 0; index < preparedLines.size(); index++) {
            PreparedLine prepared = preparedLines.get(index);
            MoneyCalculator.LineAmount amount = totals.lines().get(index);
            orderItems.add(new OrderItem(
                    submission.getId(),
                    sessionId,
                    prepared.menuItem().getId(),
                    roundNumber,
                    request.sourceClient(),
                    prepared.menuItem().getName(),
                    prepared.request().quantity(),
                    prepared.menuItem().getPrice(),
                    prepared.taxRate(),
                    prepared.menuItem().getTaxCode(),
                    prepared.modifiersJson(),
                    prepared.request().notes(),
                    amount.subtotal(),
                    amount.taxAmount(),
                    amount.total()
            ));
        }

        List<OrderItem> savedItems = orderItemRepository.saveAllAndFlush(orderItems);
        saveToOutbox(session, submission, savedItems);
        return toResponse(submission, savedItems);
    }

    private void saveToOutbox(TableSession session, OrderSubmission submission, List<OrderItem> items) {
        if (kitchenPosOutboxRepository.findBySubmissionId(submission.getId()).isPresent()) {
            return;
        }
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("submissionId", submission.getId().toString());
        payload.put("sessionId", session.getId().toString());
        payload.put("restaurantId", session.getRestaurantId().toString());
        payload.put("roundNumber", submission.getRoundNumber());
        payload.put("sourceClient", submission.getSourceClient().name());
        payload.put("total", submission.getTotal().toPlainString());
        ArrayNode itemNodes = payload.putArray("items");
        for (OrderItem item : items) {
            ObjectNode itemNode = objectMapper.createObjectNode();
            itemNode.put("orderItemId", item.getId());
            itemNode.put("menuItemId", item.getMenuItemId().toString());
            itemNode.put("name", item.getItemName());
            itemNode.put("quantity", item.getQuantity());
            itemNode.put("unitPrice", item.getUnitPrice().toPlainString());
            itemNode.put("total", item.getLineTotal().toPlainString());
            itemNode.set("modifiers", item.getModifiersJson());
            if (item.getNotes() != null) {
                itemNode.put("notes", item.getNotes());
            }
            itemNodes.add(itemNode);
        }
        kitchenPosOutboxRepository.saveAndFlush(new KitchenPosOutbox(
                session.getRestaurantId(),
                session.getId(),
                submission.getId(),
                "kitchen-pos:" + submission.getId(),
                null,
                payload,
                Instant.now()
        ));
    }

    private PreparedLine prepareLine(OrderLineRequest line, TableSession session) {
        MenuItem menuItem = menuItemRepository
                .findByIdAndRestaurantIdAndAvailableTrue(line.menuItemId(), session.getRestaurantId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.MENU_ITEM_NOT_FOUND.name(),
                        "Menu item was not found or is unavailable."
                ));

        Map<UUID, ModifierGroup> groupsById = new HashMap<>();
        for (ModifierGroup group : menuItem.getModifierGroups()) {
            groupsById.put(group.getId(), group);
        }

        List<ModifierSelectionRequest> selections = line.modifiers() == null ? List.of() : line.modifiers();
        Map<UUID, List<ModifierSelectionRequest>> selectionsByGroup = new HashMap<>();
        Set<String> uniqueSelections = new HashSet<>();
        for (ModifierSelectionRequest selection : selections) {
            ModifierGroup group = groupsById.get(selection.groupId());
            if (group == null) {
                throw new InvalidOrderRequestException("A modifier group does not belong to the selected menu item.");
            }
            if (!uniqueSelections.add(selection.groupId() + ":" + selection.optionCode())) {
                throw new InvalidOrderRequestException("The same modifier option cannot be selected more than once.");
            }
            selectionsByGroup.computeIfAbsent(selection.groupId(), ignored -> new ArrayList<>()).add(selection);
        }

        ArrayNode modifiersJson = objectMapper.createArrayNode();
        List<BigDecimal> modifierAddOns = new ArrayList<>();
        for (ModifierGroup group : menuItem.getModifierGroups()) {
            List<ModifierSelectionRequest> groupSelections = selectionsByGroup.getOrDefault(group.getId(), List.of());
            int selectedCount = groupSelections.size();
            if (selectedCount < group.getMinSelect()
                    || (group.getMaxSelect() != null && selectedCount > group.getMaxSelect())) {
                throw new InvalidOrderRequestException("Selected modifier count is outside the configured group limits.");
            }
            for (ModifierSelectionRequest selection : groupSelections) {
                ModifierOption option = findOption(group, selection.optionCode());
                modifierAddOns.add(option.priceDelta());
                modifiersJson.addObject()
                        .put(MODIFIER_GROUP_ID, group.getId().toString())
                        .put(MODIFIER_GROUP_NAME, group.getName())
                        .put(OPTION_CODE, option.code())
                        .put("label", option.label())
                        .put("price_delta", option.priceDelta());
            }
        }

        BigDecimal taxRate = menuItem.getTaxRate() == null ? session.getTaxRate() : menuItem.getTaxRate();
        MoneyCalculator.LineInput lineInput = new MoneyCalculator.LineInput(
                menuItem.getPrice(),
                modifierAddOns,
                line.quantity(),
                taxRate,
                menuItem.getTaxCode()
        );
        return new PreparedLine(line, menuItem, taxRate, lineInput, modifiersJson);
    }

    private ModifierOption findOption(ModifierGroup group, String optionCode) {
        JsonNode options = group.getOptionsJson();
        if (options == null || !options.isArray()) {
            throw new InvalidOrderRequestException("The selected modifier group has invalid menu configuration.");
        }

        JsonNode matchingOption = null;
        for (JsonNode option : options) {
            if (option != null && option.isObject()) {
                JsonNode codeNode = option.get(OPTION_CODE);
                if (codeNode != null && codeNode.isString() && optionCode.equals(codeNode.stringValue())) {
                    if (matchingOption != null) {
                        throw new InvalidOrderRequestException("The selected modifier option is ambiguous.");
                    }
                    matchingOption = option;
                }
            }
        }
        if (matchingOption == null) {
            throw new InvalidOrderRequestException("A selected modifier option is not available for this menu item.");
        }

        JsonNode labelNode = matchingOption.get(OPTION_LABEL);
        JsonNode priceDeltaNode = matchingOption.get(OPTION_PRICE_DELTA);
        if (labelNode == null || !labelNode.isString() || labelNode.stringValue().isBlank()
                || priceDeltaNode == null || !priceDeltaNode.isNumber()) {
            throw new InvalidOrderRequestException("The selected modifier option has invalid menu configuration.");
        }
        BigDecimal priceDelta = priceDeltaNode.decimalValue();
        if (priceDelta.signum() < 0) {
            throw new InvalidOrderRequestException("Modifier price delta cannot be negative.");
        }
        return new ModifierOption(matchingOption.get(OPTION_CODE).stringValue(), labelNode.stringValue(), priceDelta);
    }

    private String validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 128) {
            throw new InvalidOrderRequestException("Idempotency-Key must contain between 1 and 128 characters.");
        }
        return key.trim();
    }

    private String fingerprint(OrderSubmissionRequest request) {
        try {
            byte[] canonicalRequest = objectMapper.writeValueAsBytes(request);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonicalRequest);
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private OrderSubmissionResponse toResponse(OrderSubmission submission, List<OrderItem> items) {
        List<OrderItemResponse> itemResponses = items.stream().map(this::toItemResponse).toList();
        Map<String, TaxBreakdownResponse> breakdownByCode = new LinkedHashMap<>();
        for (OrderItem item : items) {
            String taxCode = item.getTaxCode();
            TaxBreakdownResponse previous = breakdownByCode.get(taxCode);
            if (previous == null && !breakdownByCode.containsKey(taxCode)) {
                breakdownByCode.put(taxCode, new TaxBreakdownResponse(
                        taxCode,
                        item.getLineSubtotal(),
                        item.getLineTaxAmount()
                ));
            } else {
                breakdownByCode.put(taxCode, new TaxBreakdownResponse(
                        taxCode,
                        previous.taxableAmount().add(item.getLineSubtotal()),
                        previous.taxAmount().add(item.getLineTaxAmount())
                ));
            }
        }
        return new OrderSubmissionResponse(
                submission.getId(),
                submission.getSessionId(),
                submission.getRoundNumber(),
                submission.getSourceClient().name(),
                OrderItemStatus.PENDING.name(),
                submission.getCurrencyCode().trim(),
                submission.getSubtotal(),
                submission.getTaxAmount(),
                submission.getTotal(),
                List.copyOf(breakdownByCode.values()),
                itemResponses
        );
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        List<SelectedModifierResponse> modifiers = new ArrayList<>();
        JsonNode selections = item.getModifiersJson();
        if (selections != null && selections.isArray()) {
            for (JsonNode selection : selections) {
                modifiers.add(new SelectedModifierResponse(
                        UUID.fromString(selection.get(MODIFIER_GROUP_ID).stringValue()),
                        selection.get(MODIFIER_GROUP_NAME).stringValue(),
                        selection.get("code").stringValue(),
                        selection.get("label").stringValue(),
                        selection.get("price_delta").decimalValue()
                ));
            }
        }
        return new OrderItemResponse(
                item.getId(),
                item.getMenuItemId(),
                item.getItemName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getTaxCode(),
                item.getTaxRate(),
                modifiers,
                item.getNotes(),
                item.getStatus().name(),
                item.getLineSubtotal(),
                item.getLineTaxAmount(),
                item.getLineTotal()
        );
    }

    private record PreparedLine(
            OrderLineRequest request,
            MenuItem menuItem,
            BigDecimal taxRate,
            MoneyCalculator.LineInput lineInput,
            ArrayNode modifiersJson
    ) {
    }

    private record ModifierOption(String code, String label, BigDecimal priceDelta) {
    }
}

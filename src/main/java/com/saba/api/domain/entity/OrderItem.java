package com.saba.api.domain.entity;

import com.saba.api.domain.enums.OrderItemStatus;
import com.saba.api.domain.enums.OrderSourceClient;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "submission_id")
    private UUID submissionId;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "menu_item_id", nullable = false)
    private UUID menuItemId;

    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_client", nullable = false, length = 20)
    private OrderSourceClient sourceClient;

    @Column(name = "item_name", nullable = false, columnDefinition = "text")
    private String itemName;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal taxRate;

    @Column(name = "tax_code", length = 10)
    private String taxCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "modifiers_json", nullable = false, columnDefinition = "jsonb")
    private JsonNode modifiersJson;

    @Column(columnDefinition = "text")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderItemStatus status;

    @Column(name = "line_subtotal", precision = 14, scale = 2)
    private BigDecimal lineSubtotal;

    @Column(name = "line_tax_amount", precision = 14, scale = 2)
    private BigDecimal lineTaxAmount;

    @Column(name = "line_total", precision = 14, scale = 2)
    private BigDecimal lineTotal;

    protected OrderItem() {
    }

    public OrderItem(
            UUID submissionId,
            UUID sessionId,
            UUID menuItemId,
            int roundNumber,
            OrderSourceClient sourceClient,
            String itemName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            String taxCode,
            JsonNode modifiersJson,
            String notes,
            BigDecimal lineSubtotal,
            BigDecimal lineTaxAmount,
            BigDecimal lineTotal
    ) {
        this.submissionId = submissionId;
        this.sessionId = sessionId;
        this.menuItemId = menuItemId;
        this.roundNumber = roundNumber;
        this.sourceClient = sourceClient;
        this.itemName = itemName;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.taxRate = taxRate;
        this.taxCode = taxCode;
        this.modifiersJson = modifiersJson;
        this.notes = notes;
        this.lineSubtotal = lineSubtotal;
        this.lineTaxAmount = lineTaxAmount;
        this.lineTotal = lineTotal;
        this.status = OrderItemStatus.PENDING;
    }

    public Long getId() { return id; }
    public UUID getSubmissionId() { return submissionId; }
    public UUID getSessionId() { return sessionId; }
    public UUID getMenuItemId() { return menuItemId; }
    public OrderSourceClient getSourceClient() { return sourceClient; }
    public String getItemName() { return itemName; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getTaxRate() { return taxRate; }
    public String getTaxCode() { return taxCode; }
    public JsonNode getModifiersJson() { return modifiersJson; }
    public String getNotes() { return notes; }
    public OrderItemStatus getStatus() { return status; }
    public BigDecimal getLineSubtotal() { return lineSubtotal; }
    public BigDecimal getLineTaxAmount() { return lineTaxAmount; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public int getRoundNumber() { return roundNumber; }

    public void transitionStatus(OrderItemStatus nextStatus) {
        if (status == nextStatus) {
            return;
        }
        if (!status.canTransitionTo(nextStatus)) {
            throw new com.saba.api.exception.InvalidStateTransitionException(
                    "Order item cannot transition from %s to %s.".formatted(status, nextStatus)
            );
        }
        this.status = nextStatus;
    }

    public void cancel() {
        if (status == OrderItemStatus.CANCELLED) {
            return;
        }
        if (!status.canTransitionTo(OrderItemStatus.CANCELLED)) {
            throw new com.saba.api.exception.InvalidStateTransitionException(
                    "Order item cannot be cancelled from %s.".formatted(status)
            );
        }
        this.status = OrderItemStatus.CANCELLED;
    }
}
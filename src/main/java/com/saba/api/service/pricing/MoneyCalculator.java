package com.saba.api.service.pricing;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class MoneyCalculator {

    public LineAmount calculateLine(LineInput input, Currency currency) {
        int scale = currencyScale(currency);
        validate(input);

        BigDecimal modifierTotal = input.modifierAddOns().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal unitAmount = input.unitPrice()
                .add(modifierTotal)
                .setScale(scale, RoundingMode.HALF_UP);
        if (unitAmount.signum() < 0) {
            throw new IllegalArgumentException("Unit amount after modifiers must not be negative.");
        }
        BigDecimal subtotal = unitAmount
                .multiply(BigDecimal.valueOf(input.quantity()))
                .setScale(scale, RoundingMode.HALF_UP);
        BigDecimal tax = subtotal
                .multiply(input.taxRate())
                .setScale(scale, RoundingMode.HALF_UP);

        return new LineAmount(input.taxCode(), subtotal, tax, subtotal.add(tax).setScale(scale));
    }

    public OrderTotals calculateOrder(List<LineInput> lines, Currency currency) {
        Objects.requireNonNull(lines, "lines");
        int scale = currencyScale(currency);
        List<LineAmount> lineAmounts = lines.stream()
                .map(line -> calculateLine(line, currency))
                .toList();

        BigDecimal subtotal = BigDecimal.ZERO.setScale(scale);
        BigDecimal taxTotal = BigDecimal.ZERO.setScale(scale);
        Map<String, TaxAggregate> taxByCode = new LinkedHashMap<>();

        for (LineAmount line : lineAmounts) {
            subtotal = subtotal.add(line.subtotal());
            taxTotal = taxTotal.add(line.taxAmount());
            TaxAggregate aggregate = taxByCode.computeIfAbsent(line.taxCode(), ignored -> new TaxAggregate(scale));
            aggregate.add(line.subtotal(), line.taxAmount());
        }

        List<TaxBreakdown> taxBreakdown = taxByCode.entrySet().stream()
                .map(entry -> new TaxBreakdown(
                        entry.getKey(),
                        entry.getValue().taxableAmount,
                        entry.getValue().taxAmount
                ))
                .toList();

        return new OrderTotals(
                lineAmounts,
                subtotal,
                taxTotal,
                subtotal.add(taxTotal).setScale(scale),
                taxBreakdown
        );
    }

    private void validate(LineInput input) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(input.unitPrice(), "unitPrice");
        Objects.requireNonNull(input.modifierAddOns(), "modifierAddOns");
        Objects.requireNonNull(input.taxRate(), "taxRate");

        if (input.unitPrice().signum() < 0 || input.modifierAddOns().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Unit price must not be negative and modifier amounts are required.");
        }
        if (input.quantity() <= 0) {
            throw new IllegalArgumentException("Quantity must be positive.");
        }
        if (input.taxRate().signum() < 0 || input.taxRate().compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Tax rate must be between 0 and 1.");
        }
    }

    private int currencyScale(Currency currency) {
        Objects.requireNonNull(currency, "currency");
        int scale = currency.getDefaultFractionDigits();
        if (scale < 0) {
            throw new IllegalArgumentException("Currency must have a defined minor-unit precision.");
        }
        return scale;
    }

    public record LineInput(
            BigDecimal unitPrice,
            List<BigDecimal> modifierAddOns,
            int quantity,
            BigDecimal taxRate,
            String taxCode
    ) {
        public LineInput {
            modifierAddOns = modifierAddOns == null ? null : List.copyOf(modifierAddOns);
        }
    }

    public record LineAmount(
            String taxCode,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal total
    ) {
    }

    public record TaxBreakdown(
            String taxCode,
            BigDecimal taxableAmount,
            BigDecimal taxAmount
    ) {
    }

    public record OrderTotals(
            List<LineAmount> lines,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal total,
            List<TaxBreakdown> taxBreakdown
    ) {
    }

    private static final class TaxAggregate {

        private BigDecimal taxableAmount;
        private BigDecimal taxAmount;

        private TaxAggregate(int scale) {
            taxableAmount = BigDecimal.ZERO.setScale(scale);
            taxAmount = BigDecimal.ZERO.setScale(scale);
        }

        private void add(BigDecimal taxableAmount, BigDecimal taxAmount) {
            this.taxableAmount = this.taxableAmount.add(taxableAmount);
            this.taxAmount = this.taxAmount.add(taxAmount);
        }
    }
}

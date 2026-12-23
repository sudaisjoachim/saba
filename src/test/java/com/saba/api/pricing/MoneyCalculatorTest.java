package com.saba.api.pricing;

import com.saba.api.service.pricing.MoneyCalculator;
import com.saba.api.service.pricing.MoneyCalculator.LineInput;
import com.saba.api.service.pricing.MoneyCalculator.OrderTotals;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyCalculatorTest {

    private final MoneyCalculator calculator = new MoneyCalculator();

    @Test
    void calculatesExclusiveTaxIncludingPerUnitModifierAddOns() {
        var line = calculator.calculateLine(
                new LineInput(
                        new BigDecimal("10.00"),
                        List.of(new BigDecimal("1.00"), new BigDecimal("0.50")),
                        2,
                        new BigDecimal("0.10"),
                        "VAT"
                ),
                Currency.getInstance("USD")
        );

        assertEquals(new BigDecimal("23.00"), line.subtotal());
        assertEquals(new BigDecimal("2.30"), line.taxAmount());
        assertEquals(new BigDecimal("25.30"), line.total());
    }

    @Test
    void roundsTaxForEachLineAndAggregatesByTaxCode() {
        OrderTotals totals = calculator.calculateOrder(
                List.of(
                        new LineInput(new BigDecimal("0.03"), List.of(), 1, new BigDecimal("0.18"), "A"),
                        new LineInput(new BigDecimal("0.03"), List.of(), 1, new BigDecimal("0.18"), "A")
                ),
                Currency.getInstance("USD")
        );

        assertEquals(new BigDecimal("0.06"), totals.subtotal());
        assertEquals(new BigDecimal("0.02"), totals.taxAmount());
        assertEquals(new BigDecimal("0.08"), totals.total());
        assertEquals(new BigDecimal("0.06"), totals.taxBreakdown().getFirst().taxableAmount());
        assertEquals(new BigDecimal("0.02"), totals.taxBreakdown().getFirst().taxAmount());
    }

    @Test
    void usesCurrencyMinorUnitPrecisionForZeroDecimalCurrencies() {
        var line = calculator.calculateLine(
                new LineInput(
                        new BigDecimal("10.49"),
                        List.of(new BigDecimal("0.49")),
                        1,
                        new BigDecimal("0.18"),
                        null
                ),
                Currency.getInstance("RWF")
        );

        assertEquals(new BigDecimal("11"), line.subtotal());
        assertEquals(new BigDecimal("2"), line.taxAmount());
        assertEquals(new BigDecimal("13"), line.total());
    }

    @Test
    void allowsDiscountModifiersButRejectsNegativeResultingUnitPrice() {
        var discountedLine = calculator.calculateLine(
                new LineInput(
                        new BigDecimal("10.00"),
                        List.of(new BigDecimal("-2.00")),
                        1,
                        BigDecimal.ZERO,
                        "A"
                ),
                Currency.getInstance("USD")
        );
        assertEquals(new BigDecimal("8.00"), discountedLine.subtotal());

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculateLine(
                        new LineInput(
                                new BigDecimal("1.00"),
                                List.of(new BigDecimal("-2.00")),
                                1,
                                BigDecimal.ZERO,
                                "A"
                        ),
                        Currency.getInstance("USD")
                )
        );
    }

    @Test
    void rejectsInvalidQuantitiesAndRates() {
        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculateLine(
                        new LineInput(BigDecimal.ONE, List.of(), 0, BigDecimal.ZERO, "A"),
                        Currency.getInstance("USD")
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculateLine(
                        new LineInput(BigDecimal.ONE, List.of(), 1, new BigDecimal("1.01"), "A"),
                        Currency.getInstance("USD")
                )
        );
    }
}

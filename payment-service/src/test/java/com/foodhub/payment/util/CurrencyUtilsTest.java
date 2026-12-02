package com.foodhub.payment.util;

import com.foodhub.payment.exception.PaymentProcessingException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class CurrencyUtilsTest {

    @Test
    void toSmallestUnit_convertsTwoDecimalCurrencies() {
        assertEquals(250000L, CurrencyUtils.toSmallestUnit(new BigDecimal("2500.00"), "LKR"));
        assertEquals(1999L, CurrencyUtils.toSmallestUnit(new BigDecimal("19.99"), "usd"));
    }

    @Test
    void toSmallestUnit_convertsZeroDecimalCurrencies() {
        assertEquals(1500L, CurrencyUtils.toSmallestUnit(new BigDecimal("1500"), "JPY"));
    }

    @Test
    void fromSmallestUnit_convertsBackToBigDecimal() {
        assertEquals(new BigDecimal("2500.00"), CurrencyUtils.fromSmallestUnit(250000L, "LKR"));
        assertEquals(new BigDecimal("1500"), CurrencyUtils.fromSmallestUnit(1500L, "JPY"));
    }

    @Test
    void toSmallestUnit_rejectsInvalidAmountOrCurrency() {
        assertThrows(PaymentProcessingException.class,
                () -> CurrencyUtils.toSmallestUnit(BigDecimal.ZERO, "LKR"));
        assertThrows(PaymentProcessingException.class,
                () -> CurrencyUtils.toSmallestUnit(new BigDecimal("-10.00"), "LKR"));
        assertThrows(PaymentProcessingException.class,
                () -> CurrencyUtils.toSmallestUnit(new BigDecimal("10.00"), "INVALID"));
    }
}

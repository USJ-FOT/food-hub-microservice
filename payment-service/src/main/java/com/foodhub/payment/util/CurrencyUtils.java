package com.foodhub.payment.util;

import com.foodhub.payment.exception.PaymentProcessingException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

public final class CurrencyUtils {

    private CurrencyUtils() {
    }

    public static Currency validateAndGetCurrency(String currencyCode) {
        if (currencyCode == null || currencyCode.isBlank()) {
            throw new PaymentProcessingException("Currency code must not be blank");
        }
        try {
            return Currency.getInstance(currencyCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new PaymentProcessingException("Unsupported ISO 4217 currency code: " + currencyCode);
        }
    }

    public static long toSmallestUnit(BigDecimal amount, String currencyCode) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaymentProcessingException("Payment amount must be greater than zero");
        }
        Currency currency = validateAndGetCurrency(currencyCode);
        int fractionDigits = Math.max(0, currency.getDefaultFractionDigits());
        BigDecimal scaled = amount.setScale(fractionDigits, RoundingMode.HALF_UP);
        return scaled.movePointRight(fractionDigits).longValueExact();
    }

    public static BigDecimal fromSmallestUnit(long amountInSmallestUnit, String currencyCode) {
        Currency currency = validateAndGetCurrency(currencyCode);
        int fractionDigits = Math.max(0, currency.getDefaultFractionDigits());
        return BigDecimal.valueOf(amountInSmallestUnit).movePointLeft(fractionDigits);
    }
}

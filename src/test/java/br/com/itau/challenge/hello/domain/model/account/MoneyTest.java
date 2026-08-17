package br.com.itau.challenge.hello.domain.model.account;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Currency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyTest
{
    private static final Currency BRL = Currency.getInstance("BRL");
    private static final Currency USD = Currency.getInstance("USD");

    @Test
    void shouldAddAmountsWithTheSameCurrency()
    {
        Money result = new Money(new BigDecimal("100.00"), BRL).add(new Money(new BigDecimal("50.00"), BRL));

        assertEquals(new Money(new BigDecimal("150.00"), BRL), result);
    }

    @Test
    void shouldSubtractAmountsWithTheSameCurrency()
    {
        Money result = new Money(new BigDecimal("100.00"), BRL).subtract(new Money(new BigDecimal("30.00"), BRL));

        assertEquals(new Money(new BigDecimal("70.00"), BRL), result);
    }

    @Test
    void shouldThrowWhenAddingDifferentCurrencies()
    {
        Money brl = new Money(new BigDecimal("100.00"), BRL);
        Money usd = new Money(new BigDecimal("50.00"), USD);

        assertThrows(IllegalArgumentException.class, () -> brl.add(usd));
    }

    @Test
    void shouldThrowWhenSubtractingDifferentCurrencies()
    {
        Money brl = new Money(new BigDecimal("100.00"), BRL);
        Money usd = new Money(new BigDecimal("50.00"), USD);

        assertThrows(IllegalArgumentException.class, () -> brl.subtract(usd));
    }

    @Test
    void shouldConsiderAmountsWithDifferentScaleEqual()
    {
        Money ten = new Money(new BigDecimal("10"), BRL);
        Money tenPointZeroZero = new Money(new BigDecimal("10.00"), BRL);

        assertEquals(ten, tenPointZeroZero);
        assertEquals(ten.hashCode(), tenPointZeroZero.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenAmountsDiffer()
    {
        assertNotEquals(new Money(new BigDecimal("10.00"), BRL), new Money(new BigDecimal("10.01"), BRL));
    }

    @Test
    void shouldNotBeEqualWhenCurrenciesDiffer()
    {
        assertNotEquals(new Money(new BigDecimal("10.00"), BRL), new Money(new BigDecimal("10.00"), USD));
    }

    @Test
    void shouldThrowWhenAmountIsNull()
    {
        assertThrows(NullPointerException.class, () -> new Money(null, BRL));
    }

    @Test
    void shouldThrowWhenCurrencyIsNull()
    {
        assertThrows(NullPointerException.class, () -> new Money(BigDecimal.TEN, null));
    }

    @Test
    void shouldCreateZeroMoneyForACurrency()
    {
        Money zero = Money.zero(BRL);

        assertEquals(new Money(BigDecimal.ZERO, BRL), zero);
    }
}

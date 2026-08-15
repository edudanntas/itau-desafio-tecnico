package br.com.itau.challenge.hello.domain.model.account;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

public record Money(BigDecimal amount, Currency currency)
{

    public Money
    {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o) return true;
        if (!(o instanceof Money other)) return false;
        return amount.compareTo(other.amount) == 0 && currency.equals(other.currency);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(amount.stripTrailingZeros(), currency);
    }

    public Money add(Money input)
    {
        requireSameCurrency(input);
        return new Money(this.amount.add(input.amount), this.currency);
    }

    public Money subtract(Money input)
    {
        requireSameCurrency(input);
        return new Money(this.amount.subtract(input.amount), this.currency);
    }

    private void requireSameCurrency(Money input)
    {
        if (!this.currency.equals(input.currency)) {
            throw new IllegalArgumentException("cannot operate on different currencies: " + this.currency + " and " + input.currency);
        }
    }

    public static Money zero(Currency currency)
    {
        return new Money(BigDecimal.ZERO, currency);
    }
}

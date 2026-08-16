package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.account.Money;

import java.math.BigDecimal;
import java.util.Currency;

public record AmountRequest(BigDecimal value, String currency)
{
    public Money toDomain()
    {
        return new Money(value, Currency.getInstance(currency));
    }
}

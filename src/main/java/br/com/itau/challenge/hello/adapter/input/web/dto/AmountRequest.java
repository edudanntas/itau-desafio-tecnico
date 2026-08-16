package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.account.Money;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.Currency;

public record AmountRequest(
        @NotNull(message = "amount.value is mandatory")
        @Positive(message = "amount.value should be greater than zero")
        BigDecimal value,

        @NotBlank(message = "amount.currency is mandatory")
        String currency
)
{
    public Money toDomain()
    {
        return new Money(value, Currency.getInstance(currency));
    }
}

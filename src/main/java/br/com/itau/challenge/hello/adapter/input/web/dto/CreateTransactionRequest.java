package br.com.itau.challenge.hello.adapter.input.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateTransactionRequest(
        @NotNull(message = "account_id is mandatory")
        @JsonProperty("account_id")
        UUID accountId,

        @NotBlank(message = "type is mandatory")
        String type,

        @NotNull(message = "amount is mandatory")
        @Valid
        AmountRequest amount
)
{
}
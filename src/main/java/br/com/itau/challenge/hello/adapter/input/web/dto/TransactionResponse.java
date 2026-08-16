package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.transaction.Transaction;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        String type,
        TransactionAmountResponse amount,
        String status,
        String timestamp
)
{
    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxx")
            .withZone(ZoneId.of("America/Sao_Paulo"));

    public static TransactionResponse fromDomain(Transaction transaction)
    {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getType().toString(),
                TransactionAmountResponse.fromDomain(transaction.getAmount()),
                transaction.getStatus().toString(),
                TIMESTAMP_FORMATTER.format(transaction.getTimestamp())
        );
    }
}

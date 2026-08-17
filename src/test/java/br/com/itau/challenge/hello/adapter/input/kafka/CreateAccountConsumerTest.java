package br.com.itau.challenge.hello.adapter.input.kafka;

import br.com.itau.challenge.hello.domain.exception.InvalidAccountException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.port.input.SaveAccountUseCase;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateAccountConsumerTest
{
    private final JsonMapper objectMapper = JsonMapper.builder().build();

    @Test
    void shouldDeserializeTheJsonPayloadAndDelegateItToTheSaveUseCase()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        UUID accountId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-08-16T10:00:00.123456Z");
        long createdAtMicros = ChronoUnit.MICROS.between(Instant.EPOCH, createdAt);

        String payload = accountPayload(accountId.toString(), ownerId.toString(), createdAtMicros, "ENABLED");

        consumer.consume(payload);

        assertEquals(1, savedAccounts.size());

        Account saved = savedAccounts.get(0);
        assertEquals(accountId, saved.getAccountId());
        assertEquals(ownerId, saved.getOwnerId());
        assertEquals(createdAt, saved.getCreatedAt());
        assertEquals(AccountStatus.ENABLED, saved.getStatus());
        assertEquals(Money.zero(Currency.getInstance("BRL")), saved.getBalance());
    }

    @Test
    void shouldDeserializeDisabledAccounts()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        String payload = accountPayload(UUID.randomUUID().toString(), UUID.randomUUID().toString(), 0L, "DISABLED");

        consumer.consume(payload);

        assertEquals(AccountStatus.DISABLED, savedAccounts.get(0).getStatus());
    }

    @Test
    void shouldThrowJacksonExceptionWhenPayloadIsMalformedJson()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        assertThrows(JacksonException.class, () -> consumer.consume("{ not a json"));
        assertTrue(savedAccounts.isEmpty());
    }

    @Test
    void shouldThrowJacksonExceptionWhenAccountIdIsNotAValidUuid()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        String payload = accountPayload("not-a-uuid", UUID.randomUUID().toString(), 0L, "ENABLED");

        assertThrows(JacksonException.class, () -> consumer.consume(payload));
        assertTrue(savedAccounts.isEmpty());
    }

    @Test
    void shouldThrowIllegalArgumentExceptionWhenStatusIsNotAValidEnumValue()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        String payload = accountPayload(UUID.randomUUID().toString(), UUID.randomUUID().toString(), 0L, "FOO");

        assertThrows(IllegalArgumentException.class, () -> consumer.consume(payload));
        assertTrue(savedAccounts.isEmpty());
    }

    @Test
    void shouldThrowInvalidAccountExceptionWhenAccountKeyIsMissing()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        assertThrows(InvalidAccountException.class, () -> consumer.consume("{}"));
        assertTrue(savedAccounts.isEmpty());
    }

    @Test
    void shouldThrowInvalidAccountExceptionWhenCreatedAtIsMissing()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        String payload = """
                {"account": {"id": "%s", "owner": "%s", "status": "ENABLED"}}
                """.formatted(UUID.randomUUID(), UUID.randomUUID());

        assertThrows(InvalidAccountException.class, () -> consumer.consume(payload));
        assertTrue(savedAccounts.isEmpty());
    }

    @Test
    void shouldThrowInvalidAccountExceptionWhenStatusIsMissing()
    {
        List<Account> savedAccounts = new ArrayList<>();
        SaveAccountUseCase useCase = savedAccounts::add;
        CreateAccountConsumer consumer = new CreateAccountConsumer(objectMapper, useCase);

        String payload = """
                {"account": {"id": "%s", "owner": "%s", "created_at": 0}}
                """.formatted(UUID.randomUUID(), UUID.randomUUID());

        assertThrows(InvalidAccountException.class, () -> consumer.consume(payload));
        assertTrue(savedAccounts.isEmpty());
    }

    private static String accountPayload(String id, String owner, long createdAtMicros, String status)
    {
        return """
                {"account": {"id": "%s", "owner": "%s", "created_at": %d, "status": "%s"}}
                """.formatted(id, owner, createdAtMicros, status);
    }
}

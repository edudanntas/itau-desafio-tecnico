package br.com.itau.challenge.hello.adapter.input.kafka;

import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.port.output.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Exercises the real Kafka wiring end to end: boots the actual Spring application
 * context — including the real CreateAccountConsumer @KafkaListener — connected to the
 * real broker running in Docker (see `make kafka-up`).
 * Not part of `./gradlew test`/`check`; run explicitly
 * with `./gradlew integrationTest` or `make integration-test`.
 */
@SpringBootTest
class CreateAccountConsumerIntegrationTest
{
    @Value("${create-account.topic-name}")
    private String topic;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @MockitoBean
    private AccountRepository accountRepository;

    @Test
    void shouldConsumeAMessagePublishedToTheRealTopicViaTheRealApplicationListener()
    {
        UUID accountId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        long createdAtMicros = ChronoUnit.MICROS.between(Instant.EPOCH, createdAt);

        String payload = """
                {"account": {"id": "%s", "owner": "%s", "created_at": %d, "status": "ENABLED"}}
                """.formatted(accountId, ownerId, createdAtMicros);

        kafkaTemplate.send(topic, payload);

        verify(accountRepository, timeout(10_000)).saveAccount(argThat(account ->
                accountId.equals(account.getAccountId())
                        && ownerId.equals(account.getOwnerId())
                        && createdAt.equals(account.getCreatedAt())
                        && AccountStatus.ENABLED.equals(account.getStatus())));
    }
}

package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.port.output.AccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class DynamoDbAccountRepository implements AccountRepository
{
    private static final String ACCOUNT_ID_ATTRIBUTE = "account_id";
    private static final String OWNER_ID_ATTRIBUTE = "owner_id";
    private static final String CREATED_AT_ATTRIBUTE = "created_at";
    private static final String STATUS_ATTRIBUTE = "status";
    private static final String BALANCE_ATTRIBUTE = "balance";
    private static final String AMOUNT_ATTRIBUTE = "amount";
    private static final String CURRENCY_ATTRIBUTE = "currency";
    private static final Logger log = LoggerFactory.getLogger(DynamoDbAccountRepository.class);

    private static final DateTimeFormatter CREATED_AT_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'")
            .withZone(ZoneOffset.UTC);

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;

    public DynamoDbAccountRepository(DynamoDbClient dynamoDbClient,
                                     @Value("${dynamodb.account-table-name}") String tableName)
    {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = tableName;
    }

    @Override
    public void saveAccount(Account account)
    {
        PutItemRequest request = PutItemRequest.builder()
                .tableName(tableName)
                .item(Map.of(
                        ACCOUNT_ID_ATTRIBUTE, AttributeValue.fromS(account.getAccountId().toString()),
                        OWNER_ID_ATTRIBUTE, AttributeValue.fromS(account.getOwnerId().toString()),
                        CREATED_AT_ATTRIBUTE, AttributeValue.fromS(CREATED_AT_FORMATTER.format(account.getCreatedAt())),
                        STATUS_ATTRIBUTE, AttributeValue.fromS(account.getStatus().toString()),
                        BALANCE_ATTRIBUTE, toAttributeValue(account.getBalance())
                ))
                .conditionExpression("attribute_not_exists(%s)".formatted(ACCOUNT_ID_ATTRIBUTE))
                .build();

        try {
            dynamoDbClient.putItem(request);
        }
        catch (ConditionalCheckFailedException e) {
            log.warn("Account {} already exists, ignoring duplicate creation", account.getAccountId());
        }
    }

    @Override
    public Optional<Account> findAccountById(UUID accountId)
    {
        GetItemRequest request = GetItemRequest.builder()
                .tableName(tableName)
                .key(Map.of(ACCOUNT_ID_ATTRIBUTE, AttributeValue.fromS(accountId.toString())))
                .consistentRead(true)
                .build();

        GetItemResponse response = dynamoDbClient.getItem(request);

        if (!response.hasItem()) {
            return Optional.empty();
        }

        return Optional.of(toItem(response.item()));
    }

    private AttributeValue toAttributeValue(Money money)
    {
        return AttributeValue.fromM(Map.of(
                AMOUNT_ATTRIBUTE, AttributeValue.fromN(money.amount().toPlainString()),
                CURRENCY_ATTRIBUTE, AttributeValue.fromS(money.currency().getCurrencyCode())
        ));
    }

    private Account toItem(Map<String, AttributeValue> item)
    {
        UUID accountId = UUID.fromString(item.get(ACCOUNT_ID_ATTRIBUTE).s());
        UUID ownerId = UUID.fromString(item.get(OWNER_ID_ATTRIBUTE).s());
        Instant createdAt = Instant.parse(item.get(CREATED_AT_ATTRIBUTE).s());
        AccountStatus status = AccountStatus.valueOf(item.get(STATUS_ATTRIBUTE).s());
        Money balance = toMoney(item.get(BALANCE_ATTRIBUTE));

        return new Account(accountId, balance, createdAt, ownerId, status);
    }

    private Money toMoney(AttributeValue balanceAttribute)
    {
        Map<String, AttributeValue> balanceMap = balanceAttribute.m();
        BigDecimal amount = new BigDecimal(balanceMap.get(AMOUNT_ATTRIBUTE).n());
        Currency currency = Currency.getInstance(balanceMap.get(CURRENCY_ATTRIBUTE).s());
        return new Money(amount, currency);
    }
}

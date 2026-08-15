package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.port.output.SaveAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Component
public class CreateAccountDbWriter implements SaveAccountRepository
{
    private static final String ACCOUNT_ID_ATTRIBUTE = "account_id";
    private static final String OWNER_ID_ATTRIBUTE = "owner_id";
    private static final String CREATED_AT_ATTRIBUTE = "created_at";
    private static final String STATUS_ATTRIBUTE = "status";
    private static final String BALANCE_ATTRIBUTE = "balance";
    private static final String AMOUNT_ATTRIBUTE = "amount";
    private static final String CURRENCY_ATTRIBUTE = "currency";
    private static final Logger log = LoggerFactory.getLogger(CreateAccountDbWriter.class);

    private static final DateTimeFormatter CREATED_AT_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'")
            .withZone(ZoneOffset.UTC);

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;

    public CreateAccountDbWriter(DynamoDbClient dynamoDbClient,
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

    private AttributeValue toAttributeValue(Money money)
    {
        return AttributeValue.fromM(Map.of(
                AMOUNT_ATTRIBUTE, AttributeValue.fromN(money.amount().toPlainString()),
                CURRENCY_ATTRIBUTE, AttributeValue.fromS(money.currency().getCurrencyCode())
        ));
    }
}

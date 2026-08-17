package br.com.itau.challenge.hello.adapter.input.web;

import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionResult;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionStatus;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionType;
import br.com.itau.challenge.hello.port.input.ProcessTransactionUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest
{
    private static final String ENDPOINT_URL = "/transactions/{transactionId}";
    private static final Currency BRL = Currency.getInstance("BRL");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProcessTransactionUseCase processTransactionUseCase;

    @Test
    void shouldReturnTransactionAndAccountWhenProcessingSucceeds() throws Exception
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Money amount = new Money(new BigDecimal("150.00"), BRL);
        TransactionStatus status = TransactionStatus.SUCCEEDED;
        Instant timestamp = Instant.parse("2026-08-16T13:00:00Z");
        TransactionType transactionType = TransactionType.CREDIT;

        Transaction processedTransaction = new Transaction(amount, transactionId, accountId, status, timestamp, transactionType);
        Account account = new Account(accountId, new Money(new BigDecimal("500.00"), BRL), Instant.now(),
                UUID.randomUUID(), AccountStatus.ENABLED);

        when(processTransactionUseCase.processTransaction(any(Transaction.class))).thenReturn(new TransactionResult(processedTransaction, account));

        mockMvc.perform(post(ENDPOINT_URL, transactionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(accountId.toString(), "CREDIT", "150.00", "BRL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.id").value(transactionId.toString()))
                .andExpect(jsonPath("$.transaction.type").value(transactionType.toString()))
                .andExpect(jsonPath("$.transaction.status").value(status.toString()))
                .andExpect(jsonPath("$.transaction.amount.value").value(amount.amount().doubleValue()))
                .andExpect(jsonPath("$.account.id").value(accountId.toString()))
                .andExpect(jsonPath("$.account.balance.amount").value(account.getBalance().amount().doubleValue()));
    }

    @Test
    void shouldProcessDebitTransactionSuccessfully() throws Exception
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Money amount = new Money(new BigDecimal("50.00"), BRL);

        Transaction processedTransaction = new Transaction(amount, transactionId, accountId, TransactionStatus.SUCCEEDED, Instant.now(), TransactionType.DEBIT);
        Account account = new Account(accountId, new Money(new BigDecimal("450.00"), BRL), Instant.now(),
                UUID.randomUUID(), AccountStatus.ENABLED);

        when(processTransactionUseCase.processTransaction(any(Transaction.class))).thenReturn(new TransactionResult(processedTransaction, account));

        mockMvc.perform(post(ENDPOINT_URL, transactionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(accountId.toString(), "DEBIT", "50.00", "BRL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.type").value("DEBIT"))
                .andExpect(jsonPath("$.transaction.status").value("SUCCEEDED"));
    }

    @Test
    void shouldReturnOkWithFailedStatusWhenTransactionIsDeclined() throws Exception
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Money amount = new Money(new BigDecimal("1000.00"), BRL);

        Transaction declinedTransaction = new Transaction(amount, transactionId, accountId, TransactionStatus.FAILED, Instant.now(), TransactionType.DEBIT);
        Account account = new Account(accountId, new Money(new BigDecimal("10.00"), BRL), Instant.now(),
                UUID.randomUUID(), AccountStatus.ENABLED);

        when(processTransactionUseCase.processTransaction(any(Transaction.class))).thenReturn(new TransactionResult(declinedTransaction, account));

        mockMvc.perform(post(ENDPOINT_URL, transactionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(accountId.toString(), "DEBIT", "1000.00", "BRL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.status").value("FAILED"))
                .andExpect(jsonPath("$.account.balance.amount").value(10.00));
    }

    @Test
    void shouldReturnNotFoundWhenAccountDoesNotExist() throws Exception
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        when(processTransactionUseCase.processTransaction(any(Transaction.class)))
                .thenThrow(new AccountNotFoundException(accountId));

        mockMvc.perform(post(ENDPOINT_URL, transactionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(accountId.toString(), "CREDIT", "150.00", "BRL")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Account not found"))
                .andExpect(jsonPath("$.accountId").value(accountId.toString()));
    }

    @Test
    void shouldReturnConflictWhenTransactionHasConcurrentModification() throws Exception
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        when(processTransactionUseCase.processTransaction(any(Transaction.class)))
                .thenThrow(new ConcurrentTransactionsException("Concurrency conflict"));

        mockMvc.perform(post(ENDPOINT_URL, transactionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(accountId.toString(), "CREDIT", "150.00", "BRL")))
                .andExpect(status().isConflict())
                .andExpect(header().string("Retry-After", "1"));
    }

    @Test
    void shouldReturnBadRequestWhenAccountIdIsMissing() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type": "CREDIT", "amount": {"value": 150.00, "currency": "BRL"}}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnBadRequestWhenAccountIdIsNotAValidUuid() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest("not-a-uuid", "CREDIT", "150.00", "BRL")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnBadRequestWhenTypeIsBlank() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(UUID.randomUUID().toString(), "", "150.00", "BRL")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.type").exists());
    }

    @Test
    void shouldReturnBadRequestWhenTypeIsNotAValidTransactionType() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(UUID.randomUUID().toString(), "PIX", "150.00", "BRL")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    @Test
    void shouldReturnBadRequestWhenAmountIsMissing() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account_id": "%s", "type": "CREDIT"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-10.50"})
    void shouldReturnBadRequestWhenAmountValueIsNotPositive(String amountValue) throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(UUID.randomUUID().toString(), "CREDIT", amountValue, "BRL")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnBadRequestWhenCurrencyIsBlank() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(UUID.randomUUID().toString(), "CREDIT", "150.00", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnBadRequestWhenCurrencyIsNotAValidIsoCode() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(UUID.randomUUID().toString(), "CREDIT", "150.00", "ABC")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    @Test
    void shouldReturnBadRequestWhenTransactionIdPathVariableIsNotAUuid() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transactionRequest(UUID.randomUUID().toString(), "CREDIT", "150.00", "BRL")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnBadRequestWhenRequestBodyIsMalformedJson() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not valid json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnBadRequestWhenRequestBodyIsEmpty() throws Exception
    {
        mockMvc.perform(post(ENDPOINT_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
    }

    private static String transactionRequest(String accountId, String type, String amountValue, String currency)
    {
        return """
                {"account_id": "%s", "type": "%s", "amount": {"value": %s, "currency": "%s"}}
                """.formatted(accountId, type, amountValue, currency);
    }
}

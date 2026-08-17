package br.com.itau.challenge.hello.application;

import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.DuplicateTransactionException;
import br.com.itau.challenge.hello.domain.exception.InsufficientBalanceException;
import br.com.itau.challenge.hello.domain.exception.InvalidTransactionException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionResult;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionStatus;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionType;
import br.com.itau.challenge.hello.port.output.AccountRepository;
import br.com.itau.challenge.hello.port.output.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProcessTransactionServiceTest
{
    private static final Currency BRL = Currency.getInstance("BRL");

    private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final ProcessTransactionService service = new ProcessTransactionService(transactionRepository, accountRepository);

    @ParameterizedTest
    @ValueSource(strings = {"0", "-10.00"})
    void shouldThrowInvalidTransactionExceptionWhenAmountIsNotPositive(String amountValue)
    {
        Transaction transaction = mockTransactionObject(new Money(new BigDecimal(amountValue), BRL), UUID.randomUUID(), UUID.randomUUID(), TransactionType.CREDIT);

        assertThrows(InvalidTransactionException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldThrowInvalidTransactionExceptionWhenIdIsNull()
    {
        Transaction transaction = mockTransactionObject(validAmount(), null, UUID.randomUUID(), TransactionType.CREDIT);

        assertThrows(InvalidTransactionException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldThrowInvalidTransactionExceptionWhenAccountIdIsNull()
    {
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), null, TransactionType.CREDIT);

        assertThrows(InvalidTransactionException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldThrowInvalidTransactionExceptionWhenTypeIsNull()
    {
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), UUID.randomUUID(), null);

        assertThrows(InvalidTransactionException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldReturnTransactionResultWhenProcessingSucceeds()
    {
        UUID accountId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), accountId, TransactionType.CREDIT);
        Transaction processed = transaction.withStatus(TransactionStatus.SUCCEEDED);
        Account account = mockAccountObject(accountId);

        when(transactionRepository.process(transaction)).thenReturn(processed);
        when(accountRepository.findAccountById(accountId)).thenReturn(Optional.of(account));

        TransactionResult result = service.processTransaction(transaction);

        assertEquals(processed, result.transaction());
        assertEquals(account, result.account());
    }

    @Test
    void shouldThrowAccountNotFoundExceptionWhenAccountIsMissingAfterProcessing()
    {
        UUID accountId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), accountId, TransactionType.CREDIT);

        when(transactionRepository.process(transaction)).thenReturn(transaction.withStatus(TransactionStatus.SUCCEEDED));
        when(accountRepository.findAccountById(accountId)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldReturnTheOriginalTransactionWhenADuplicateIsDetected()
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), transactionId, accountId, TransactionType.CREDIT);
        Transaction original = transaction.withStatus(TransactionStatus.SUCCEEDED);
        Account account = mockAccountObject(accountId);

        when(transactionRepository.process(transaction)).thenThrow(new DuplicateTransactionException("already processed"));
        when(transactionRepository.fetchTransactionById(transactionId)).thenReturn(Optional.of(original));
        when(accountRepository.findAccountById(accountId)).thenReturn(Optional.of(account));

        TransactionResult result = service.processTransaction(transaction);

        assertEquals(original, result.transaction());
        assertEquals(TransactionStatus.SUCCEEDED, result.transaction().getStatus());
        assertEquals(account, result.account());
    }

    @Test
    void shouldThrowIllegalStateExceptionWhenADuplicateCannotBeFetchedBack()
    {
        UUID transactionId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), transactionId, UUID.randomUUID(), TransactionType.CREDIT);

        when(transactionRepository.process(transaction)).thenThrow(new DuplicateTransactionException("already processed"));
        when(transactionRepository.fetchTransactionById(transactionId)).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldReturnAFailedTransactionWhenItIsDeclined()
    {
        UUID accountId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), accountId, TransactionType.DEBIT);
        Account account = mockAccountObject(accountId);

        when(transactionRepository.process(transaction)).thenThrow(new InsufficientBalanceException());
        when(accountRepository.findAccountById(accountId)).thenReturn(Optional.of(account));

        TransactionResult result = service.processTransaction(transaction);

        assertEquals(TransactionStatus.FAILED, result.transaction().getStatus());
        assertEquals(transaction.getId(), result.transaction().getId());
        assertEquals(transaction.getAmount(), result.transaction().getAmount());
        assertEquals(account, result.account());
    }

    @Test
    void shouldThrowAccountNotFoundExceptionWhenDeclinedAndAccountIsMissing()
    {
        UUID accountId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), accountId, TransactionType.DEBIT);

        when(transactionRepository.process(transaction)).thenThrow(new InsufficientBalanceException());
        when(accountRepository.findAccountById(accountId)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.processTransaction(transaction));
    }

    @Test
    void shouldLetConcurrentTransactionsExceptionPropagateForRetryToHandle()
    {
        UUID accountId = UUID.randomUUID();
        Transaction transaction = mockTransactionObject(validAmount(), UUID.randomUUID(), accountId, TransactionType.DEBIT);

        when(transactionRepository.process(transaction)).thenThrow(new ConcurrentTransactionsException("conflict"));

        assertThrows(ConcurrentTransactionsException.class, () -> service.processTransaction(transaction));
    }

    private static Money validAmount()
    {
        return new Money(new BigDecimal("150.00"), BRL);
    }

    private static Transaction mockTransactionObject(Money amount, UUID id, UUID accountId, TransactionType type)
    {
        return new Transaction(amount, id, accountId, null, Instant.parse("2026-08-16T10:00:00Z"), type);
    }

    private static Account mockAccountObject(UUID accountId)
    {
        return new Account(accountId, new Money(new BigDecimal("500.00"), BRL), Instant.now(), UUID.randomUUID(), AccountStatus.ENABLED);
    }
}

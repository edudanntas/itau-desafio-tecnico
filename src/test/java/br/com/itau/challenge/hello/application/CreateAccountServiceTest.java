package br.com.itau.challenge.hello.application;

import br.com.itau.challenge.hello.domain.exception.InvalidAccountException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.port.output.AccountRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class CreateAccountServiceTest
{
    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final CreateAccountService service = new CreateAccountService(accountRepository);

    @Test
    void shouldThrowInvalidAccountExceptionWhenAccountIdIsNull()
    {
        Account account = mockValidAccount();
        account.setAccountId(null);

        assertThrows(InvalidAccountException.class, () -> service.saveAccount(account));
        verifyNoInteractions(accountRepository);
    }

    @Test
    void shouldThrowInvalidAccountExceptionWhenOwnerIdIsNull()
    {
        Account account = mockValidAccount();
        account.setOwnerId(null);

        assertThrows(InvalidAccountException.class, () -> service.saveAccount(account));
        verifyNoInteractions(accountRepository);
    }

    @Test
    void shouldThrowInvalidAccountExceptionWhenCreatedAtIsNull()
    {
        Account account = mockValidAccount();
        account.setCreatedAt(null);

        assertThrows(InvalidAccountException.class, () -> service.saveAccount(account));
        verifyNoInteractions(accountRepository);
    }

    @Test
    void shouldThrowInvalidAccountExceptionWhenStatusIsNull()
    {
        Account account = mockValidAccount();
        account.setStatus(null);

        assertThrows(InvalidAccountException.class, () -> service.saveAccount(account));
        verifyNoInteractions(accountRepository);
    }

    @Test
    void shouldDelegateToTheRepositoryWhenTheAccountIsValid()
    {
        Account account = mockValidAccount();

        service.saveAccount(account);

        verify(accountRepository).saveAccount(account);
    }

    private static Account mockValidAccount()
    {
        return Account.create(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), AccountStatus.ENABLED);
    }
}

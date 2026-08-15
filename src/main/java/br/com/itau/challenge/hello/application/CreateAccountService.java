package br.com.itau.challenge.hello.application;

import br.com.itau.challenge.hello.domain.exception.InvalidAccountException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.port.input.SaveAccountUseCase;
import br.com.itau.challenge.hello.port.output.SaveAccountRepository;
import org.springframework.stereotype.Service;

@Service
public class CreateAccountService implements SaveAccountUseCase
{
    private final SaveAccountRepository accountRepository;

    public CreateAccountService(SaveAccountRepository accountRepository)
    {
        this.accountRepository = accountRepository;
    }

    @Override
    public void saveAccount(Account account)
    {
        if (account.getAccountId() == null) {
            throw new InvalidAccountException("accountId must not be null");
        }
        if (account.getOwnerId() == null) {
            throw new InvalidAccountException("ownerId must not be null");
        }
        if (account.getCreatedAt() == null) {
            throw new InvalidAccountException("createdAt must not be null");
        }
        if (account.getStatus() == null) {
            throw new InvalidAccountException("status must not be null");
        }

        accountRepository.saveAccount(account);
    }
}

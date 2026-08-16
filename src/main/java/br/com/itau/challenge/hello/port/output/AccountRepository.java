package br.com.itau.challenge.hello.port.output;

import br.com.itau.challenge.hello.domain.model.account.Account;

import java.util.Optional;
import java.util.UUID;

public interface AccountRepository
{
    void saveAccount(Account account);

    Optional<Account> findAccountById(UUID accountId);
}

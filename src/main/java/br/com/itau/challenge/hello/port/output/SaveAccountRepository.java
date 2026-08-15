package br.com.itau.challenge.hello.port.output;

import br.com.itau.challenge.hello.domain.model.account.Account;

@FunctionalInterface
public interface SaveAccountRepository
{
    void saveAccount(Account account);
}

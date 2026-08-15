package br.com.itau.challenge.hello.port.input;

import br.com.itau.challenge.hello.domain.model.account.Account;

public interface SaveAccountUseCase
{
    void saveAccount(Account account);
}

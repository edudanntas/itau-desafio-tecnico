package br.com.itau.challenge.hello.domain.exception;

public class AccountDisabledException extends TransactionDeclinedException
{
    public AccountDisabledException()
    {
        super("ACCOUNT_DISABLED", "Account disabled");
    }
}

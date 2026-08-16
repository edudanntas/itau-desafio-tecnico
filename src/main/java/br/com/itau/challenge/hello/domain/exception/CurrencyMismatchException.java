package br.com.itau.challenge.hello.domain.exception;

public class CurrencyMismatchException extends TransactionDeclinedException
{
    public CurrencyMismatchException()
    {
        super("CURRENCY_MISMATCH", "Transaction currency is different from the original currency");
    }
}

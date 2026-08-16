package br.com.itau.challenge.hello.domain.exception;

public abstract class TransactionDeclinedException extends RuntimeException
{
    private final String reason;

    protected TransactionDeclinedException(String reason, String message)
    {
        super(message);
        this.reason = reason;
    }

    public String getReason()
    {
        return reason;
    }
}

package service;

public class DeleteUserResultado {

public enum Status {
    SUCESSO,
    SENHA_FORMATO_INVALIDO,
    SENHA_INCORRETA,
    TOKEN_INVALIDO,
    ULTIMO_ADMIN,
    ERRO_BANCO
}


    private final Status status;

    public DeleteUserResultado(Status status) {
        this.status = status;
    }

    public Status getStatus() {
        return status;
    }
}
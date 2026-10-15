package service;

public class UpdateUserResultado {

    public enum Status {
        SUCESSO,
        DADOS_INVALIDOS,
        NENHUM_DADO,
        TOKEN_INVALIDO,
        USUARIO_JA_EXISTE,
        ERRO_BANCO
    }

    private final Status status;

    public UpdateUserResultado(Status status) {
        this.status = status;
    }

    public Status getStatus() {
        return status;
    }
}
package service;

public class LoginResultado {

    public enum Status {
        SUCESSO,
        EMAIL_INVALIDO,
        SENHA_INVALIDA,
        CREDENCIAIS_INCORRETAS,
        SESSAO_ATIVA,
        ERRO_BANCO
    }

    private final Status status;
    private final String token;
    private final String role;

    public LoginResultado(Status status) {
        this(status, null, null);
    }

    public LoginResultado(
            Status status,
            String token,
            String role
    ) {
        this.status = status;
        this.token = token;
        this.role = role;
    }

    public Status getStatus() {
        return status;
    }

    public String getToken() {
        return token;
    }

    public String getRole() {
        return role;
    }
}

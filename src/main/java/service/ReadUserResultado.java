package service;

public class ReadUserResultado {

    public enum Status {
        SUCESSO,
        TOKEN_FORMATO_INVALIDO,
        TOKEN_INVALIDO,
        ERRO_BANCO
    }

    private final Status status;
    private final String user;
    private final String email;
    private final String role;
    private final String createdAt;

    public ReadUserResultado(Status status) {
        this(status, null, null, null, null);
    }

    public ReadUserResultado(
            Status status,
            String user,
            String email,
            String role,
            String createdAt
    ) {
        this.status = status;
        this.user = user;
        this.email = email;
        this.role = role;
        this.createdAt = createdAt;
    }

    public Status getStatus() {
        return status;
    }

    public String getUser() {
        return user;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public String getCreatedAt() {
        return createdAt;
    }
}
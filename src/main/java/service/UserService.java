package service;

import database.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import java.security.SecureRandom;

public class UserService {
    private static final String USER_REGEX =
            "^[a-z]{1,30}$";

    private static final String PASSWORD_REGEX =
            "^[A-Za-z0-9]{1,20}$";

    private static final String EMAIL_REGEX =
            "^[a-z0-9._-]+@[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}$";
    
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Object LOGIN_LOCK = new Object();

    public CadastroResultado cadastrarUsuario(
            String user,
            String email,
            String password
    ) {

        try {

            // Validacao do usuario
            if (user == null || !user.matches(USER_REGEX)) {
                return CadastroResultado.USUARIO_INVALIDO;
            }

            // Validacao da senha
            if (password == null || !password.matches(PASSWORD_REGEX)) {
                return CadastroResultado.SENHA_INVALIDA;
            }

            // Validacao do email
            if (email == null || !email.matches(EMAIL_REGEX)) {
                return CadastroResultado.EMAIL_INVALIDO;
            }

            // Verifica se o usuario ja existe
            if (usuarioExiste(user)) {
                return CadastroResultado.USUARIO_JA_EXISTE;
            }

            // Verifica se o email ja existe
            if (emailExiste(email)) {
                return CadastroResultado.EMAIL_JA_EXISTE;
            }

            String sql = """
                INSERT INTO users (
                    user,
                    email,
                    password,
                    role,
                    created_at
                )
                VALUES (?, ?, ?, 'user', ?)
                """;

            try (Connection conexao = Database.conectar();
                 PreparedStatement statement =
                         conexao.prepareStatement(sql)) {

                statement.setString(1, user);
                statement.setString(2, email);
                statement.setString(3, password);
                statement.setString(
                        4,
                        java.time.LocalDateTime.now().toString()
                );

                statement.executeUpdate();
            }

            return CadastroResultado.SUCESSO;

        } catch (SQLException e) {

            System.out.println(
                    "Erro ao cadastrar usuario: "
                    + e.getMessage()
            );

            return CadastroResultado.ERRO_BANCO;
        }
    }

    private boolean usuarioExiste(String user)
            throws SQLException {

        String sql = "SELECT id FROM users WHERE user = ?";

        try (Connection conexao = Database.conectar();
             PreparedStatement statement =
                     conexao.prepareStatement(sql)) {

            statement.setString(1, user);

            try (ResultSet resultado = statement.executeQuery()) {
                return resultado.next();
            }
        }
    }

    private boolean emailExiste(String email)
            throws SQLException {

        String sql = "SELECT id FROM users WHERE email = ?";

        try (Connection conexao = Database.conectar();
             PreparedStatement statement =
                     conexao.prepareStatement(sql)) {

            statement.setString(1, email);

            try (ResultSet resultado = statement.executeQuery()) {
                return resultado.next();
            }
        }
    }
    
    public LoginResultado fazerLogin(
            String email,
            String password
    ) {
        synchronized (LOGIN_LOCK) {
            try {

                // Validação do email
                if (email == null || !email.matches(EMAIL_REGEX)) {
                    return new LoginResultado(
                            LoginResultado.Status.EMAIL_INVALIDO
                    );
                }

                // Validação da senha
                if (password == null || !password.matches(PASSWORD_REGEX)) {
                    return new LoginResultado(
                            LoginResultado.Status.SENHA_INVALIDA
                    );
                }

                String sql = """
                    SELECT id, password, role, token, token_last_activity
                    FROM users
                    WHERE email = ?
                    """;

                try (Connection conexao = Database.conectar();
                     PreparedStatement statement =
                             conexao.prepareStatement(sql)) {

                    statement.setString(1, email);

                    try (ResultSet resultado = statement.executeQuery()) {

                        // Email não encontrado
                        if (!resultado.next()) {
                            return new LoginResultado(
                                    LoginResultado.Status.CREDENCIAIS_INCORRETAS
                            );
                        }

                        String senhaBanco =
                                resultado.getString("password");

                        // Senha incorreta
                        if (!senhaBanco.equals(password)) {
                            return new LoginResultado(
                                    LoginResultado.Status.CREDENCIAIS_INCORRETAS
                            );
                        }

                        String tokenAtual =
                                resultado.getString("token");

                        long ultimaAtividade =
                                resultado.getLong("token_last_activity");

                        long agora =
                                System.currentTimeMillis();

                        // Verifica se existe uma sessão ativa
                        if (tokenAtual != null) {

                            long trintaMinutos =
                                    30L * 60L * 1000L;

                            boolean sessaoExpirada =
                                    agora - ultimaAtividade
                                    >= trintaMinutos;

                            if (!sessaoExpirada) {

                                return new LoginResultado(
                                        LoginResultado.Status.SESSAO_ATIVA
                                );
                            }

                            // Sessão expirou.
                            // Vamos invalidar o token antigo.
                            String sqlExpirar = """
                                UPDATE users
                                SET token = NULL,
                                    token_last_activity = NULL
                                WHERE id = ?
                                """;

                            try (PreparedStatement statementExpirar =
                                         conexao.prepareStatement(sqlExpirar)) {

                                statementExpirar.setInt(
                                        1,
                                        resultado.getInt("id")
                                );

                                statementExpirar.executeUpdate();
                            }
                        }

                        // Gera um novo token
                        String novoToken;

                        do {
                            novoToken = gerarToken();

                        } while (tokenExiste(conexao, novoToken));

                        String role =
                                resultado.getString("role");

                        // Salva o novo token e o horário da atividade
                        String sqlAtualizar = """
                            UPDATE users
                            SET token = ?,
                                token_last_activity = ?
                            WHERE id = ?
                            """;

                        try (PreparedStatement statementAtualizar =
                                     conexao.prepareStatement(sqlAtualizar)) {

                            statementAtualizar.setString(1, novoToken);
                            statementAtualizar.setLong(2, agora);
                            statementAtualizar.setInt(
                                    3,
                                    resultado.getInt("id")
                            );

                            statementAtualizar.executeUpdate();
                        }

                        return new LoginResultado(
                                LoginResultado.Status.SUCESSO,
                                novoToken,
                                role
                        );
                    }
                }

            } catch (SQLException e) {

                System.out.println(
                        "Erro ao realizar login: "
                        + e.getMessage()
                );

                return new LoginResultado(
                        LoginResultado.Status.ERRO_BANCO
                );
            }
        }
    }
    
    private String gerarToken() {

        byte[] bytes = new byte[32];

        RANDOM.nextBytes(bytes);

        StringBuilder token =
                new StringBuilder(64);

        for (byte b : bytes) {
            token.append(String.format("%02x", b));
        }

        return token.toString();
    }
    
    private boolean tokenExiste(
            Connection conexao,
            String token
    ) throws SQLException {

        String sql = """
            SELECT id
            FROM users
            WHERE token = ?
            """;

        try (PreparedStatement statement =
                     conexao.prepareStatement(sql)) {

            statement.setString(1, token);

            try (ResultSet resultado =
                         statement.executeQuery()) {

                return resultado.next();
            }
        }
    }
    
    public LogoutResultado fazerLogout(String token) {

        try {

            if (token == null || !token.matches("^[a-f0-9]{64}$")) {
                return LogoutResultado.TOKEN_FORMATO_INVALIDO;
            }

            String sql = """
                UPDATE users
                SET token = NULL,
                    token_last_activity = NULL
                WHERE token = ?
                """;

            try (Connection conexao = Database.conectar();
                 PreparedStatement statement =
                         conexao.prepareStatement(sql)) {

                statement.setString(1, token);

                int linhasAlteradas =
                        statement.executeUpdate();

                if (linhasAlteradas == 0) {
                    return LogoutResultado.TOKEN_INVALIDO;
                }

                return LogoutResultado.SUCESSO;
            }

        } catch (SQLException e) {

            System.out.println(
                    "Erro ao realizar logout: "
                    + e.getMessage()
            );

            return LogoutResultado.ERRO_BANCO;
        }
    }
    
    public ReadUserResultado readUser(String token) {

        if (token == null || !token.matches("^[a-f0-9]{64}$")) {
            return new ReadUserResultado(
                ReadUserResultado.Status.TOKEN_FORMATO_INVALIDO
            );
        }

        try (Connection conexao = Database.conectar()) {

            if (!validarERenovarToken(conexao, token)) {
                return new ReadUserResultado(
                    ReadUserResultado.Status.TOKEN_INVALIDO
                );
            }

            String sql = """
                SELECT user, email, role, created_at
                FROM users
                WHERE token = ?
                """;

            try (PreparedStatement statement = conexao.prepareStatement(sql)) {

                statement.setString(1, token);

                try (ResultSet resultado = statement.executeQuery()) {

                    if (!resultado.next()) {
                        return new ReadUserResultado(
                            ReadUserResultado.Status.TOKEN_INVALIDO
                        );
                    }

                    return new ReadUserResultado(
                        ReadUserResultado.Status.SUCESSO,
                        resultado.getString("user"),
                        resultado.getString("email"),
                        resultado.getString("role"),
                        resultado.getString("created_at")
                    );
                }
            }

        } catch (SQLException e) {
            e.printStackTrace();

            return new ReadUserResultado(
                ReadUserResultado.Status.ERRO_BANCO
            );
        }
    }
    
    public UpdateUserResultado atualizarUsuario(
            String token,
            String novoUsuario,
            String novaSenha) {

        if (token == null || !token.matches("^[a-f0-9]{64}$")) {
            return new UpdateUserResultado(
                UpdateUserResultado.Status.TOKEN_INVALIDO
            );
        }

        if (novoUsuario == null || novaSenha == null) {
            return new UpdateUserResultado(
                UpdateUserResultado.Status.DADOS_INVALIDOS
            );
        }
        
        if (novoUsuario.isEmpty() && novaSenha.isEmpty()) {
            return new UpdateUserResultado(
                UpdateUserResultado.Status.NENHUM_DADO
            );
        }

        if (!novoUsuario.isEmpty()
                && !novoUsuario.matches(USER_REGEX)) {

            return new UpdateUserResultado(
                UpdateUserResultado.Status.DADOS_INVALIDOS
            );
        }

        if (!novaSenha.isEmpty()
                && !novaSenha.matches(PASSWORD_REGEX)) {

            return new UpdateUserResultado(
                UpdateUserResultado.Status.DADOS_INVALIDOS
            );
        }

        try (Connection conexao = Database.conectar()) {

            if (!validarERenovarToken(conexao, token)) {
                return new UpdateUserResultado(
                    UpdateUserResultado.Status.TOKEN_INVALIDO
                );
            }

            String sqlBusca = """
                SELECT user, password
                FROM users
                WHERE token = ?
                """;

            String usuarioAtual;
            String senhaAtual;

            try (PreparedStatement statement =
                    conexao.prepareStatement(sqlBusca)) {

                statement.setString(1, token);

                try (ResultSet resultado = statement.executeQuery()) {

                    if (!resultado.next()) {
                        return new UpdateUserResultado(
                            UpdateUserResultado.Status.TOKEN_INVALIDO
                        );
                    }

                    usuarioAtual = resultado.getString("user");
                    senhaAtual = resultado.getString("password");
                }
            }

            String usuarioFinal = novoUsuario.isEmpty()
                    ? usuarioAtual
                    : novoUsuario;

            String senhaFinal = novaSenha.isEmpty()
                    ? senhaAtual
                    : novaSenha;

            if (!usuarioFinal.equals(usuarioAtual)) {

                String sqlUsuario = """
                    SELECT id
                    FROM users
                    WHERE user = ?
                    """;

                try (PreparedStatement statement =
                        conexao.prepareStatement(sqlUsuario)) {

                    statement.setString(1, usuarioFinal);

                    try (ResultSet resultado = statement.executeQuery()) {

                        if (resultado.next()) {
                            return new UpdateUserResultado(
                                UpdateUserResultado.Status.USUARIO_JA_EXISTE
                            );
                        }
                    }
                }
            }

            String sqlUpdate = """
                UPDATE users
                SET user = ?,
                    password = ?
                WHERE token = ?
                """;

            try (PreparedStatement statement =
                    conexao.prepareStatement(sqlUpdate)) {

                statement.setString(1, usuarioFinal);
                statement.setString(2, senhaFinal);
                statement.setString(3, token);

                statement.executeUpdate();
            }

            return new UpdateUserResultado(
                UpdateUserResultado.Status.SUCESSO
            );

        } catch (SQLException e) {
            e.printStackTrace();

            return new UpdateUserResultado(
                UpdateUserResultado.Status.ERRO_BANCO
            );
        }
    }
    
    public DeleteUserResultado deletarUsuario(
            String token,
            String password) {

        if (token == null || !token.matches("^[a-f0-9]{64}$")) {
            return new DeleteUserResultado(
                DeleteUserResultado.Status.TOKEN_INVALIDO
            );
        }

        if (password == null
                || !password.matches(PASSWORD_REGEX)) {

            return new DeleteUserResultado(
                DeleteUserResultado.Status.SENHA_FORMATO_INVALIDO
            );
        }

        try (Connection conexao = Database.conectar()) {

            if (!validarERenovarToken(conexao, token)) {
                return new DeleteUserResultado(
                    DeleteUserResultado.Status.TOKEN_INVALIDO
                );
            }

            String sqlBusca = """
                SELECT id, password, role
                FROM users
                WHERE token = ?
                """;

            int id;
            String senhaAtual;
            String role;

            try (PreparedStatement statement =
                    conexao.prepareStatement(sqlBusca)) {

                statement.setString(1, token);

                try (ResultSet resultado = statement.executeQuery()) {

                    if (!resultado.next()) {
                        return new DeleteUserResultado(
                            DeleteUserResultado.Status.TOKEN_INVALIDO
                        );
                    }

                    id = resultado.getInt("id");
                    senhaAtual = resultado.getString("password");
                    role = resultado.getString("role");
                }
            }

            if (!senhaAtual.equals(password)) {
                return new DeleteUserResultado(
                    DeleteUserResultado.Status.SENHA_INCORRETA
                );
            }

            if ("admin".equals(role)) {

                String sqlAdmins = """
                    SELECT COUNT(*)
                    FROM users
                    WHERE role = 'admin'
                    """;

                try (PreparedStatement statement =
                        conexao.prepareStatement(sqlAdmins);
                     ResultSet resultado = statement.executeQuery()) {

                    if (resultado.next()
                            && resultado.getInt(1) <= 1) {

                        return new DeleteUserResultado(
                            DeleteUserResultado.Status.ULTIMO_ADMIN
                        );
                    }
                }
            }

            String sqlDelete = """
                DELETE FROM users
                WHERE id = ?
                """;

            try (PreparedStatement statement =
                    conexao.prepareStatement(sqlDelete)) {

                statement.setInt(1, id);
                statement.executeUpdate();
            }

            return new DeleteUserResultado(
                DeleteUserResultado.Status.SUCESSO
            );

        } catch (SQLException e) {

            e.printStackTrace();

            return new DeleteUserResultado(
                DeleteUserResultado.Status.ERRO_BANCO
            );
        }
    }
    
    private boolean validarERenovarToken(Connection conexao, String token)
            throws SQLException {

        String sql = """
            SELECT token_last_activity
            FROM users
            WHERE token = ?
            """;

        try (PreparedStatement statement = conexao.prepareStatement(sql)) {

            statement.setString(1, token);

            try (ResultSet resultado = statement.executeQuery()) {

                if (!resultado.next()) {
                    return false;
                }

                long ultimaAtividade = resultado.getLong("token_last_activity");
                long agora = System.currentTimeMillis();

                long trintaMinutos = 30 * 60 * 1000;

                if (agora - ultimaAtividade > trintaMinutos) {

                    String sqlExpirar = """
                        UPDATE users
                        SET token = NULL,
                            token_last_activity = NULL
                        WHERE token = ?
                        """;

                    try (PreparedStatement expirar =
                            conexao.prepareStatement(sqlExpirar)) {

                        expirar.setString(1, token);
                        expirar.executeUpdate();
                    }

                    return false;
                }

                String sqlRenovar = """
                    UPDATE users
                    SET token_last_activity = ?
                    WHERE token = ?
                    """;

                try (PreparedStatement renovar =
                        conexao.prepareStatement(sqlRenovar)) {

                    renovar.setLong(1, agora);
                    renovar.setString(2, token);
                    renovar.executeUpdate();
                }

                return true;
            }
        }
    }
}

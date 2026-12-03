package service;

import database.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class UserService {
    private static final String USER_REGEX =
            "^[a-z]{1,30}$";

    private static final String PASSWORD_REGEX =
            "^[A-Za-z0-9]{1,20}$";

    private static final String EMAIL_REGEX =
            "^[a-z0-9._-]+@[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}$";
    
    private static final SecureRandom RANDOM = new SecureRandom();
    static final Object LOGIN_LOCK = new Object();
    // Whitelist mantida pelo servidor: o cliente nunca determina suas permissoes.
    private static final Set<String> TOKENS_ADMIN =
            ConcurrentHashMap.newKeySet();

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
            if (email == null || email.length() > 100 || !email.matches(EMAIL_REGEX)) {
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
                if (email == null || email.length() > 100 || !email.matches(EMAIL_REGEX)) {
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
                            if (tokenAtual != null) {
                                TOKENS_ADMIN.remove(tokenAtual);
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

                        if ("admin".equals(role)) {
                            TOKENS_ADMIN.add(novoToken);
                        } else {
                            TOKENS_ADMIN.remove(novoToken);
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

                TOKENS_ADMIN.remove(token);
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
        synchronized (LOGIN_LOCK) {
            return deletarUsuarioInterno(token, password);
        }
    }

    private DeleteUserResultado deletarUsuarioInterno(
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
            conexao.setAutoCommit(false);
            try {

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

            // Regra 3.13: remover todas as reservas (passadas e futuras)
            // e a conta na mesma transacao, evitando exclusao parcial.
            try (PreparedStatement apagarReservas = conexao.prepareStatement(
                    "DELETE FROM reservations WHERE user = (SELECT user FROM users WHERE id = ?)")) {
                apagarReservas.setInt(1, id);
                apagarReservas.executeUpdate();
            }

            try (PreparedStatement statement =
                    conexao.prepareStatement("DELETE FROM users WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }

            conexao.commit();
            TOKENS_ADMIN.remove(token);
            return new DeleteUserResultado(
                DeleteUserResultado.Status.SUCESSO
            );

            } catch (SQLException | RuntimeException e) {
                conexao.rollback();
                throw e;
            } finally {
                conexao.setAutoCommit(true);
            }

        } catch (SQLException e) {

            e.printStackTrace();

            return new DeleteUserResultado(
                DeleteUserResultado.Status.ERRO_BANCO
            );
        }
    }
    

    // EP-2: operacoes administrativas. Todas identificam o autor pelo token.
    private String validarAdmin(Connection conexao, String token)
            throws SQLException {
        if (token == null || !token.matches("^[a-f0-9]{64}$")) {
            return "400";
        }
        if (!validarERenovarToken(conexao, token)) {
            return "401";
        }
        return TOKENS_ADMIN.contains(token) ? "200" : "403";
    }

    public OperationResult listarUsuariosAdmin(String token) {
        try (Connection conexao = Database.conectar()) {
            String acesso = validarAdmin(conexao, token);
            if (!"200".equals(acesso)) {
                return OperationResult.erro(acesso,
                        "400".equals(acesso) ? "Token em formato invalido"
                                : "401".equals(acesso) ? "Token invalido ou expirado"
                                : "Permissao insuficiente");
            }

            List<Map<String, Object>> usuarios = new ArrayList<>();
            String sql = "SELECT user, email, role FROM users ORDER BY user";
            try (PreparedStatement ps = conexao.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("user", rs.getString("user"));
                    item.put("email", rs.getString("email"));
                    item.put("role", rs.getString("role"));
                    usuarios.add(item);
                }
            }
            Map<String, Object> dados = new LinkedHashMap<>();
            dados.put("count", String.valueOf(usuarios.size()));
            dados.put("users", usuarios);
            return OperationResult.sucesso(
                    "Consulta realizada com sucesso", dados);
        } catch (SQLException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    public OperationResult lerUsuarioAdmin(String token, String targetUser) {
        if (targetUser == null || !targetUser.matches(USER_REGEX)) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }
        try (Connection conexao = Database.conectar()) {
            String acesso = validarAdmin(conexao, token);
            if (!"200".equals(acesso)) {
                return OperationResult.erro(acesso,
                        "401".equals(acesso) ? "Token invalido ou expirado"
                                : "400".equals(acesso) ? "Dados em formato invalido"
                                : "Permissao insuficiente");
            }
            String sql = "SELECT user, email, role, created_at FROM users WHERE user = ?";
            try (PreparedStatement ps = conexao.prepareStatement(sql)) {
                ps.setString(1, targetUser);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return OperationResult.erro("404", "Usuario nao encontrado");
                    }
                    Map<String, Object> dados = new LinkedHashMap<>();
                    dados.put("user", rs.getString("user"));
                    dados.put("email", rs.getString("email"));
                    dados.put("role", rs.getString("role"));
                    dados.put("created_at", rs.getString("created_at"));
                    return OperationResult.sucesso("Consulta realizada com sucesso", dados);
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    public OperationResult atualizarUsuarioAdmin(
            String token, String targetUser, String novoUsuario,
            String novaSenha, String novoRole) {
        synchronized (LOGIN_LOCK) {
            return atualizarUsuarioAdminInterno(token, targetUser, novoUsuario, novaSenha, novoRole);
        }
    }

    private OperationResult atualizarUsuarioAdminInterno(
            String token, String targetUser, String novoUsuario,
            String novaSenha, String novoRole) {

        if (targetUser == null || !targetUser.matches(USER_REGEX)
                || novoUsuario == null || novaSenha == null || novoRole == null) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }
        if (novoUsuario.isEmpty() && novaSenha.isEmpty() && novoRole.isEmpty()) {
            return OperationResult.erro("400", "Nenhum dado para atualizar");
        }
        if (!novoUsuario.isEmpty() && !novoUsuario.matches(USER_REGEX)) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }
        if (!novaSenha.isEmpty() && !novaSenha.matches(PASSWORD_REGEX)) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }
        if (!novoRole.isEmpty() && !novoRole.equals("user") && !novoRole.equals("admin")) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }

        try (Connection conexao = Database.conectar()) {
            conexao.setAutoCommit(false);
            try {
                String acesso = validarAdmin(conexao, token);
                if (!"200".equals(acesso)) {
                    if ("403".equals(acesso)) conexao.commit();
                    else conexao.rollback();
                    return OperationResult.erro(acesso,
                            "401".equals(acesso) ? "Token invalido ou expirado"
                                    : "400".equals(acesso) ? "Dados em formato invalido"
                                    : "Permissao insuficiente");
                }

                int id;
                String userAtual, roleAtual, tokenAlvo;
                try (PreparedStatement ps = conexao.prepareStatement(
                        "SELECT id, user, role, token FROM users WHERE user = ?")) {
                    ps.setString(1, targetUser);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conexao.commit();
                            return OperationResult.erro("404", "Usuario nao encontrado");
                        }
                        id = rs.getInt("id");
                        userAtual = rs.getString("user");
                        roleAtual = rs.getString("role");
                        tokenAlvo = rs.getString("token");
                    }
                }

                String userFinal = novoUsuario.isEmpty() ? userAtual : novoUsuario;
                String roleFinal = novoRole.isEmpty() ? roleAtual : novoRole;
                if (!userFinal.equals(userAtual)) {
                    try (PreparedStatement ps = conexao.prepareStatement(
                            "SELECT id FROM users WHERE user = ? AND id <> ?")) {
                        ps.setString(1, userFinal);
                        ps.setInt(2, id);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                conexao.commit();
                                return OperationResult.erro("409", "Usuario ja esta em uso");
                            }
                        }
                    }
                }

                if ("admin".equals(roleAtual) && "user".equals(roleFinal)) {
                    try (PreparedStatement ps = conexao.prepareStatement(
                            "SELECT COUNT(*) FROM users WHERE role = 'admin'");
                         ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt(1) <= 1) {
                            conexao.commit();
                            return OperationResult.erro("403",
                                    "Nao e possivel remover o ultimo administrador");
                        }
                    }
                }

                String sql = """
                    UPDATE users
                    SET user = ?, password = ?, role = ?
                    WHERE id = ?
                    """;
                try (PreparedStatement ps = conexao.prepareStatement(sql)) {
                    ps.setString(1, userFinal);
                    ps.setString(2, novaSenha.isEmpty() ? buscarSenha(conexao, id) : novaSenha);
                    ps.setString(3, roleFinal);
                    ps.setInt(4, id);
                    ps.executeUpdate();
                }

                conexao.commit();
                if (tokenAlvo != null) {
                    if ("admin".equals(roleFinal)) TOKENS_ADMIN.add(tokenAlvo);
                    else TOKENS_ADMIN.remove(tokenAlvo);
                }
                return OperationResult.sucesso("Dados atualizados com sucesso", null);
            } catch (SQLException | RuntimeException e) {
                conexao.rollback();
                throw e;
            } finally {
                conexao.setAutoCommit(true);
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    private String buscarSenha(Connection conexao, int id) throws SQLException {
        try (PreparedStatement ps = conexao.prepareStatement(
                "SELECT password FROM users WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : "";
            }
        }
    }

    public OperationResult deletarUsuarioAdmin(String token, String targetUser) {
        synchronized (LOGIN_LOCK) {
            return deletarUsuarioAdminInterno(token, targetUser);
        }
    }

    private OperationResult deletarUsuarioAdminInterno(String token, String targetUser) {
        if (targetUser == null || !targetUser.matches(USER_REGEX)) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }
        try (Connection conexao = Database.conectar()) {
            conexao.setAutoCommit(false);
            try {
                String acesso = validarAdmin(conexao, token);
                if (!"200".equals(acesso)) {
                    if ("403".equals(acesso)) conexao.commit();
                    else conexao.rollback();
                    return OperationResult.erro(acesso,
                            "401".equals(acesso) ? "Token invalido ou expirado"
                                    : "400".equals(acesso) ? "Dados em formato invalido"
                                    : "Permissao insuficiente");
                }

                String roleAlvo, tokenAlvo;
                try (PreparedStatement ps = conexao.prepareStatement(
                        "SELECT role, token FROM users WHERE user = ?")) {
                    ps.setString(1, targetUser);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conexao.commit();
                            return OperationResult.erro("404", "Usuario nao encontrado");
                        }
                        roleAlvo = rs.getString("role");
                        tokenAlvo = rs.getString("token");
                    }
                }

                if ("admin".equals(roleAlvo)) {
                    try (PreparedStatement ps = conexao.prepareStatement(
                            "SELECT COUNT(*) FROM users WHERE role = 'admin'");
                         ResultSet rs = ps.executeQuery()) {
                        if (rs.next() && rs.getInt(1) <= 1) {
                            conexao.commit();
                            return OperationResult.erro("403",
                                    "Nao e possivel remover o ultimo administrador");
                        }
                    }
                }

                try (PreparedStatement apagarReservas = conexao.prepareStatement(
                        "DELETE FROM reservations WHERE user = ?")) {
                    apagarReservas.setString(1, targetUser);
                    apagarReservas.executeUpdate();
                }
                try (PreparedStatement ps = conexao.prepareStatement(
                        "DELETE FROM users WHERE user = ?")) {
                    ps.setString(1, targetUser);
                    ps.executeUpdate();
                }
                conexao.commit();
                if (tokenAlvo != null) TOKENS_ADMIN.remove(tokenAlvo);
                return OperationResult.sucesso("Usuario removido com sucesso", null);
            } catch (SQLException | RuntimeException e) {
                conexao.rollback();
                throw e;
            } finally {
                conexao.setAutoCommit(true);
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    // Usado pelo RoomService: token valido (200), expirado (401), sem permissao (403).
    public String verificarAdmin(String token) {
        try (Connection conexao = Database.conectar()) {
            return validarAdmin(conexao, token);
        } catch (SQLException e) {
            e.printStackTrace();
            return "500";
        }
    }

    public String verificarTokenLogado(String token) {
        if (token == null || !token.matches("^[a-f0-9]{64}$")) return "400";
        try (Connection conexao = Database.conectar()) {
            return validarERenovarToken(conexao, token) ? "200" : "401";
        } catch (SQLException e) {
            e.printStackTrace();
            return "500";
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

                if (agora - ultimaAtividade >= trintaMinutos) {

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

                    TOKENS_ADMIN.remove(token);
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

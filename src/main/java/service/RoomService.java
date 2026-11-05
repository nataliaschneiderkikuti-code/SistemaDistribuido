package service;

import database.Database;
import java.sql.*;
import java.util.*;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;

public class RoomService {
    private static final String NAME_REGEX = "^[A-Za-z0-9 -]{1,30}$";
    private static final String CAPACITY_REGEX = "^[1-9][0-9]{0,3}$";
    private static final String LOCATION_REGEX = "^[A-Za-z0-9 ,.-]{1,60}$";
    private static final Gson GSON = new Gson();
    private static final Type RESOURCE_LIST = new TypeToken<List<String>>(){}.getType();
    private final UserService userService = new UserService();

    public OperationResult criarSala(String token, String name, String capacity,
            String location, List<String> resources) {
        synchronized (UserService.LOGIN_LOCK) {
            return criarSalaInterno(token, name, capacity, location, resources);
        }
    }

    private OperationResult criarSalaInterno(String token, String name, String capacity,
            String location, List<String> resources) {
        if (!validarSala(name, capacity, location, resources)) {
            return OperationResult.erro("400", "Dados da sala em formato invalido");
        }
        String acesso = userService.verificarAdmin(token);
        if (!"200".equals(acesso)) return erroSalaAcesso(acesso);
        try (Connection c = Database.conectar()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id FROM rooms WHERE name = ?")) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return OperationResult.erro("409", "Sala ja cadastrada");
                }
            }
            String sql = """
                INSERT INTO rooms(name, capacity, location, resources, room_status)
                VALUES(?, ?, ?, ?, 'active')
                """;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, name);
                ps.setString(2, capacity);
                ps.setString(3, location);
                ps.setString(4, GSON.toJson(resources));
                ps.executeUpdate();
            }
            String id;
            try (PreparedStatement ps = c.prepareStatement("SELECT last_insert_rowid()");
                 ResultSet rs = ps.executeQuery()) {
                id = rs.next() ? String.valueOf(rs.getLong(1)) : "";
            }
            Map<String,Object> data = new LinkedHashMap<>();
            data.put("room_id", id);
            return OperationResult.criado("Sala cadastrada com sucesso", data);
        } catch (SQLException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    public OperationResult listarSalas(String token) {
        String acesso = userService.verificarTokenLogado(token);
        if (!"200".equals(acesso)) return erroFiltrosAcesso(acesso);
        try (Connection c = Database.conectar();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, name, capacity, location, resources, room_status FROM rooms ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            List<Map<String,Object>> salas = new ArrayList<>();
            while (rs.next()) salas.add(mapearSala(rs));
            Map<String,Object> data = new LinkedHashMap<>();
            data.put("count", String.valueOf(salas.size()));
            data.put("rooms", salas);
            return OperationResult.sucesso("Consulta realizada com sucesso", data);
        } catch (SQLException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    public OperationResult lerSala(String token, String roomId) {
        String acesso = userService.verificarTokenLogado(token);
        if (!"200".equals(acesso)) return erroDadosAcesso(acesso);
        if (roomId == null || !roomId.matches("^[0-9]{1,10}$"))
            return OperationResult.erro("400", "Dados em formato invalido");
        try (Connection c = Database.conectar();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, name, capacity, location, resources, room_status FROM rooms WHERE id = ?")) {
            ps.setLong(1, Long.parseLong(roomId));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return OperationResult.erro("404", "Sala nao encontrada");
                Map<String,Object> data = mapearSala(rs);
                return OperationResult.sucesso("Consulta realizada com sucesso", data);
            }
        } catch (SQLException | NumberFormatException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    public OperationResult atualizarSala(String token, String roomId, String name,
            String capacity, String location, List<String> resources, String roomStatus) {
        synchronized (UserService.LOGIN_LOCK) {
            return atualizarSalaInterno(token, roomId, name, capacity, location, resources, roomStatus);
        }
    }

    private OperationResult atualizarSalaInterno(String token, String roomId, String name,
            String capacity, String location, List<String> resources, String roomStatus) {
        if (roomId == null || !roomId.matches("^[0-9]{1,10}$")
                || name == null || capacity == null || location == null
                || resources == null || roomStatus == null
                || resources.stream().anyMatch(Objects::isNull)) {
            return OperationResult.erro("400", "Dados da sala em formato invalido");
        }
        if (!name.isEmpty() && !name.matches(NAME_REGEX)
                || !capacity.isEmpty() && !capacity.matches(CAPACITY_REGEX)
                || !location.isEmpty() && !location.matches(LOCATION_REGEX)
                || !roomStatus.isEmpty() && !roomStatus.matches("^(active|inactive)$")) {
            return OperationResult.erro("400", "Dados da sala em formato invalido");
        }
        String acesso = userService.verificarAdmin(token);
        if (!"200".equals(acesso)) return erroSalaAcesso(acesso);
        try (Connection c = Database.conectar()) {
            long id = Long.parseLong(roomId);
            String nomeAtual, capacidadeAtual, localAtual, statusAtual;
            List<String> recursosAtuais;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT name, capacity, location, resources, room_status FROM rooms WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return OperationResult.erro("404", "Sala nao encontrada");
                    nomeAtual = rs.getString("name");
                    capacidadeAtual = rs.getString("capacity");
                    localAtual = rs.getString("location");
                    recursosAtuais = GSON.fromJson(rs.getString("resources"), RESOURCE_LIST);
                    statusAtual = rs.getString("room_status");
                }
            }
            String nomeFinal = name.isEmpty() ? nomeAtual : name;
            String capacidadeFinal = capacity.isEmpty() ? capacidadeAtual : capacity;
            String localFinal = location.isEmpty() ? localAtual : location;
            String statusFinal = roomStatus.isEmpty() ? statusAtual : roomStatus;
            if (!nomeFinal.equals(nomeAtual)) {
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT id FROM rooms WHERE name = ? AND id <> ?")) {
                    ps.setString(1, nomeFinal); ps.setLong(2, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) return OperationResult.erro("409", "Sala ja cadastrada");
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("""
                    UPDATE rooms SET name = ?, capacity = ?, location = ?,
                        resources = ?, room_status = ? WHERE id = ?
                    """)) {
                ps.setString(1, nomeFinal);
                ps.setString(2, capacidadeFinal);
                ps.setString(3, localFinal);
                // O protocolo define resources como lista completa na atualizacao.
                ps.setString(4, GSON.toJson(resources));
                ps.setString(5, statusFinal);
                ps.setLong(6, id);
                ps.executeUpdate();
            }
            return OperationResult.sucesso("Sala atualizada com sucesso", null);
        } catch (SQLException | NumberFormatException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    public OperationResult excluirSala(String token, String roomId) {
        synchronized (UserService.LOGIN_LOCK) {
            return excluirSalaInterno(token, roomId);
        }
    }

    private OperationResult excluirSalaInterno(String token, String roomId) {
        if (roomId == null || !roomId.matches("^[0-9]{1,10}$"))
            return OperationResult.erro("400", "Dados em formato invalido");
        String acesso = userService.verificarAdmin(token);
        if (!"200".equals(acesso)) return erroDadosAcesso(acesso);
        try (Connection c = Database.conectar();
             PreparedStatement ps = c.prepareStatement("DELETE FROM rooms WHERE id = ?")) {
            ps.setLong(1, Long.parseLong(roomId));
            if (ps.executeUpdate() == 0)
                return OperationResult.erro("404", "Sala nao encontrada");
            return OperationResult.sucesso("Sala removida com sucesso", null);
        } catch (SQLException | NumberFormatException e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }

    private Map<String,Object> mapearSala(ResultSet rs) throws SQLException {
        Map<String,Object> sala = new LinkedHashMap<>();
        sala.put("room_id", String.valueOf(rs.getLong("id")));
        sala.put("name", rs.getString("name"));
        sala.put("capacity", rs.getString("capacity"));
        sala.put("location", rs.getString("location"));
        List<String> resources = GSON.fromJson(rs.getString("resources"), RESOURCE_LIST);
        sala.put("resources", resources == null ? List.of() : resources);
        sala.put("room_status", rs.getString("room_status"));
        return sala;
    }

    private boolean validarSala(String name, String capacity, String location,
            List<String> resources) {
        return name != null && name.matches(NAME_REGEX)
                && capacity != null && capacity.matches(CAPACITY_REGEX)
                && location != null && location.matches(LOCATION_REGEX)
                && resources != null && resources.stream().allMatch(Objects::nonNull);
    }

    private OperationResult erroSalaAcesso(String status) {
        if ("401".equals(status)) return OperationResult.erro("401", "Token invalido ou expirado");
        if ("400".equals(status)) return OperationResult.erro("400", "Dados da sala em formato invalido");
        if ("403".equals(status)) return OperationResult.erro("403", "Permissao insuficiente");
        return OperationResult.erro("500", "Erro interno do servidor");
    }

    private OperationResult erroFiltrosAcesso(String status) {
        if ("401".equals(status)) return OperationResult.erro("401", "Token invalido ou expirado");
        if ("400".equals(status)) return OperationResult.erro("400", "Filtros em formato invalido");
        return OperationResult.erro("500", "Erro interno do servidor");
    }

    private OperationResult erroDadosAcesso(String status) {
        if ("401".equals(status)) return OperationResult.erro("401", "Token invalido ou expirado");
        if ("400".equals(status)) return OperationResult.erro("400", "Dados em formato invalido");
        if ("403".equals(status)) return OperationResult.erro("403", "Permissao insuficiente");
        return OperationResult.erro("500", "Erro interno do servidor");
    }
}

/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {
    private static final String URL = "jdbc:sqlite:sistema.db";

    public static Connection conectar() throws SQLException {
        return DriverManager.getConnection(URL);
    }

    public static void inicializar() throws SQLException {

        String sql = """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user TEXT NOT NULL UNIQUE,
                email TEXT NOT NULL UNIQUE,
                password TEXT NOT NULL,
                role TEXT NOT NULL DEFAULT 'user',
                token TEXT UNIQUE,
                token_last_activity INTEGER,
                created_at TEXT NOT NULL
            )   
            """;

        try (Connection conexao = conectar();
             Statement statement = conexao.createStatement()) {

            statement.execute(sql);

            String sqlSalas = """
                CREATE TABLE IF NOT EXISTS rooms (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL UNIQUE,
                    capacity TEXT NOT NULL,
                    location TEXT NOT NULL,
                    resources TEXT NOT NULL,
                    room_status TEXT NOT NULL DEFAULT 'active',
                    slots TEXT NOT NULL DEFAULT '[]'
                )
                """;
            statement.execute(sqlSalas);
            // Migração compatível com bancos criados antes do protocolo 2.8.
            boolean possuiSlots = false;
            try (var colunas = statement.executeQuery("PRAGMA table_info(rooms)")) {
                while (colunas.next()) if ("slots".equalsIgnoreCase(colunas.getString("name"))) possuiSlots = true;
            }
            if (!possuiSlots) statement.executeUpdate("ALTER TABLE rooms ADD COLUMN slots TEXT NOT NULL DEFAULT '[]'");

            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS reservations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    room_id INTEGER NOT NULL,
                    user TEXT NOT NULL,
                    date TEXT NOT NULL,
                    start_time TEXT NOT NULL,
                    end_time TEXT NOT NULL,
                    topic TEXT NOT NULL,
                    participants TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY(room_id) REFERENCES rooms(id) ON DELETE CASCADE,
                    FOREIGN KEY(user) REFERENCES users(user) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_reservations_room_date ON reservations(room_id, date)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_reservations_user ON reservations(user)");

            // Conta administrativa padrao definida na regra 3.15 do protocolo.
            int quantidadeAdmins;
            try (var rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM users WHERE role = 'admin'")) {
                quantidadeAdmins = rs.next() ? rs.getInt(1) : 0;
            }
            if (quantidadeAdmins == 0) {
                statement.executeUpdate("""
                    INSERT OR IGNORE INTO users
                        (user, email, password, role, created_at)
                    VALUES
                        ('admin', 'admin@admin.com', 'admin', 'admin',
                         datetime('now', 'localtime'))
                    """);
            }
        }
    }
}

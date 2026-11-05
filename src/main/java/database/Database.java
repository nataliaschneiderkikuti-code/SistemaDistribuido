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
                    room_status TEXT NOT NULL DEFAULT 'active'
                )
                """;
            statement.execute(sqlSalas);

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

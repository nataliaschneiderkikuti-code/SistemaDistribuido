package com.mycompany.projetosd;

import java.sql.Connection;
import java.sql.DriverManager;


public class ProjetoSD {

    public static void main(String[] args) {
         String url = "jdbc:sqlite:sistema.db";

        try (Connection conexao = DriverManager.getConnection(url)) {

            System.out.println("Conexao com SQLite realizada!");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

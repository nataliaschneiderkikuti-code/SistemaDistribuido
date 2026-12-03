package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Scanner;
import database.Database;
import java.sql.SQLException;

public class ServerConsole {
    public static void main(String[] args) {
        try {
            Database.inicializar();
            System.out.println("Banco de dados inicializado.");
        } catch (SQLException e) {
            System.out.println(
                "Erro ao inicializar o banco: " + e.getMessage()
            );
            return;
        }   
        
        Scanner scanner = new Scanner(System.in);

        System.out.print("Digite a porta do servidor: ");
        int porta = scanner.nextInt();

        try (ServerSocket serverSocket = new ServerSocket(porta)) {

            System.out.println("Servidor iniciado.");
            System.out.println("Aguardando conexoes...");

            while (true) {

                Socket socket = serverSocket.accept();

                System.out.println(
                    "Cliente conectado: "
                    + socket.getInetAddress().getHostAddress()
                );

                Thread thread = new Thread(
                    new ClientHandler(socket)
                );

                thread.start();
            }

        } catch (IOException e) {
            System.out.println("Erro no servidor: " + e.getMessage());
        }
    }
}

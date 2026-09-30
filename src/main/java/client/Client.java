package client;

import model.Message;
import util.JsonUtil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class Client {

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        System.out.print("Digite o IP do servidor: ");
        String ip = scanner.nextLine();

        System.out.print("Digite a porta do servidor: ");
        int porta = Integer.parseInt(scanner.nextLine());

        try (
            Socket socket = new Socket(ip, porta);

            BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                    socket.getInputStream(),
                    StandardCharsets.UTF_8
                )
            );

            PrintWriter writer = new PrintWriter(
                socket.getOutputStream(),
                true,
                StandardCharsets.UTF_8
            )
        ) {

            System.out.println();
            System.out.println("Conectado ao servidor.");

            String token = null;

            while (true) {

                System.out.println();
                System.out.println("================================");
                System.out.println("       MENU DE OPERACOES");
                System.out.println("================================");
                System.out.println("1 - Cadastrar usuario");
                System.out.println("2 - Fazer login");
                System.out.println("3 - Consultar meus dados");
                System.out.println("4 - Atualizar meus dados");
                System.out.println("5 - Excluir minha conta");
                System.out.println("6 - Fazer logout");
                System.out.println("0 - Sair");
                System.out.println("================================");
                System.out.print("Escolha uma opcao: ");

                String opcao = scanner.nextLine();

                if ("0".equals(opcao)) {
                    break;
                }

                String operacao = null;

                switch (opcao) {

                    case "1":
                        operacao = "register";
                        break;

                    case "2":
                        operacao = "login";
                        break;

                    case "3":
                        operacao = "read_user";
                        break;

                    case "4":
                        operacao = "update_user";
                        break;

                    case "5":
                        operacao = "delete_user";
                        break;

                    case "6":
                        operacao = "logout";
                        break;

                    default:
                        System.out.println("Opcao invalida.");
                        continue;
                }

                Message message = new Message(operacao);

                if ("register".equals(operacao)) {

                    System.out.print("Digite o usuario: ");
                    String user = scanner.nextLine();

                    System.out.print("Digite o email: ");
                    String email = scanner.nextLine();

                    System.out.print("Digite a senha: ");
                    String password = scanner.nextLine();

                    message.setUser(user);
                    message.setEmail(email);
                    message.setPassword(password);

                } else if ("login".equals(operacao)) {

                    System.out.print("Digite o email: ");
                    String email = scanner.nextLine();

                    System.out.print("Digite a senha: ");
                    String password = scanner.nextLine();

                    message.setEmail(email);
                    message.setPassword(password);

                } else if ("logout".equals(operacao)) {

                    message.setToken(token);

                } else if ("read_user".equals(operacao)) {

                    message.setToken(token);

                } else if ("update_user".equals(operacao)) {

                    message.setToken(token);

                    System.out.print(
                            "Digite o novo usuario (vazio para manter): "
                    );
                    String user = scanner.nextLine();

                    System.out.print(
                            "Digite a nova senha (vazio para manter): "
                    );
                    String password = scanner.nextLine();

                    message.setUser(user);
                    message.setPassword(password);

                } else if ("delete_user".equals(operacao)) {

                    message.setToken(token);

                    System.out.print("Digite sua senha: ");
                    String password = scanner.nextLine();

                    message.setPassword(password);
                }

                String json = JsonUtil.toJson(message);

                System.out.println();
                System.out.println("Enviando:");
                System.out.println(json);

                writer.println(json);

                String respostaJson = reader.readLine();

                System.out.println();
                System.out.println("Recebido:");
                System.out.println(respostaJson);

                Message resposta =
                        JsonUtil.fromJson(respostaJson);

                if ("login_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {

                    token = resposta.getToken();

                    System.out.println(
                            "Token: " + token
                    );

                    System.out.println(
                            "Role: " + resposta.getRole()
                    );
                }

                if ("read_user_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {

                    System.out.println(
                            "Usuario: " + resposta.getUser()
                    );

                    System.out.println(
                            "Email: " + resposta.getEmail()
                    );

                    System.out.println(
                            "Role: " + resposta.getRole()
                    );

                    System.out.println(
                            "Criado em: " + resposta.getCreatedAt()
                    );
                }

                if ("delete_user_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {

                    token = null;
                }

                if ("logout_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {

                    token = null;
                }

                System.out.println();
                System.out.println(
                        "Operacao da resposta: "
                        + resposta.getOp()
                );

                System.out.println(
                        "Status: "
                        + resposta.getStatus()
                );

                System.out.println(
                        "Mensagem: "
                        + resposta.getMessage()
                );
            }

        } catch (IOException e) {

            System.out.println(
                    "Erro na conexao com o servidor: "
                    + e.getMessage()
            );
        }
    }
}
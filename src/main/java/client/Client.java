package client;

import model.Message;
import util.JsonUtil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class Client {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        System.out.print("Digite o IP do servidor: ");
        String ip = scanner.nextLine();
        System.out.print("Digite a porta do servidor: ");
        int porta = Integer.parseInt(scanner.nextLine());

        try (Socket socket = new Socket(ip, porta);
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true,
                     StandardCharsets.UTF_8)) {

            System.out.println("\nConectado ao servidor.");
            String token = null;
            String role = null;

            while (true) {
                imprimirMenu(role);
                System.out.print("Escolha uma opcao: ");
                String opcao = scanner.nextLine();
                if ("0".equals(opcao)) break;

                String operacao = operacaoDaOpcao(opcao, role);
                if (operacao == null) {
                    System.out.println("Opcao invalida.");
                    continue;
                }

                Message requisicao = new Message(operacao);
                preencherRequisicao(requisicao, operacao, token, scanner);

                String json = JsonUtil.toJson(requisicao);
                System.out.println("\nEnviando:");
                System.out.println(json);
                writer.println(json);

                String respostaJson = reader.readLine();
                if (respostaJson == null) {
                    System.out.println("Servidor encerrou a conexao.");
                    break;
                }
                System.out.println("\nRecebido:");
                System.out.println(respostaJson);
                Message resposta = JsonUtil.fromJson(respostaJson);

                if ("login_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {
                    token = resposta.getToken();
                    role = resposta.getRole();
                    System.out.println("Role: " + role);
                }
                if (("logout_response".equals(resposta.getOp())
                        || "delete_user_response".equals(resposta.getOp()))
                        && "200".equals(resposta.getStatus())) {
                    token = null;
                    role = null;
                }
                if ("401".equals(resposta.getStatus())) {
                    token = null;
                    role = null;
                    System.out.println("Sessao encerrada. Faca login novamente.");
                }

                if ("read_user_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {
                    System.out.println("Usuario: " + resposta.getUser());
                    System.out.println("Email: " + resposta.getEmail());
                    System.out.println("Role: " + resposta.getRole());
                    System.out.println("Criado em: " + resposta.getCreatedAt());
                }
                if ("admin_list_users_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {
                    System.out.println("Total de usuarios: " + resposta.getCount());
                    if (resposta.getUsers() != null)
                        resposta.getUsers().forEach(System.out::println);
                }
                if ("list_rooms_response".equals(resposta.getOp())
                        && "200".equals(resposta.getStatus())) {
                    System.out.println("Total de salas: " + resposta.getCount());
                    if (resposta.getRooms() != null)
                        resposta.getRooms().forEach(System.out::println);
                }
                System.out.println("\nOperacao da resposta: " + resposta.getOp());
                System.out.println("Status: " + resposta.getStatus());
                System.out.println("Mensagem: " + resposta.getMessage());
            }
        } catch (IOException e) {
            System.out.println("Erro na conexao com o servidor: " + e.getMessage());
        }
    }

    private static void imprimirMenu(String role) {
        System.out.println("\n================================");
        System.out.println("       MENU DE OPERACOES");
        System.out.println("================================");
        System.out.println("1 - Cadastrar usuario");
        System.out.println("2 - Fazer login");
        System.out.println("3 - Consultar meus dados");
        System.out.println("4 - Atualizar meus dados");
        System.out.println("5 - Excluir minha conta");
        System.out.println("6 - Fazer logout");
        if ("admin".equals(role)) {
            System.out.println("--- OPERACOES ADMINISTRATIVAS ---");
            System.out.println("7  - Listar todos os usuarios");
            System.out.println("8  - Consultar usuario");
            System.out.println("9  - Atualizar usuario");
            System.out.println("10 - Excluir usuario");
            System.out.println("11 - Cadastrar sala");
            System.out.println("12 - Listar salas");
            System.out.println("13 - Consultar sala");
            System.out.println("14 - Atualizar sala");
            System.out.println("15 - Remover sala");
        }
        System.out.println("0 - Sair");
        System.out.println("================================");
    }

    private static String operacaoDaOpcao(String opcao, String role) {
        switch (opcao) {
            case "1": return "register";
            case "2": return "login";
            case "3": return "read_user";
            case "4": return "update_user";
            case "5": return "delete_user";
            case "6": return "logout";
            default:
                if (!"admin".equals(role)) return null;
                switch (opcao) {
                    case "7": return "admin_list_users";
                    case "8": return "admin_read_user";
                    case "9": return "admin_update_user";
                    case "10": return "admin_delete_user";
                    case "11": return "create_room";
                    case "12": return "list_rooms";
                    case "13": return "read_room";
                    case "14": return "update_room";
                    case "15": return "delete_room";
                    default: return null;
                }
        }
    }

    private static void preencherRequisicao(Message m, String op, String token,
            Scanner scanner) {
        switch (op) {
            case "register":
                System.out.print("Digite o usuario: "); m.setUser(scanner.nextLine());
                System.out.print("Digite o email: "); m.setEmail(scanner.nextLine());
                System.out.print("Digite a senha: "); m.setPassword(scanner.nextLine());
                break;
            case "login":
                System.out.print("Digite o email: "); m.setEmail(scanner.nextLine());
                System.out.print("Digite a senha: "); m.setPassword(scanner.nextLine());
                break;
            case "logout":
            case "read_user":
            case "admin_list_users":
            case "list_rooms":
                m.setToken(token);
                break;
            case "update_user":
                m.setToken(token);
                System.out.print("Novo usuario (vazio para manter): ");
                m.setUser(scanner.nextLine());
                System.out.print("Nova senha (vazio para manter): ");
                m.setPassword(scanner.nextLine());
                break;
            case "delete_user":
                m.setToken(token);
                System.out.print("Digite sua senha: "); m.setPassword(scanner.nextLine());
                break;
            case "admin_read_user":
            case "admin_delete_user":
                m.setToken(token);
                System.out.print("Usuario alvo: "); m.setTargetUser(scanner.nextLine());
                break;
            case "admin_update_user":
                m.setToken(token);
                System.out.print("Usuario alvo (nome atual): "); m.setTargetUser(scanner.nextLine());
                System.out.print("Novo usuario (vazio para manter): "); m.setUser(scanner.nextLine());
                System.out.print("Nova senha (vazio para manter): "); m.setPassword(scanner.nextLine());
                System.out.print("Novo perfil user/admin (vazio para manter): "); m.setRole(scanner.nextLine());
                break;
            case "create_room":
                m.setToken(token);
                System.out.print("Nome da sala: "); m.setName(scanner.nextLine());
                System.out.print("Capacidade: "); m.setCapacity(scanner.nextLine());
                System.out.print("Localizacao: "); m.setLocation(scanner.nextLine());
                System.out.print("Recursos separados por virgula (vazio = nenhum): ");
                m.setResources(separarLista(scanner.nextLine()));
                break;
            case "read_room":
            case "delete_room":
                m.setToken(token);
                System.out.print("ID da sala: "); m.setRoomId(scanner.nextLine());
                break;
            case "update_room":
                m.setToken(token);
                System.out.print("ID da sala: "); m.setRoomId(scanner.nextLine());
                System.out.print("Novo nome (vazio para manter): "); m.setName(scanner.nextLine());
                System.out.print("Nova capacidade (vazio para manter): "); m.setCapacity(scanner.nextLine());
                System.out.print("Nova localizacao (vazio para manter): "); m.setLocation(scanner.nextLine());
                System.out.print("Lista completa de recursos separados por virgula: ");
                m.setResources(separarLista(scanner.nextLine()));
                System.out.print("Novo status active/inactive (vazio para manter): ");
                m.setRoomStatus(scanner.nextLine());
                break;
        }
    }

    private static List<String> separarLista(String valor) {
        if (valor == null || valor.isBlank()) return new ArrayList<>();
        List<String> itens = new ArrayList<>();
        for (String item : valor.split(",")) itens.add(item.trim());
        return itens;
    }
}

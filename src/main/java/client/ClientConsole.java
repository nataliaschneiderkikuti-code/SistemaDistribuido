
package client;

import model.Message;
import util.JsonUtil;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ClientConsole {

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);

        System.out.print("IP do servidor: ");
        String ip = sc.nextLine();

        System.out.print("Porta do servidor: ");
        int port = Integer.parseInt(sc.nextLine());

        try (
            Socket socket = new Socket(ip, port);

            BufferedReader in = new BufferedReader(
                new InputStreamReader(
                    socket.getInputStream(),
                    StandardCharsets.UTF_8
                )
            );

            PrintWriter out = new PrintWriter(
                socket.getOutputStream(),
                true,
                StandardCharsets.UTF_8
            )
        ) {

            String token = null;
            String role = null;

            while (true) {

                menu(role, token != null);

                System.out.print("Opcao: ");
                String op = sc.nextLine();

                if (op.equals("0")) {
                    break;
                }

                String operation = operation(op, role, token != null);

                if (operation == null) {
                    System.out.println("Opcao invalida.");
                    continue;
                }

                Message req = new Message(operation);

                // Opção 22: administrador lista todas as reservas.
                if (op.equals("22")) {
                    req.setScope("all");
                }

                fill(req, operation, token, sc);

                // Converte a requisição para JSON.
                String json = JsonUtil.toJson(req);

                // Exibe o JSON enviado.
                System.out.println("\n===== JSON ENVIADO AO SERVIDOR =====");
                System.out.println(json);

                // Envia a requisição.
                out.println(json);

                // Recebe a resposta do servidor.
                String line = in.readLine();

                if (line == null) {
                    System.out.println("Servidor desconectou.");
                    break;
                }

                // Exibe o JSON recebido.
                System.out.println("\n===== JSON RECEBIDO DO SERVIDOR =====");
                System.out.println(line);

                // Converte o JSON em objeto Message.
                Message res = JsonUtil.fromJson(line);

                // Atualiza o token e o perfil após login.
                if ("login_response".equals(res.getOp())
                        && "200".equals(res.getStatus())) {

                    token = res.getToken();
                    role = res.getRole();
                }

                // Remove o token após logout, exclusão da conta
                // ou quando o servidor informa que a sessão não é válida.
                if ((
                        ("logout_response".equals(res.getOp())
                        || "delete_user_response".equals(res.getOp()))
                        && "200".equals(res.getStatus())
                    )
                    || "401".equals(res.getStatus())) {

                    token = null;
                    role = null;
                }

                // Exibe a resposta de maneira organizada.
                exibirResposta(res);
            }

        } catch (IOException e) {
            System.out.println("Falha de conexao: " + e.getMessage());
        }
    }

    // =========================================================
    // MENU
    // =========================================================

    private static void menu(String role, boolean logged) {

        System.out.println("\n===== SISTEMA DE RESERVA DE SALAS =====");

        System.out.println("1 Cadastrar | 2 Login");

        if (logged) {

            System.out.println(
                "3 Meus dados | 4 Atualizar cadastro | 5 Excluir conta | 6 Logout"
            );

            System.out.println(
                "7 Listar salas | 8 Consultar sala/agenda | 9 Verificar disponibilidade"
            );

            System.out.println(
                "10 Criar reserva | 11 Minhas reservas | 12 Consultar reserva | 13 Atualizar reserva | 14 Cancelar reserva"
            );

            if ("admin".equals(role)) {

                System.out.println(
                    "15 Listar usuarios | 16 Consultar usuario | 17 Atualizar usuario | 18 Excluir usuario | 19 Cadastrar sala | 20 Atualizar sala | 21 Remover sala | 22 Listar todas as reservas"
                );
            }
        }

        System.out.println("0 Sair");
    }

    // =========================================================
    // IDENTIFICAÇÃO DA OPERAÇÃO
    // =========================================================

    private static String operation(
            String n,
            String role,
            boolean logged) {

        return switch (n) {

            case "1" -> "register";
            case "2" -> "login";

            case "3" -> logged ? "read_user" : null;
            case "4" -> logged ? "update_user" : null;
            case "5" -> logged ? "delete_user" : null;
            case "6" -> logged ? "logout" : null;

            case "7" -> logged ? "list_rooms" : null;
            case "8" -> logged ? "read_room" : null;
            case "9" -> logged ? "check_availability" : null;

            case "10" -> logged ? "create_reservation" : null;
            case "11" -> logged ? "list_reservations" : null;
            case "12" -> logged ? "read_reservation" : null;
            case "13" -> logged ? "update_reservation" : null;
            case "14" -> logged ? "delete_reservation" : null;

            case "15" -> "admin".equals(role) ? "admin_list_users" : null;
            case "16" -> "admin".equals(role) ? "admin_read_user" : null;
            case "17" -> "admin".equals(role) ? "admin_update_user" : null;
            case "18" -> "admin".equals(role) ? "admin_delete_user" : null;

            case "19" -> "admin".equals(role) ? "create_room" : null;
            case "20" -> "admin".equals(role) ? "update_room" : null;
            case "21" -> "admin".equals(role) ? "delete_room" : null;
            case "22" -> "admin".equals(role) ? "list_reservations" : null;

            default -> null;
        };
    }

    // =========================================================
    // PREENCHIMENTO DAS REQUISIÇÕES
    // =========================================================

    private static void fill(
            Message m,
            String op,
            String token,
            Scanner s) {

        if (!op.equals("register") && !op.equals("login")) {
            m.setToken(token);
        }

        switch (op) {

            case "register" -> {
                m.setUser(ask(s, "Usuario (minusculas): "));
                m.setEmail(ask(s, "Email: "));
                m.setPassword(ask(s, "Senha: "));
            }

            case "login" -> {
                m.setEmail(ask(s, "Email: "));
                m.setPassword(ask(s, "Senha: "));
            }

            case "update_user" -> {
                m.setUser(ask(s, "Novo usuario (vazio mantem): "));
                m.setPassword(ask(s, "Nova senha (vazio mantem): "));
            }

            case "delete_user" ->
                m.setPassword(ask(s, "Senha: "));

            case "admin_read_user", "admin_delete_user" ->
                m.setTargetUser(ask(s, "Usuario alvo: "));

            case "admin_update_user" -> {
                m.setTargetUser(ask(s, "Usuario alvo: "));
                m.setUser(ask(s, "Novo usuario: "));
                m.setPassword(ask(s, "Nova senha: "));
                m.setRole(ask(s, "Role user/admin: "));
            }

            case "create_room" -> {
                m.setName(ask(s, "Nome: "));
                m.setCapacity(ask(s, "Capacidade: "));
                m.setLocation(ask(s, "Localizacao: "));

                m.setResources(list(
                    ask(s, "Recursos separados por virgula: ")
                ));

                m.setSlots(list(
                    ask(s, "Slots UTFPR (ex. 2M1,2M2,4T3): ")
                ));
            }

            case "read_room" -> {
                String id = ask(s, "ID da sala (vazio consulta todas): ");
                if (!id.isBlank()) m.setRoomId(id);
            }

            case "delete_room" ->
                m.setRoomId(ask(s, "ID da sala: "));

            case "update_room" -> {
                m.setRoomId(ask(s, "ID: "));
                m.setName(ask(s, "Nome (vazio mantem): "));
                m.setCapacity(ask(s, "Capacidade (vazio mantem): "));
                m.setLocation(ask(s, "Localizacao (vazio mantem): "));

                m.setResources(list(
                    ask(s, "Recursos (lista completa, separados por virgula): ")
                ));

                m.setRoomStatus(
                    ask(s, "Status active/inactive (vazio mantem): ")
                );

                String slots = ask(s, "Novos slots (vazio mantem): ");

                if (!slots.isBlank()) {
                    m.setSlots(list(slots));
                }
            }

            case "list_rooms" -> {

                String d = ask(
                    s,
                    "Data YYYY-MM-DD (vazio sem filtro): "
                );

                if (!d.isBlank()) {
                    m.setDate(d);
                    m.setStartTime(ask(s, "Inicio HH:mm: "));
                    m.setEndTime(ask(s, "Fim HH:mm: "));
                }

                String cap = ask(
                    s,
                    "Capacidade minima (vazio ignora): "
                );

                if (!cap.isBlank()) {
                    m.setMinCapacity(cap);
                }
            }

            case "check_availability", "create_reservation" -> {

                m.setRoomId(ask(s, "ID da sala: "));
                m.setDate(ask(s, "Data YYYY-MM-DD: "));
                m.setStartTime(ask(s, "Inicio HH:mm: "));
                m.setEndTime(ask(s, "Fim HH:mm: "));

                if (op.equals("create_reservation")) {
                    m.setTopic(ask(s, "Assunto: "));
                    m.setParticipants(ask(s, "Participantes: "));
                }
            }

            case "read_reservation", "delete_reservation" ->
                m.setReservationId(ask(s, "ID da reserva: "));

            case "update_reservation" -> {

                m.setReservationId(ask(s, "ID da reserva: "));
                String roomId = ask(s, "Novo ID da sala (vazio mantem): ");
                if (!roomId.isBlank()) m.setRoomId(roomId);
                String date = ask(s, "Nova data YYYY-MM-DD (vazio mantem): ");
                if (!date.isBlank()) m.setDate(date);
                m.setStartTime(ask(s, "Novo inicio (vazio mantem): "));
                m.setEndTime(ask(s, "Novo fim (vazio mantem): "));
                m.setTopic(ask(s, "Novo assunto (vazio mantem): "));
                m.setParticipants(ask(s, "Participantes (vazio mantem): "));
            }

            // Opção 11: Minhas reservas.
            // Não envia scope: o protocolo define "mine" como padrão.
            // Opção 22: envia scope = "all", definido no main.
            case "list_reservations" -> {

                String d = ask(
                    s,
                    "Data (vazio ignora): "
                );

                if (!d.isBlank()) {
                    m.setDate(d);
                }

                String id = ask(
                    s,
                    "ID sala (vazio ignora): "
                );

                if (!id.isBlank()) {
                    m.setRoomId(id);
                }
            }
        }

        if (op.equals("read_room")) {

            String d = ask(
                s,
                "Data para agenda (vazio sem agenda): "
            );

            if (!d.isBlank()) {
                m.setDate(d);
            }
        }
    }

    // =========================================================
    // EXIBIÇÃO DAS RESPOSTAS
    // =========================================================

    private static void exibirResposta(Message res) {

        System.out.println("\n========================================");

        if (res.getStatus() != null
                && (res.getStatus().equals("200")
                || res.getStatus().equals("201"))) {

            System.out.println("OPERACAO REALIZADA COM SUCESSO");

        } else {
            System.out.println("ERRO NA OPERACAO");
        }

        System.out.println("Status: " + res.getStatus());

        if (res.getMessage() != null) {
            System.out.println("Mensagem: " + res.getMessage());
        }

        // Dados de usuário
        imprimirCampo("Usuario", res.getUser());
        imprimirCampo("Email", res.getEmail());
        imprimirCampo("Perfil", res.getRole());
        imprimirCampo("Criado em", res.getCreatedAt());

        // Dados de sala
        imprimirCampo("ID da sala", res.getRoomId());
        imprimirCampo("Nome", res.getName());
        imprimirCampo("Capacidade", res.getCapacity());
        imprimirCampo("Localizacao", res.getLocation());
        imprimirCampo("Status da sala", res.getRoomStatus());

        // Dados de reserva
        imprimirCampo("ID da reserva", res.getReservationId());
        imprimirCampo("Data", res.getDate());
        imprimirCampo("Inicio", res.getStartTime());
        imprimirCampo("Fim", res.getEndTime());
        imprimirCampo("Assunto", res.getTopic());
        imprimirCampo("Participantes", res.getParticipants());
        imprimirCampo("Disponibilidade", res.getAvailable());

        // Informações gerais
        imprimirCampo("Quantidade", res.getCount());

        // Listas simples
        if (res.getResources() != null) {
            System.out.println(
                "Recursos: " + String.join(", ", res.getResources())
            );
        }

        if (res.getSlots() != null) {
            System.out.println(
                "Horarios: " + String.join(", ", res.getSlots())
            );
        }

        // Listas de registros
        exibirLista("USUARIOS", res.getUsers());
        exibirLista("SALAS", res.getRooms());
        exibirLista("RESERVAS", res.getReservations());
        exibirLista("AGENDA", res.getAgenda());

        System.out.println("========================================\n");
    }

    // =========================================================
    // EXIBIÇÃO DE CAMPOS INDIVIDUAIS
    // =========================================================

    private static void imprimirCampo(String nome, Object valor) {

        if (valor != null) {
            System.out.println(nome + ": " + valor);
        }
    }

    // =========================================================
    // EXIBIÇÃO DE LISTAS
    // =========================================================

    private static void exibirLista(
            String titulo,
            List<Map<String, Object>> itens) {

        if (itens == null) {
            return;
        }

        System.out.println("\n===== " + titulo + " =====");

        if (itens.isEmpty()) {
            System.out.println("Nenhum registro encontrado.");
            return;
        }

        int numero = 1;

        for (Map<String, Object> item : itens) {

            System.out.println("\nRegistro " + numero++ + ":");

            for (Map.Entry<String, Object> campo : item.entrySet()) {

                if (campo.getValue() != null) {

                    String nome = campo.getKey()
                            .replace("_", " ");

                    if (!nome.isEmpty()) {
                        nome = nome.substring(0, 1).toUpperCase()
                                + nome.substring(1);
                    }

                    System.out.println(
                        nome + ": " + campo.getValue()
                    );
                }
            }
        }
    }

    // =========================================================
    // MÉTODOS AUXILIARES
    // =========================================================

    private static String ask(Scanner s, String label) {

        System.out.print(label);
        return s.nextLine();
    }

    private static List<String> list(String s) {

        if (s == null || s.isBlank()) {
            return new ArrayList<>();
        }

        return Arrays.stream(s.split(","))
                .map(String::trim)
                .filter(x -> !x.isEmpty())
                .toList();
    }
}

package client;

import com.google.gson.*;
import model.Message;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Interface grafica do cliente. O JSON permanece apenas na comunicacao TCP. */
public class ClientFrame extends JFrame {
    private final JTextField ip = new JTextField("127.0.0.1", 12);
    private final JTextField port = new JTextField("20000", 6);
    private final JTextArea messageLog = new JTextArea();
    private final JPanel resultPanel = new JPanel(new BorderLayout());
    private final JLabel connectionStatus = new JLabel("Desconectado");
    private final JLabel sessionStatus = new JLabel("Nao autenticado");
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private String token;
    private String role;
    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();

    private static final Color BACKGROUND = new Color(245, 247, 250);
    private static final Color PRIMARY = new Color(37, 99, 160);
    private static final Color TEXT = new Color(40, 50, 60);

    public ClientFrame() {
        super("Sistema de Reserva de Salas");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));
        getContentPane().setBackground(BACKGROUND);

        JPanel top = new JPanel(new BorderLayout(8, 6));
        top.setBorder(new EmptyBorder(10, 12, 4, 12));
        JPanel connection = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        connection.setOpaque(false);
        connection.add(new JLabel("Servidor (IP):")); connection.add(ip);
        connection.add(new JLabel("Porta:")); connection.add(port);
        JButton connect = new JButton("Conectar"); connect.addActionListener(e -> conectar());
        JButton disconnect = new JButton("Desconectar"); disconnect.addActionListener(e -> desconectar());
        connection.add(connect); connection.add(disconnect);
        top.add(connection, BorderLayout.NORTH);
        JPanel status = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 2));
        status.setOpaque(false);
        status.add(connectionStatus); status.add(new JLabel("|") ); status.add(sessionStatus);
        top.add(status, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        resultPanel.setBackground(BACKGROUND);
        mostrarBoasVindas();
        tabs.addTab("Sistema", new JScrollPane(resultPanel));
        messageLog.setEditable(false);
        messageLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        tabs.addTab("Mensagens TCP/JSON", new JScrollPane(messageLog));
        add(tabs, BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(0, 4, 7, 7));
        actions.setBorder(new EmptyBorder(8, 12, 12, 12));
        actions.setBackground(BACKGROUND);
        addButton(actions,"Cadastrar usuario","register");
        addButton(actions,"Login","login");
        addButton(actions,"Meus dados","read_user");
        addButton(actions,"Atualizar cadastro","update_user");
        addButton(actions,"Excluir conta","delete_user");
        addButton(actions,"Logout","logout");
        addButton(actions,"Listar salas","list_rooms");
        addButton(actions,"Consultar sala/agenda","read_room");
        addButton(actions,"Verificar disponibilidade","check_availability");
        addButton(actions,"Criar reserva","create_reservation");
        addButton(actions,"Minhas reservas","list_reservations");
        addButton(actions,"Consultar reserva por ID","read_reservation");
        addButton(actions,"Atualizar reserva","update_reservation");
        addButton(actions,"Cancelar reserva","delete_reservation");
        addButton(actions,"Listar usuarios (admin)","admin_list_users");
        addButton(actions,"Consultar usuario (admin)","admin_read_user");
        addButton(actions,"Atualizar usuario (admin)","admin_update_user");
        addButton(actions,"Excluir usuario (admin)","admin_delete_user");
        addButton(actions,"Cadastrar sala (admin)","create_room");
        addButton(actions,"Atualizar sala (admin)","update_room");
        addButton(actions,"Remover sala (admin)","delete_room");
        addButton(actions,"Todas as reservas (admin)","admin_all_reservations");
        add(actions, BorderLayout.SOUTH);

        setMinimumSize(new Dimension(1050, 720));
        pack(); setLocationRelativeTo(null);
        registrarMensagem("Informe o IP e a porta do servidor e clique em Conectar.");
    }

    private void mostrarBoasVindas() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBackground(BACKGROUND); p.setBorder(new EmptyBorder(28, 30, 28, 30));
        JLabel title = new JLabel("Bem-vindo ao Sistema de Reserva de Salas");
        title.setFont(new Font("SansSerif", Font.BOLD, 23)); title.setForeground(PRIMARY);
        JLabel subtitle = new JLabel("Conecte-se ao servidor e escolha uma operacao abaixo.");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 15)); subtitle.setForeground(TEXT);
        p.add(title, BorderLayout.NORTH); p.add(subtitle, BorderLayout.CENTER);
        resultPanel.removeAll(); resultPanel.add(p, BorderLayout.NORTH); resultPanel.revalidate(); resultPanel.repaint();
    }

    private void addButton(JPanel panel, String label, String op) {
        JButton b = new JButton(label);
        b.setFocusPainted(false); b.addActionListener(e -> executar(op)); panel.add(b);
    }

    private void conectar() {
        try {
            if (socket != null && socket.isConnected() && !socket.isClosed()) {
                registrarMensagem("Ja existe uma conexao ativa."); return;
            }
            socket = new Socket(ip.getText().trim(), Integer.parseInt(port.getText().trim()));
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            connectionStatus.setText("Conectado a " + ip.getText().trim() + ":" + port.getText().trim());
            registrarMensagem("Conectado a " + ip.getText().trim() + ":" + port.getText().trim());
        } catch (Exception ex) { mostrarErro("Falha de conexao: " + ex.getMessage()); }
    }

    private void desconectar() {
        fecharSocketSilencioso(); connectionStatus.setText("Desconectado");
        registrarMensagem("Conexao encerrada. O token permanece valido conforme o protocolo.");
    }

    private String trocarMensagem(String request) throws IOException {
        for (int tentativa = 0; tentativa < 2; tentativa++) {
            try {
                if (socket == null || socket.isClosed() || !socket.isConnected()) conectarOuFalhar();
                registrarMensagem("\n>>> CLIENTE -> SERVIDOR\n" + pretty(request));
                out.print(request); out.print('\n'); out.flush();
                String response = in.readLine();
                if (response != null) return response;
                registrarMensagem("Conexao encerrada sem resposta. Reconectando e reenviando a requisicao...");
            } catch (IOException ex) { registrarMensagem("Falha na conexao: " + ex.getMessage() + ". Tentando reconectar..."); }
            fecharSocketSilencioso();
        }
        return null;
    }

    private void conectarOuFalhar() throws IOException {
        socket = new Socket(ip.getText().trim(), Integer.parseInt(port.getText().trim()));
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        connectionStatus.setText("Conectado a " + ip.getText().trim() + ":" + port.getText().trim());
    }

    private void fecharSocketSilencioso() {
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        socket = null; in = null; out = null;
    }

    private void executar(String op) {
        if (socket == null || socket.isClosed() || out == null) { mostrarErro("Conecte-se ao servidor primeiro."); return; }
        if (!op.equals("register") && !op.equals("login") && token == null) { mostrarErro("Faca login primeiro."); return; }
        if ((op.startsWith("admin_")
                || op.equals("create_room")
                || op.equals("update_room")
                || op.equals("delete_room"))
                && !"admin".equals(role)) {
            mostrarErro("Operacao exclusiva de administrador.");
            return;
        }
        try {
            Message m = new Message(op.equals("admin_all_reservations") ? "list_reservations" : op);
            if (!op.equals("register") && !op.equals("login")) m.setToken(token);
            if (op.equals("admin_all_reservations")) m.setScope("all");
            if (!preencher(m, op)) return;
            String request = gson.toJson(m);
            String response = trocarMensagem(request);
            if (response == null) { mostrarErro("Nao foi possivel obter resposta do servidor."); return; }
            registrarMensagem("\n<<< SERVIDOR -> CLIENTE\n" + pretty(response));
            JsonObject r = JsonParser.parseString(response).getAsJsonObject();
            String status = str(r,"status");
            if ("login_response".equals(str(r,"op")) && "200".equals(status)) {
                token = str(r,"token"); role = str(r,"role");
                sessionStatus.setText("Sessao: " + role);
            }
            if (("logout_response".equals(str(r,"op")) && ("200".equals(status)||"401".equals(status)))
                    || ("delete_user_response".equals(str(r,"op")) && "200".equals(status)) || "401".equals(status)) {
                token = null; role = null; sessionStatus.setText("Nao autenticado");
            }
            renderizarResposta(r);
        } catch (Exception ex) { mostrarErro("Erro na comunicacao: " + ex.getMessage()); desconectar(); }
    }

    private void renderizarResposta(JsonObject response) {
        resultPanel.removeAll(); resultPanel.setLayout(new BorderLayout(8, 8)); resultPanel.setBackground(BACKGROUND);
        JPanel content = new JPanel(); content.setBackground(BACKGROUND);
        content.setBorder(new EmptyBorder(16, 18, 18, 18)); content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        String op = str(response, "op");
        String status = str(response, "status");
        String message = str(response, "message");
        JLabel heading = new JLabel(tituloOperacao(op));
        heading.setFont(new Font("SansSerif", Font.BOLD, 21)); heading.setForeground(PRIMARY);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT); content.add(heading); content.add(Box.createVerticalStrut(10));

        JPanel feedback = new JPanel(new BorderLayout(8, 4));
        feedback.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder("200".equals(status) || "201".equals(status) ? new Color(110,180,130) : new Color(220,150,100)), new EmptyBorder(10, 12, 10, 12)));
        feedback.setBackground(Color.WHITE);
        JLabel statusLabel = new JLabel(("200".equals(status) || "201".equals(status) ? "SUCESSO" : "RESPOSTA DO SERVIDOR") + "  |  " + (status == null ? "" : status));
        statusLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        JLabel messageLabel = new JLabel(message == null ? "" : message);
        messageLabel.setFont(new Font("SansSerif", Font.PLAIN, 14));
        feedback.add(statusLabel, BorderLayout.NORTH); feedback.add(messageLabel, BorderLayout.CENTER);
        feedback.setAlignmentX(Component.LEFT_ALIGNMENT); content.add(feedback); content.add(Box.createVerticalStrut(14));

        for (Map.Entry<String, JsonElement> entry : response.entrySet()) {
            String key = entry.getKey();

            if (List.of("op", "status", "message", "token").contains(key)) {
                continue;
            }

            adicionarCampoVisual(content, key, entry.getValue());
        }
        if (response.size() <= 3) {
            JLabel hint = new JLabel("Operacao concluida."); hint.setForeground(TEXT); content.add(hint);
        }
        resultPanel.add(content, BorderLayout.NORTH);
        resultPanel.revalidate(); resultPanel.repaint();
    }

    private void adicionarCampoVisual(JPanel parent, String key, JsonElement value) {
        if (value == null || value.isJsonNull()) return;
        // Exibe as salas individualmente, incluindo suas agendas.
        if ("rooms".equals(key) && value.isJsonArray()) {
            adicionarSalas(parent, value.getAsJsonArray());
            return;
        }
        if (value.isJsonArray()) {
            JsonArray array = value.getAsJsonArray();
            // Renderização especial para a agenda da sala
            if ("agenda".equals(key)) {
                adicionarAgenda(parent, array);
                return;
            }
            JLabel title = new JLabel(rotulo(key)); title.setFont(new Font("SansSerif", Font.BOLD, 16));
            title.setAlignmentX(Component.LEFT_ALIGNMENT); parent.add(title); parent.add(Box.createVerticalStrut(5));
            if (array.isEmpty()) {
                JLabel empty = new JLabel("Nenhum registro encontrado."); empty.setBorder(new EmptyBorder(6, 8, 12, 8));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT); parent.add(empty); return;
            }
            if (array.get(0).isJsonObject()) {
                JsonObject first = array.get(0).getAsJsonObject();
                String[] columns = first.keySet().stream().map(this::rotulo).toArray(String[]::new);
                DefaultTableModel model = new DefaultTableModel(columns, 0) { @Override public boolean isCellEditable(int r, int c) { return false; } };
                for (JsonElement item : array) {
                    if (!item.isJsonObject()) continue;
                    JsonObject obj = item.getAsJsonObject(); Object[] row = new Object[columns.length];
                    int i = 0; for (String field : first.keySet()) row[i++] = valorTexto(obj.get(field));
                    model.addRow(row);
                }
                JTable table = new JTable(model); table.setRowHeight(26); table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
                JScrollPane scroll = new JScrollPane(table); scroll.setPreferredSize(new Dimension(850, Math.min(260, 42 + array.size() * 27)));
                scroll.setAlignmentX(Component.LEFT_ALIGNMENT); parent.add(scroll);
            } else {
                for (JsonElement item : array) adicionarCartao(parent, valorTexto(item));
            }
            parent.add(Box.createVerticalStrut(14)); return;
        }
        if (value.isJsonObject()) {
            JsonObject obj = value.getAsJsonObject();
            JLabel title = new JLabel(rotulo(key)); title.setFont(new Font("SansSerif", Font.BOLD, 16));
            title.setAlignmentX(Component.LEFT_ALIGNMENT); parent.add(title);
            for (Map.Entry<String, JsonElement> child : obj.entrySet()) adicionarCampoVisual(parent, child.getKey(), child.getValue());
            return;
        }
        adicionarCartao(parent, rotulo(key) + ":  " + valorTexto(value));
    }
    
    
    
    private void adicionarAgenda(JPanel parent, JsonArray agenda) {
        JLabel titulo = new JLabel("Agenda de horários");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 14));
        titulo.setForeground(TEXT);

        parent.add(titulo);
        parent.add(Box.createVerticalStrut(8));

        if (agenda.isEmpty()) {
            adicionarCartao(
                parent,
                "Nenhum horário disponível cadastrado para esta data."
            );
            return;
        }

        JPanel grade = new JPanel(new GridLayout(0, 2, 8, 8));
        grade.setOpaque(false);
        grade.setAlignmentX(Component.LEFT_ALIGNMENT);

        for (JsonElement elemento : agenda) {
            if (!elemento.isJsonObject()) continue;

            JsonObject horario = elemento.getAsJsonObject();

            String codigo = valorTexto(horario.get("slot"));
            String inicio = valorTexto(horario.get("start_time"));
            String fim = valorTexto(horario.get("end_time"));
            String situacao = valorTexto(horario.get("slot_status"));

            boolean livre = "livre".equalsIgnoreCase(situacao);

            Color cor = livre
                ? new Color(30, 130, 75)
                : new Color(190, 55, 55);

            Color fundo = livre
                ? new Color(232, 247, 237)
                : new Color(253, 235, 235);

            JPanel item = new JPanel();
            item.setLayout(
                new BoxLayout(item, BoxLayout.Y_AXIS)
            );
            item.setBackground(fundo);
            item.setBorder(
                BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(cor),
                    new EmptyBorder(9, 10, 9, 10)
                )
            );

            JLabel horarioLabel = new JLabel(
                codigo + " | " + inicio + " - " + fim
            );
            horarioLabel.setFont(
                new Font("SansSerif", Font.BOLD, 13)
            );
            horarioLabel.setForeground(TEXT);

            JLabel statusLabel = new JLabel(
                livre ? "● LIVRE" : "● INDISPONÍVEL"
            );
            statusLabel.setFont(
                new Font("SansSerif", Font.BOLD, 12)
            );
            statusLabel.setForeground(cor);

            item.add(horarioLabel);
            item.add(Box.createVerticalStrut(5));
            item.add(statusLabel);

            if (!livre) {
                if (horario.has("user")) {
                    item.add(new JLabel(
                        "Usuário: " + valorTexto(horario.get("user"))
                    ));
                }

                if (horario.has("reservation_id")) {
                    item.add(new JLabel(
                        "Reserva: #" +
                        valorTexto(horario.get("reservation_id"))
                    ));
                }
            }

            grade.add(item);
        }

        parent.add(grade);
        parent.add(Box.createVerticalStrut(10));
    }


    
    private void adicionarSalas(JPanel parent, JsonArray salas) {
        JLabel titulo = new JLabel("Salas e respectivas agendas");
        titulo.setFont(new Font("SansSerif", Font.BOLD, 17));
        titulo.setForeground(PRIMARY);
        titulo.setAlignmentX(Component.LEFT_ALIGNMENT);

        parent.add(titulo);
        parent.add(Box.createVerticalStrut(12));

        if (salas.isEmpty()) {
            adicionarCartao(parent, "Nenhuma sala cadastrada.");
            return;
        }

        for (JsonElement elemento : salas) {
            if (!elemento.isJsonObject()) continue;

            JsonObject sala = elemento.getAsJsonObject();

            JPanel cartaoSala = new JPanel();
            cartaoSala.setLayout(
                new BoxLayout(cartaoSala, BoxLayout.Y_AXIS)
            );
            cartaoSala.setBackground(Color.WHITE);
            cartaoSala.setBorder(
                BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(
                        new Color(210, 220, 230)
                    ),
                    new EmptyBorder(12, 14, 12, 14)
                )
            );

            JLabel nome = new JLabel(
                "Sala: " + valorTexto(sala.get("name"))
                + "  (ID: " + valorTexto(sala.get("room_id")) + ")"
            );
            nome.setFont(new Font("SansSerif", Font.BOLD, 16));
            nome.setForeground(PRIMARY);

            cartaoSala.add(nome);
            cartaoSala.add(Box.createVerticalStrut(8));

            String[] campos = {
                "capacity", "location", "room_status"
            };

            for (String campo : campos) {
                if (sala.has(campo)) {
                    JLabel info = new JLabel(
                        rotulo(campo) + ": "
                        + valorTexto(sala.get(campo))
                    );
                    info.setFont(new Font("SansSerif", Font.PLAIN, 13));
                    cartaoSala.add(info);
                }
            }
            
            
            // Exibir os recursos cadastrados na sala
            cartaoSala.add(Box.createVerticalStrut(5));

            JLabel tituloResources = new JLabel("Resources:");
            tituloResources.setFont(
                new Font("SansSerif", Font.BOLD, 13)
            );
            cartaoSala.add(tituloResources);

            JsonElement resources = sala.get("resources");

            if (resources != null && resources.isJsonArray()
                    && !resources.getAsJsonArray().isEmpty()) {

                for (JsonElement recurso : resources.getAsJsonArray()) {
                    JLabel item = new JLabel("• " + valorTexto(recurso));
                    item.setFont(new Font("SansSerif", Font.PLAIN, 13));
                    cartaoSala.add(item);
                }

            } else {
                cartaoSala.add(new JLabel("Nenhum recurso cadastrado."));
            }

            // Exibir os horários configurados para a sala
            cartaoSala.add(Box.createVerticalStrut(5));

            JLabel tituloSlots = new JLabel("Horários configurados:");
            tituloSlots.setFont(
                new Font("SansSerif", Font.BOLD, 13)
            );
            cartaoSala.add(tituloSlots);

            JsonElement slots = sala.get("slots");

            if (slots != null && slots.isJsonArray()
                    && !slots.getAsJsonArray().isEmpty()) {

                StringBuilder horarios = new StringBuilder();

                for (JsonElement slot : slots.getAsJsonArray()) {
                    if (horarios.length() > 0) {
                        horarios.append(", ");
                    }
                    horarios.append(valorTexto(slot));
                }

                cartaoSala.add(new JLabel(horarios.toString()));

            } else {
                cartaoSala.add(new JLabel("Nenhum horário configurado."));
            }


            cartaoSala.add(Box.createVerticalStrut(10));

            if (sala.has("agenda") &&
                sala.get("agenda").isJsonArray()) {

                adicionarAgenda(
                    cartaoSala,
                    sala.getAsJsonArray("agenda")
                );

            } else {
                adicionarCartao(
                    cartaoSala,
                    "Agenda não informada para esta sala."
                );
            }

            cartaoSala.setAlignmentX(Component.LEFT_ALIGNMENT);
            cartaoSala.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 1000)
            );

            parent.add(cartaoSala);
            parent.add(Box.createVerticalStrut(14));
        }
    }


    private void adicionarCartao(JPanel parent, String texto) {
        JLabel label = new JLabel(texto); label.setFont(new Font("SansSerif", Font.PLAIN, 14));
        label.setForeground(TEXT); label.setOpaque(true); label.setBackground(Color.WHITE);
        label.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(225,230,235)), new EmptyBorder(8, 10, 8, 10)));
        label.setAlignmentX(Component.LEFT_ALIGNMENT); label.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        parent.add(label); parent.add(Box.createVerticalStrut(4));
    }

    private String valorTexto(JsonElement e) {
        if (e == null || e.isJsonNull()) return "-";
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean() ? "Sim" : "Nao";
            return p.getAsString();
        }
        return e.toString();
    }

    private String tituloOperacao(String op) {
        if (op == null) return "Resultado da operacao";
        return switch (op.replace("_response", "")) {
            case "list_rooms" -> "Salas cadastradas";
            case "read_room" -> "Detalhes da sala e agenda";
            case "check_availability" -> "Disponibilidade da sala";
            case "create_reservation" -> "Criacao de reserva";
            case "list_reservations" -> "Reservas";
            case "read_reservation" -> "Detalhes da reserva";
            case "update_reservation" -> "Atualizacao de reserva";
            case "delete_reservation" -> "Cancelamento de reserva";
            case "login" -> "Autenticacao";
            case "register" -> "Cadastro de usuario";
            default -> rotulo(op.replace("_response", ""));
        };
    }

    private String rotulo(String key) {
        String s = key.replace('_', ' ');
        StringBuilder b = new StringBuilder();
        for (String part : s.split(" ")) if (!part.isEmpty()) b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
        return b.toString().trim();
    }

    private boolean preencher(Message m, String op) {
        switch (op) {
            case "register" -> { m.setUser(ask("Usuario (minusculas):")); m.setEmail(ask("Email:")); m.setPassword(ask("Senha:")); }
            case "login" -> { m.setEmail(ask("Email:")); m.setPassword(ask("Senha:")); }
            case "update_user" -> { m.setUser(ask("Novo usuario (vazio mantem):")); m.setPassword(ask("Nova senha (vazio mantem):")); }
            case "delete_user" -> m.setPassword(ask("Senha para confirmar:"));
            case "admin_read_user", "admin_delete_user" -> m.setTargetUser(ask("Usuario alvo:"));
            case "admin_update_user" -> { m.setTargetUser(ask("Usuario alvo:")); m.setUser(ask("Novo usuario (vazio mantem):")); m.setPassword(ask("Nova senha (vazio mantem):")); m.setRole(ask("Novo perfil user/admin (vazio mantem):")); }
            case "create_room" -> { m.setName(ask("Nome da sala:")); m.setCapacity(ask("Capacidade:")); m.setLocation(ask("Localizacao:")); m.setResources(lista(ask("Recursos separados por virgula:"))); m.setSlots(lista(ask("Horarios UTFPR (ex. 2M1,2M2,4T3):"))); }
            case "update_room" -> { m.setRoomId(ask("ID da sala:")); m.setName(ask("Novo nome (vazio mantem):")); m.setCapacity(ask("Nova capacidade (vazio mantem):")); m.setLocation(ask("Nova localizacao (vazio mantem):")); m.setResources(lista(ask("Recursos (vazio mantem; 0 apaga todos):"))); m.setRoomStatus(ask("Status active/inactive (vazio mantem):")); String slots=ask("Novos horarios UTFPR (vazio mantem):"); if(!slots.isEmpty())m.setSlots(lista(slots)); }
            case "delete_room" -> m.setRoomId(ask("ID da sala:"));
            case "list_rooms" -> { String date=ask("Data YYYY-MM-DD (vazio sem filtro):"); if (!date.isEmpty()) {m.setDate(date);m.setStartTime(ask("Inicio HH:mm:"));m.setEndTime(ask("Fim HH:mm:"));} String cap=ask("Capacidade minima (vazio ignora):"); if(!cap.isEmpty())m.setMinCapacity(cap); }
            case "read_room" -> {
                String id = ask("ID da sala (vazio consulta todas):");
                if (!id.isEmpty()) m.setRoomId(id);
                String d = ask("Data para agenda YYYY-MM-DD (vazio ignora):");
                if (!d.isEmpty()) m.setDate(d);
            }
            case "check_availability", "create_reservation" -> { m.setRoomId(ask("ID da sala:"));m.setDate(ask("Data YYYY-MM-DD:"));m.setStartTime(ask("Inicio HH:mm:"));m.setEndTime(ask("Fim HH:mm:"));if(op.equals("create_reservation")){m.setTopic(ask("Topico:"));m.setParticipants(ask("Numero de participantes:"));} }
            case "list_reservations" -> { String d=ask("Data (vazio ignora):");if(!d.isEmpty())m.setDate(d);String id=ask("ID da sala (vazio ignora):");if(!id.isEmpty())m.setRoomId(id); }
            case "read_reservation", "delete_reservation" -> m.setReservationId(ask("ID da reserva:"));
            case "update_reservation" -> {
                m.setReservationId(ask("ID da reserva:"));
                String roomId = ask("Novo ID da sala (vazio mantem):");
                if (!roomId.isEmpty()) m.setRoomId(roomId);
                String date = ask("Nova data YYYY-MM-DD (vazio mantem):");
                if (!date.isEmpty()) m.setDate(date);
                m.setStartTime(ask("Novo inicio (vazio mantem):"));
                m.setEndTime(ask("Novo fim (vazio mantem):"));
                m.setTopic(ask("Novo topico (vazio mantem):"));
                m.setParticipants(ask("Participantes (vazio mantem):"));
            }
            default -> { }
        }
        return true;
    }

    private List<String> lista(String texto) {
        if (texto == null || texto.isBlank()) return List.of();
        return Arrays.stream(texto.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }
    private String ask(String label) { String s = JOptionPane.showInputDialog(this, label); return s == null ? "" : s.trim(); }
    private String str(JsonObject o, String key) { return o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsString():null; }
    private String pretty(String json) { try { return new GsonBuilder().setPrettyPrinting().create().toJson(JsonParser.parseString(json)); } catch(Exception e) { return json; } }
    private void registrarMensagem(String s) { messageLog.append(s + "\n"); messageLog.setCaretPosition(messageLog.getDocument().getLength()); }
    private void mostrarErro(String texto) { JOptionPane.showMessageDialog(this, texto, "Aviso", JOptionPane.WARNING_MESSAGE); registrarMensagem(texto); }
}

package server;

import database.Database;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.sql.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Painel Swing do servidor: porta, sessoes e monitoramento das mensagens TCP/JSON. */
public class ServerFrame extends JFrame {
    private final JTextField port = new JTextField("20000", 7);
    private final JLabel status = new JLabel("Servidor parado");
    private final JTextArea receivedLog = criarAreaLog();
    private final JTextArea sentLog = criarAreaLog();
    private final JTextArea eventLog = criarAreaLog();
    private static volatile ServerFrame instance;
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"Usuario", "Perfil", "Ultima atividade"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private ServerSocket serverSocket;
    private ExecutorService pool;
    private final javax.swing.Timer refresh;

    public ServerFrame() {
        super("Sistema de Reserva de Salas - Servidor");
        instance = this;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Porta de escuta:"));
        top.add(port);
        JButton start = new JButton("Iniciar servidor");
        start.addActionListener(e -> iniciar());
        JButton stop = new JButton("Parar servidor");
        stop.addActionListener(e -> parar());
        top.add(start);
        top.add(stop);
        top.add(status);
        add(top, BorderLayout.NORTH);

        JTable table = new JTable(model);
        JScrollPane usersPane = new JScrollPane(table);
        usersPane.setBorder(BorderFactory.createTitledBorder(
                "Usuarios autenticados com token ativo"));
        usersPane.setPreferredSize(new Dimension(900, 180));

        JTabbedPane logs = new JTabbedPane();
        logs.addTab("Mensagens recebidas (Cliente -> Servidor)",
                new JScrollPane(receivedLog));
        logs.addTab("Mensagens enviadas (Servidor -> Cliente)",
                new JScrollPane(sentLog));
        logs.addTab("Eventos do servidor", new JScrollPane(eventLog));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                usersPane, logs);
        split.setResizeWeight(0.28);
        add(split, BorderLayout.CENTER);

        setSize(1000, 720);
        setLocationRelativeTo(null);
        refresh = new javax.swing.Timer(1500, e -> atualizarUsuarios());
        refresh.start();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                parar();
            }
        });
    }

    private static JTextArea criarAreaLog() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setLineWrap(false);
        return area;
    }

    /** Eventos de ciclo de vida/diagnostico que nao sao mensagens do protocolo. */
    public static void log(String mensagem) {
        ServerFrame tela = instance;
        if (tela == null) {
            System.out.println(mensagem);
            return;
        }
        SwingUtilities.invokeLater(() -> tela.acrescentar(tela.eventLog, mensagem));
    }

    /** JSON recebido. A exibicao e formatada apenas na interface; o socket recebe linha compacta. */
    public static void logReceived(String json) {
        registrarJson(true, json);
    }

    /** JSON enviado. A exibicao e formatada apenas na interface; o socket envia linha compacta. */
    public static void logSent(String json) {
        registrarJson(false, json);
    }

    private static void registrarJson(boolean recebido, String json) {
        ServerFrame tela = instance;
        String formatado;
        try {
            formatado = PRETTY.toJson(JsonParser.parseString(json));
        } catch (RuntimeException ex) {
            formatado = json;
        }
        if (tela == null) {
            System.out.println((recebido ? "RECEBIDO: " : "ENVIADO: ") + formatado);
            return;
        }
        String conteudo = (recebido ? ">>> CLIENTE -> SERVIDOR" : "<<< SERVIDOR -> CLIENTE")
                + System.lineSeparator() + formatado;
        SwingUtilities.invokeLater(() ->
                tela.acrescentar(recebido ? tela.receivedLog : tela.sentLog, conteudo));
    }

    private void acrescentar(JTextArea area, String mensagem) {
        area.append(mensagem + System.lineSeparator() + System.lineSeparator());
        area.setCaretPosition(area.getDocument().getLength());
    }

    private void iniciar() {
        if (serverSocket != null && !serverSocket.isClosed()) {
            status.setText("Servidor em execucao");
            return;
        }
        try {
            int p = Integer.parseInt(port.getText().trim());
            if (p < 1 || p > 65535) throw new NumberFormatException("Porta fora do intervalo");
            Database.inicializar();
            serverSocket = new ServerSocket(p);
            pool = Executors.newCachedThreadPool();
            status.setText("Executando na porta " + p);
            log("Servidor iniciado na porta " + p);
            Thread acceptor = new Thread(() -> {
                while (!serverSocket.isClosed()) {
                    try {
                        Socket s = serverSocket.accept();
                        log("Conexao aceita de " + s.getInetAddress().getHostAddress());
                        pool.submit(new ClientHandler(s));
                    } catch (Exception ex) {
                        if (!serverSocket.isClosed()) {
                            SwingUtilities.invokeLater(() ->
                                    status.setText("Erro: " + ex.getMessage()));
                        }
                    }
                }
            }, "server-acceptor");
            acceptor.setDaemon(true);
            acceptor.start();
        } catch (Exception ex) {
            status.setText("Falha ao iniciar: " + ex.getMessage());
            log("Falha ao iniciar: " + ex.getMessage());
        }
    }

    private void parar() {
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {}
        if (pool != null) pool.shutdownNow();
        status.setText("Servidor parado");
        log("Servidor parado");
    }

    private void atualizarUsuarios() {
        if (!isDisplayable()) return;
        model.setRowCount(0);
        String sql = "SELECT user, role, datetime(token_last_activity/1000, 'unixepoch', 'localtime') AS atividade "
                + "FROM users WHERE token IS NOT NULL AND token_last_activity IS NOT NULL "
                + "AND (? - token_last_activity) < 1800000 ORDER BY user";
        try (Connection c = Database.conectar();
             PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, System.currentTimeMillis());
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) model.addRow(new Object[]{
                        r.getString("user"), r.getString("role"), r.getString("atividade")});
            }
        } catch (SQLException ex) {
            status.setText("Banco indisponivel: " + ex.getMessage());
        }
    }
}

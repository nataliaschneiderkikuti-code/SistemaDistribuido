package server;

import model.Message;
import service.CadastroResultado;
import service.UserService;
import util.JsonUtil;
import service.LoginResultado;
import service.LogoutResultado;
import service.ReadUserResultado;
import service.UpdateUserResultado;
import service.DeleteUserResultado;
import service.OperationResult;
import service.RoomService;
import service.ReservationService;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private final UserService userService;
    private final RoomService roomService;
    private final ReservationService reservationService;

    public ClientHandler(Socket socket) {
        this.socket = socket;
        this.userService = new UserService();
        this.roomService = new RoomService();
        this.reservationService = new ReservationService();
    }


    @Override
    public void run() {

        ServerFrame.log("Thread iniciada: " + Thread.currentThread().getName());

        try {
            // O protocolo encerra apenas a conexao apos 300 s sem atividade;
            // o token permanece valido no banco.
            socket.setSoTimeout(300_000);
        } catch (IOException e) {
            ServerFrame.log("Nao foi possivel configurar timeout: " + e.getMessage());
            try { socket.close(); } catch (IOException ignored) {}
            return;
        }

        try (
            InputStream input = socket.getInputStream();

            PrintWriter writer = new PrintWriter(
                    socket.getOutputStream(),
                    true,
                    StandardCharsets.UTF_8
            )
        ) {

            LinhaRecebida linha;

            while ((linha = lerLinhaLimitada(input)) != null) {

                // A mensagem ultrapassou o limite permitido.
                if (linha.excedeuLimite) {
                    enviarErro(writer,
                            "Mensagem excede o tamanho maximo");
                    continue;
                }

                // O protocolo exige que cada mensagem termine com LF.
                if (!linha.terminouComLF) {
                    enviarErro(writer, "Requisicao invalida");
                    break;
                }

                String jsonRecebido = linha.texto;

                ServerFrame.logReceived(jsonRecebido);

                
        Message mensagem;
        JsonObject objetoJson;

        try {
            JsonElement elemento = JsonParser.parseString(jsonRecebido);

            if (!elemento.isJsonObject()) {
                enviarErro(writer, "Requisicao invalida");
                continue;
            }

            objetoJson = elemento.getAsJsonObject();

            if (!objetoJson.has("op")
                    || objetoJson.get("op").isJsonNull()
                    || !objetoJson.get("op").isJsonPrimitive()
                    || !objetoJson.get("op").getAsJsonPrimitive().isString()
                    || objetoJson.get("op").getAsString().isBlank()) {

                enviarErro(writer, "Requisicao invalida");
                continue;
            }

            String op = objetoJson.get("op").getAsString();

            String erroCampos = validarCampos(objetoJson, op);

            if (erroCampos != null) {
                Message resposta = new Message(op + "_response");
                resposta.setStatus("400");
                resposta.setMessage(erroCampos);

                String jsonResposta = JsonUtil.toJson(resposta);
                ServerFrame.logSent(jsonResposta);
                writer.print(jsonResposta);
                writer.print('\n');
                writer.flush();
                continue;
            }

            mensagem = JsonUtil.fromJson(jsonRecebido);

        } catch (RuntimeException e) {
            enviarErro(writer, "Requisicao invalida");
            continue;
        }


                // A operação é obrigatória.
                if (mensagem == null
                        || mensagem.getOp() == null
                        || mensagem.getOp().isBlank()) {

                    enviarErro(writer, "Requisicao invalida");
                    continue;
                }

                ServerFrame.log("Operacao recebida: " + mensagem.getOp());

                Message resposta;

                switch (mensagem.getOp()) {

                    case "register":
                        resposta = processarCadastro(mensagem);
                        break;

                    case "login":
                        resposta = processarLogin(mensagem);
                        break;

                    case "logout":
                        resposta = processarLogout(mensagem);
                        break;

                    case "read_user":
                        resposta = processarReadUser(mensagem);
                        break;

                    case "update_user":
                        resposta = processarUpdateUser(mensagem);
                        break;

                    case "delete_user":
                        resposta = processarDeleteUser(mensagem);
                        break;

                    case "admin_list_users":
                        resposta = processarAdminListUsers(mensagem);
                        break;

                    case "admin_read_user":
                        resposta = processarAdminReadUser(mensagem);
                        break;

                    case "admin_update_user":
                        resposta = processarAdminUpdateUser(mensagem);
                        break;

                    case "admin_delete_user":
                        resposta = processarAdminDeleteUser(mensagem);
                        break;

                    case "create_room":
                        resposta = processarCreateRoom(mensagem);
                        break;

                    case "list_rooms":
                        resposta = processarListRooms(mensagem);
                        break;

                    case "read_room":
                        resposta = processarReadRoom(mensagem);
                        break;

                    case "update_room":
                        resposta = processarUpdateRoom(mensagem);
                        break;

                    case "delete_room":
                        resposta = processarDeleteRoom(mensagem);
                        break;

                    case "check_availability":
                        resposta = respostaOperacao("check_availability", reservationService.verificarDisponibilidade(mensagem.getToken(), mensagem.getRoomId(), mensagem.getDate(), mensagem.getStartTime(), mensagem.getEndTime()));
                        break;
                    case "create_reservation":
                        resposta = respostaOperacao("create_reservation", reservationService.criarReserva(mensagem.getToken(), mensagem.getRoomId(), mensagem.getDate(), mensagem.getStartTime(), mensagem.getEndTime(), mensagem.getTopic(), mensagem.getParticipants()));
                        break;
                    case "list_reservations":
                        resposta = respostaOperacao("list_reservations", reservationService.listarReservas(mensagem.getToken(), mensagem.getScope(), mensagem.getDate(), mensagem.getRoomId()));
                        break;
                    case "read_reservation":
                        resposta = respostaOperacao("read_reservation", reservationService.lerReserva(mensagem.getToken(), mensagem.getReservationId()));
                        break;
                    case "update_reservation":
                        resposta = respostaOperacao("update_reservation", reservationService.atualizarReserva(mensagem.getToken(), mensagem.getReservationId(),
                                mensagem.getStartTime(), mensagem.getEndTime(), mensagem.getTopic(),
                                mensagem.getParticipants(), mensagem.getRoomId(), mensagem.getDate()));
                        break;
                    case "delete_reservation":
                        resposta = respostaOperacao("delete_reservation", reservationService.excluirReserva(mensagem.getToken(), mensagem.getReservationId()));
                        break;

                    default:
                        resposta = criarErro("Operacao desconhecida");
                        break;
                }

                String jsonResposta = JsonUtil.toJson(resposta);

                ServerFrame.logSent(jsonResposta);

                // Envia LF (\n) explicitamente, inclusive no Windows.
                writer.print(jsonResposta);
                writer.print('\n');
                writer.flush();
            }

        } catch (IOException e) {

            ServerFrame.log("Erro na conexao com o cliente: " + e.getMessage());

        } finally {

            try {
                socket.close();
            } catch (IOException e) {
                // Ignora erro ao fechar socket.
            }

            ServerFrame.log("Cliente desconectado.");
        }
    }


    private Message processarCadastro(Message mensagem) {

        Message resposta = new Message("register_response");

        CadastroResultado resultado =
                userService.cadastrarUsuario(
                        mensagem.getUser(),
                        mensagem.getEmail(),
                        mensagem.getPassword()
                );

        switch (resultado) {

            case SUCESSO:
                resposta.setStatus("201");
                resposta.setMessage(
                        "Usuario cadastrado com sucesso"
                );
                break;

            case USUARIO_INVALIDO:
            case EMAIL_INVALIDO:
            case SENHA_INVALIDA:
                resposta.setStatus("400");
                resposta.setMessage(
                        "Dados de cadastro em formato invalido"
                );
                break;

            case USUARIO_JA_EXISTE:
            case EMAIL_JA_EXISTE:
                resposta.setStatus("409");
                resposta.setMessage(
                        "Usuario ou email ja cadastrado"
                );
                break;

            case ERRO_BANCO:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
                break;

            default:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
        }

        return resposta;
    }
    
    private Message processarLogin(Message mensagem) {

        Message resposta = new Message("login_response");

        LoginResultado resultado =
                userService.fazerLogin(
                        mensagem.getEmail(),
                        mensagem.getPassword()
                );

        switch (resultado.getStatus()) {

            case SUCESSO:
                resposta.setStatus("200");
                resposta.setMessage(
                        "Login realizado com sucesso"
                );
                resposta.setToken(
                        resultado.getToken()
                );
                resposta.setRole(
                        resultado.getRole()
                );
                break;

            case EMAIL_INVALIDO:
            case SENHA_INVALIDA:
                resposta.setStatus("400");
                resposta.setMessage(
                        "Email ou senha em formato invalido"
                );
                break;

            case CREDENCIAIS_INCORRETAS:
                resposta.setStatus("401");
                resposta.setMessage(
                        "Email ou senha incorretos"
                );
                break;

            case SESSAO_ATIVA:
                resposta.setStatus("409");
                resposta.setMessage(
                        "Usuario ja possui sessao ativa"
                );
                break;

            case ERRO_BANCO:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
                break;

            default:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
        }

        return resposta;
    }
    
    private Message processarLogout(Message mensagem) {

        Message resposta = new Message("logout_response");

        LogoutResultado resultado =
                userService.fazerLogout(
                        mensagem.getToken()
                );

        switch (resultado) {

            case SUCESSO:
                resposta.setStatus("200");
                resposta.setMessage(
                        "Logout realizado com sucesso"
                );
                break;
                
            case TOKEN_FORMATO_INVALIDO:
                resposta.setStatus("400");
                resposta.setMessage(
                        "Token em formato invalido"
                );
                break;

            case TOKEN_INVALIDO:
                resposta.setStatus("401");
                resposta.setMessage(
                        "Token invalido ou expirado"
                );
                break;

            case ERRO_BANCO:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
                break;

            default:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
        }

        return resposta;
    }
    
    private Message processarReadUser(Message mensagem) {

    Message resposta = new Message("read_user_response");

    ReadUserResultado resultado =
            userService.readUser(
                    mensagem.getToken()
            );

    switch (resultado.getStatus()) {

            case SUCESSO:
                resposta.setStatus("200");
                resposta.setMessage(
                        "Consulta realizada com sucesso"
                );

                resposta.setUser(
                        resultado.getUser()
                );

                resposta.setEmail(
                        resultado.getEmail()
                );

                resposta.setRole(
                        resultado.getRole()
                );

                resposta.setCreatedAt(
                        resultado.getCreatedAt()
                );
                break;

            case TOKEN_FORMATO_INVALIDO:
                resposta.setStatus("400");
                resposta.setMessage(
                        "Token em formato invalido"
                );
                break;

            case TOKEN_INVALIDO:
                resposta.setStatus("401");
                resposta.setMessage(
                        "Token invalido ou expirado"
                );
                break;

            case ERRO_BANCO:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
                break;

            default:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
        }

        return resposta;
    }
    
    private Message processarUpdateUser(Message mensagem) {

        Message resposta = new Message("update_user_response");

        UpdateUserResultado resultado =
                userService.atualizarUsuario(
                        mensagem.getToken(),
                        mensagem.getUser(),
                        mensagem.getPassword()
                );

        switch (resultado.getStatus()) {

            case SUCESSO:
                resposta.setStatus("200");
                resposta.setMessage(
                        "Dados atualizados com sucesso"
                );
                break;

            case DADOS_INVALIDOS:
                resposta.setStatus("400");
                resposta.setMessage(
                        "Dados em formato invalido"
                );
                break;
                
            case NENHUM_DADO:
                resposta.setStatus("400");
                resposta.setMessage("Nenhum dado para atualizar");
                break;

            case TOKEN_INVALIDO:
                resposta.setStatus("401");
                resposta.setMessage(
                        "Token invalido ou expirado"
                );
                break;

            case USUARIO_JA_EXISTE:
                resposta.setStatus("409");
                resposta.setMessage(
                        "Usuario ja esta em uso"
                );
                break;

            case ERRO_BANCO:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
                break;

            default:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
        }

        return resposta;
    }
    
    private Message processarDeleteUser(Message mensagem) {

        Message resposta = new Message("delete_user_response");

        DeleteUserResultado resultado =
                userService.deletarUsuario(
                        mensagem.getToken(),
                        mensagem.getPassword()
                );

        switch (resultado.getStatus()) {

            case SUCESSO:
                resposta.setStatus("200");
                resposta.setMessage(
                        "Usuario removido com sucesso"
                );
                break;

            case SENHA_FORMATO_INVALIDO:
                resposta.setStatus("400");
                resposta.setMessage("Senha em formato invalido");
                break;

            case SENHA_INCORRETA:
                resposta.setStatus("403");
                resposta.setMessage("Senha incorreta");
                break;

            case TOKEN_INVALIDO:
                resposta.setStatus("401");
                resposta.setMessage(
                        "Token invalido ou expirado"
                );
                break;

            case ULTIMO_ADMIN:
                resposta.setStatus("403");
                resposta.setMessage(
                        "Nao e possivel remover o ultimo administrador"
                );
                break;

            case ERRO_BANCO:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
                break;

            default:
                resposta.setStatus("500");
                resposta.setMessage(
                        "Erro interno do servidor"
                );
        }

        return resposta;
    }
    
    

    private Message respostaOperacao(String op, OperationResult resultado) {
        Message resposta = new Message(op + "_response");
        resposta.setStatus(resultado.getStatus());
        resposta.setMessage(resultado.getMessage());
        Map<String,Object> dados = resultado.getData();
        if (dados != null) {
            if (dados.containsKey("count")) resposta.setCount((String) dados.get("count"));
            if (dados.containsKey("users")) {
                @SuppressWarnings("unchecked")
                List<Map<String,Object>> users = (List<Map<String,Object>>) dados.get("users");
                resposta.setUsers(users);
            }
            if (dados.containsKey("rooms")) {
                @SuppressWarnings("unchecked")
                List<Map<String,Object>> rooms = (List<Map<String,Object>>) dados.get("rooms");
                resposta.setRooms(rooms);
            }
            if (dados.containsKey("room_id")) resposta.setRoomId((String) dados.get("room_id"));
            if (dados.containsKey("user")) resposta.setUser((String) dados.get("user"));
            if (dados.containsKey("email")) resposta.setEmail((String) dados.get("email"));
            if (dados.containsKey("role")) resposta.setRole((String) dados.get("role"));
            if (dados.containsKey("created_at")) resposta.setCreatedAt((String) dados.get("created_at"));
            if (dados.containsKey("name")) resposta.setName((String) dados.get("name"));
            if (dados.containsKey("capacity")) resposta.setCapacity((String) dados.get("capacity"));
            if (dados.containsKey("location")) resposta.setLocation((String) dados.get("location"));
            if (dados.containsKey("resources")) {
                @SuppressWarnings("unchecked")
                List<String> resources = (List<String>) dados.get("resources");
                resposta.setResources(resources);
            }
            if (dados.containsKey("room_status")) resposta.setRoomStatus((String) dados.get("room_status"));
            if (dados.containsKey("slots")) resposta.setSlots((List<String>) dados.get("slots"));
            if (dados.containsKey("reservations")) resposta.setReservations((List<Map<String,Object>>) dados.get("reservations"));
            if (dados.containsKey("agenda")) resposta.setAgenda((List<Map<String,Object>>) dados.get("agenda"));
            if (dados.containsKey("date")) resposta.setDate((String) dados.get("date"));
            if (dados.containsKey("start_time")) resposta.setStartTime((String) dados.get("start_time"));
            if (dados.containsKey("end_time")) resposta.setEndTime((String) dados.get("end_time"));
            if (dados.containsKey("topic")) resposta.setTopic((String) dados.get("topic"));
            if (dados.containsKey("participants")) resposta.setParticipants((String) dados.get("participants"));
            if (dados.containsKey("reservation_id")) resposta.setReservationId((String) dados.get("reservation_id"));
            if (dados.containsKey("available")) resposta.setAvailable((String) dados.get("available"));
        }
        return resposta;
    }

    private Message processarAdminListUsers(Message m) {
        return respostaOperacao("admin_list_users",
                userService.listarUsuariosAdmin(m.getToken()));
    }

    private Message processarAdminReadUser(Message m) {
        return respostaOperacao("admin_read_user",
                userService.lerUsuarioAdmin(m.getToken(), m.getTargetUser()));
    }

    private Message processarAdminUpdateUser(Message m) {
        return respostaOperacao("admin_update_user",
                userService.atualizarUsuarioAdmin(m.getToken(), m.getTargetUser(),
                        m.getUser(), m.getPassword(), m.getRole()));
    }

    private Message processarAdminDeleteUser(Message m) {
        return respostaOperacao("admin_delete_user",
                userService.deletarUsuarioAdmin(m.getToken(), m.getTargetUser()));
    }

    private Message processarCreateRoom(Message m) {
        return respostaOperacao("create_room",
                roomService.criarSala(m.getToken(), m.getName(), m.getCapacity(),
                        m.getLocation(), m.getResources(), m.getSlots()));
    }

    private Message processarListRooms(Message m) {
        return respostaOperacao("list_rooms", roomService.listarSalas(m.getToken(), m.getDate(), m.getStartTime(), m.getEndTime(), m.getMinCapacity()));
    }

    private Message processarReadRoom(Message m) {
        return respostaOperacao("read_room", roomService.lerSala(m.getToken(), m.getRoomId(), m.getDate()));
    }

    private Message processarUpdateRoom(Message m) {
        return respostaOperacao("update_room",
                roomService.atualizarSala(m.getToken(), m.getRoomId(), m.getName(),
                        m.getCapacity(), m.getLocation(),
                        m.getResources() == null ? List.of() : m.getResources(),
                        m.getRoomStatus(), m.getSlots()));
    }

    private Message processarDeleteRoom(Message m) {
        return respostaOperacao("delete_room",
                roomService.excluirSala(m.getToken(), m.getRoomId()));
    }

    private static final int TAMANHO_MAXIMO_MENSAGEM = 8192;

    private static class LinhaRecebida {

        private final String texto;
        private final boolean excedeuLimite;
        private final boolean terminouComLF;

        private LinhaRecebida(
                String texto,
                boolean excedeuLimite,
                boolean terminouComLF) {

            this.texto = texto;
            this.excedeuLimite = excedeuLimite;
            this.terminouComLF = terminouComLF;
        }
    }

    private LinhaRecebida lerLinhaLimitada(InputStream input)
            throws IOException {

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        int totalBytes = 0;
        boolean excedeuLimite = false;
        boolean terminouComLF = false;

        int valor;

        while ((valor = input.read()) != -1) {

            totalBytes++;

            if (totalBytes > TAMANHO_MAXIMO_MENSAGEM) {
                excedeuLimite = true;
            }

            if (valor == '\n') {
                terminouComLF = true;
                break;
            }

            if (!excedeuLimite) {
                buffer.write(valor);
            }
        }

        // EOF sem nenhum byte significa que o cliente desconectou.
        if (totalBytes == 0) {
            return null;
        }

        String texto = buffer.toString(StandardCharsets.UTF_8);

        return new LinhaRecebida(
                texto,
                excedeuLimite,
                terminouComLF
        );
    }

    private Message criarErro(String mensagemErro) {

        Message resposta = new Message("error");
        resposta.setStatus("400");
        resposta.setMessage(mensagemErro);

        return resposta;
    }

    private void enviarErro(
            PrintWriter writer,
            String mensagemErro) {

        Message resposta = criarErro(mensagemErro);
        String json = JsonUtil.toJson(resposta);
        ServerFrame.logSent(json);
        writer.print(json);
        writer.print('\n');
        writer.flush();
    }
    
    
    
    private String validarCampos(JsonObject json, String op) {
        Map<String,String[]> required = new java.util.HashMap<>();
        Map<String,String[]> strings = new java.util.HashMap<>();
        required.put("register",new String[]{"op","user","email","password"});
        required.put("login",new String[]{"op","email","password"});
        for(String opToken:new String[]{"logout","read_user","admin_list_users","list_rooms","list_reservations"}) required.put(opToken,new String[]{"op","token"});
        required.put("update_user",new String[]{"op","token","user","password"});
        required.put("delete_user",new String[]{"op","token","password"});
        required.put("admin_read_user",new String[]{"op","token","target_user"}); required.put("admin_delete_user",new String[]{"op","token","target_user"});
        required.put("admin_update_user",new String[]{"op","token","target_user","user","password","role"});
        required.put("create_room",new String[]{"op","token","name","capacity","location","resources","slots"});
        required.put("read_room",new String[]{"op","token"}); required.put("delete_room",new String[]{"op","token","room_id"});
        required.put("update_room",new String[]{"op","token","room_id","name","capacity","location","room_status"});
        required.put("check_availability",new String[]{"op","token","room_id","date","start_time","end_time"});
        required.put("create_reservation",new String[]{"op","token","room_id","date","start_time","end_time","topic","participants"});
        required.put("read_reservation",new String[]{"op","token","reservation_id"}); required.put("delete_reservation",new String[]{"op","token","reservation_id"});
        required.put("update_reservation",new String[]{"op","token","reservation_id","start_time","end_time","topic","participants"});
        if(!required.containsKey(op)) return null;
        String msg="Dados em formato invalido";
        if(op.equals("create_room")||op.equals("update_room"))msg="Dados da sala em formato invalido";
        if(op.equals("create_reservation")||op.equals("update_reservation"))msg="Dados da reserva em formato invalido";
        if(op.equals("list_rooms")||op.equals("list_reservations"))msg="Filtros em formato invalido";
        for(String key:required.get(op)) {
            if(!json.has(key)||json.get(key).isJsonNull()) return msg;
            if(key.equals("resources")||key.equals("slots")) { if(!json.get(key).isJsonArray())return msg; for(JsonElement e:json.getAsJsonArray(key))if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())return msg; }
            else if(!json.get(key).isJsonPrimitive()||!json.getAsJsonPrimitive(key).isString())return msg;
        }
        for(String key:new String[]{"date","start_time","end_time","min_capacity","scope","room_id","target_user","reservation_id"}) {
            if(json.has(key)&&(json.get(key).isJsonNull()||!json.get(key).isJsonPrimitive()||!json.getAsJsonPrimitive(key).isString()))return msg;
        }
        if(op.equals("update_room")) {
            for (String lista : new String[]{"resources", "slots"}) {
                if (json.has(lista)) {
                    if (json.get(lista).isJsonNull() || !json.get(lista).isJsonArray()) return msg;
                    for (JsonElement e : json.getAsJsonArray(lista)) {
                        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) return msg;
                    }
                }
            }
        }
        if(op.equals("update_user")&&json.has("email"))return msg;
        return null;
    }
}

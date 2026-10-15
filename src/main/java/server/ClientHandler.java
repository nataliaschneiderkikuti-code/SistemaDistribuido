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

    public ClientHandler(Socket socket) {
        this.socket = socket;
        this.userService = new UserService();
    }


    @Override
    public void run() {

        System.out.println(
                "Thread iniciada: "
                + Thread.currentThread().getName()
        );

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

                System.out.println("Recebido do cliente:");
                System.out.println(jsonRecebido);

                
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

                writer.print(JsonUtil.toJson(resposta));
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

                System.out.println(
                        "Operacao recebida: " + mensagem.getOp()
                );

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

                    default:
                        resposta = criarErro("Operacao desconhecida");
                        break;
                }

                String jsonResposta = JsonUtil.toJson(resposta);

                System.out.println("Enviando para o cliente:");
                System.out.println(jsonResposta);

                // Envia LF (\n) explicitamente, inclusive no Windows.
                writer.print(jsonResposta);
                writer.print('\n');
                writer.flush();
            }

        } catch (IOException e) {

            System.out.println(
                    "Erro na conexao com o cliente: "
                    + e.getMessage()
            );

        } finally {

            try {
                socket.close();
            } catch (IOException e) {
                // Ignora erro ao fechar socket.
            }

            System.out.println("Cliente desconectado.");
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

        writer.print(JsonUtil.toJson(resposta));
        writer.print('\n');
        writer.flush();
    }
    
    
    
    private String validarCampos(JsonObject json, String op) {

        String[] obrigatorios;
        String[] conhecidos;

        switch (op) {
            case "register":
                obrigatorios = new String[]{
                    "op", "user", "email", "password"
                };
                conhecidos = obrigatorios;
                break;

            case "login":
                obrigatorios = new String[]{
                    "op", "email", "password"
                };
                conhecidos = obrigatorios;
                break;

            case "logout":
            case "read_user":
                obrigatorios = new String[]{
                    "op", "token"
                };
                conhecidos = obrigatorios;
                break;

            case "update_user":
                if (json.has("email")) {
                    return "Dados em formato invalido";
                }

                obrigatorios = new String[]{
                    "op", "token", "user", "password"
                };
                conhecidos = obrigatorios;
                break;

            case "delete_user":
                obrigatorios = new String[]{
                    "op", "token", "password"
                };
                conhecidos = obrigatorios;
                break;

            default:
                // A operação desconhecida será tratada no switch do run().
                return null;
        }

        // Verifica se os campos obrigatórios existem.
        for (String campo : obrigatorios) {
            if (!json.has(campo)) {
                return "Dados em formato invalido";
            }
        }

        // Valida os tipos apenas dos campos reconhecidos.
        // Campos desconhecidos são ignorados.
        for (String campo : conhecidos) {
            JsonElement valor = json.get(campo);

            if (valor == null
                    || valor.isJsonNull()
                    || !valor.isJsonPrimitive()
                    || !valor.getAsJsonPrimitive().isString()) {
                return "Dados em formato invalido";
            }
        }

        return null;
    }



}

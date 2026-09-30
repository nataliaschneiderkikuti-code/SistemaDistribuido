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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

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

            String jsonRecebido;

            while ((jsonRecebido = reader.readLine()) != null) {

                System.out.println("Recebido do cliente:");
                System.out.println(jsonRecebido);

                Message mensagem = JsonUtil.fromJson(jsonRecebido);

                System.out.println(
                        "Operacao recebida: "
                        + mensagem.getOp()
                );

                Message resposta;

                if ("register".equals(mensagem.getOp())) {

                    resposta = processarCadastro(mensagem);

                } else if ("login".equals(mensagem.getOp())) {

                    resposta = processarLogin(mensagem);

                } else if ("logout".equals(mensagem.getOp())) {

                    resposta = processarLogout(mensagem);
                } else if ("read_user".equals(mensagem.getOp())) {

                    resposta = processarReadUser(mensagem); 
                }else if ("update_user".equals(mensagem.getOp())) {

                    resposta = processarUpdateUser(mensagem);

                }else if ("delete_user".equals(mensagem.getOp())) {

                    resposta = processarDeleteUser(mensagem);

                }else {

                    resposta = new Message(
                            mensagem.getOp() + "_response"
                    );

                    resposta.setStatus("400");
                    resposta.setMessage(
                            "Operacao ainda nao implementada"
                    );
                }

                String jsonResposta = JsonUtil.toJson(resposta);

                System.out.println("Enviando para o cliente:");
                System.out.println(jsonResposta);

                writer.println(jsonResposta);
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
                // Ignora erro ao fechar socket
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

            case SENHA_INVALIDA:
                resposta.setStatus("400");
                resposta.setMessage(
                        "Senha invalida"
                );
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
}

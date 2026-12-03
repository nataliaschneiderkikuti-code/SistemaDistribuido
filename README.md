# Sistema Distribuído — Reserva de Salas

Projeto da disciplina de Sistemas Distribuídos (Java 24, Maven, TCP, JSON, threads e SQLite).

## Interfaces gráficas

O projeto possui duas aplicações Swing:

- **Servidor:** campo para a porta de escuta, botões para iniciar/parar, tabela de usuários com sessão ativa e console das mensagens JSON recebidas/enviadas.
- **Cliente:** campos para IP e porta do servidor, conexão TCP e operações de cadastro/login, consultas de salas/disponibilidade e CRUD de reservas. As mensagens JSON enviadas e recebidas são exibidas na própria janela.

A comunicação segue o protocolo: UTF-8, um objeto JSON por linha terminada em LF, uma resposta por requisição. Os valores do protocolo são strings.

## Como executar

1. Abra o projeto na IDE (NetBeans) como projeto Maven.
2. Confirme que o JDK 24 está configurado.
3. Execute `server.Server` para abrir a interface do servidor. Informe a porta (por padrão `20000`) e clique em **Iniciar servidor**.
4. Execute `client.Client` para abrir a interface do cliente. Informe o IP e a porta configurados no servidor e clique em **Conectar**.
5. Para testar em uma única máquina, use `127.0.0.1`. Para clientes em outras máquinas, informe o IP da máquina que executa o servidor e permita a porta no firewall.

O ponto de entrada configurado no projeto (`com.mycompany.projetosd.ProjetoSD`) também abre a interface do servidor. As versões de terminal anteriores foram preservadas como `client.ClientConsole` e `server.ServerConsole`, caso queira executá-las pela IDE.

## Conta administrativa inicial

Quando o banco ainda não possui administrador, o servidor cria a conta definida pelo protocolo:

- Usuário: `admin`
- E-mail: `admin@admin.com`
- Senha: `admin`

## Reservas

- Horários seguem os códigos de aula da UTFPR (`2M1`, `4T3` etc.). Na interface do cliente, os horários são informados como início e fim (`07:30`, `08:20`).
- O servidor valida capacidade, funcionamento da sala, datas, conflitos e permissões.
- A criação e a verificação/gravação de reserva são protegidas por lock por sala, evitando duas reservas simultâneas no mesmo período.
- A atualização de reserva altera horário, tópico, participantes e também pode trocar a sala (`room_id`) e a data (`date`) na mesma operação.
- A lista do servidor considera usuários com token ativo e atividade nos últimos 30 minutos.

## Banco de Dados

O banco SQLite é criado como `sistema.db` no diretório de execução.

## Observação

O cliente e o servidor precisam executar em processos separados. Para avaliação em máquinas diferentes, o cliente deve apontar para o IP público/privado acessível do servidor.

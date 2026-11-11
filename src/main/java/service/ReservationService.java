package service;

import database.Database;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Implementa as operações de reservas do protocolo 2.8.0. */
public class ReservationService {
    private final UserService users = new UserService();
    private static final Map<Long,Object> LOCKS = new ConcurrentHashMap<>();
    private Object lock(long roomId) { return LOCKS.computeIfAbsent(roomId, k -> new Object()); }

    private String usuarioDoToken(Connection c,String token) throws SQLException {
        try(PreparedStatement p=c.prepareStatement("SELECT user FROM users WHERE token=?")) {
            p.setString(1,token); try(ResultSet r=p.executeQuery()){ return r.next()?r.getString(1):null; }
        }
    }
    private boolean admin(String token) { return "200".equals(users.verificarAdmin(token)); }
    private OperationResult acesso(String token) {
        String s=users.verificarTokenLogado(token);
        if("200".equals(s)) return null;
        return OperationResult.erro("401","Token invalido ou expirado");
    }
    private Map<String,String> sala(Connection c,long id) throws SQLException {
        try(PreparedStatement p=c.prepareStatement("SELECT name,capacity,room_status,slots FROM rooms WHERE id=?")) {
            p.setLong(1,id); try(ResultSet r=p.executeQuery()) { if(!r.next())return null;
                Map<String,String> m=new HashMap<>(); m.put("name",r.getString("name"));m.put("capacity",r.getString("capacity"));m.put("room_status",r.getString("room_status"));m.put("slots",r.getString("slots"));return m;
            }
        }
    }
    private List<String> slots(String json) { return new com.google.gson.Gson().fromJson(json,new com.google.gson.reflect.TypeToken<List<String>>(){}.getType()); }
    private boolean conflito(Connection c,long room,String date,String start,String end,String ignorar) throws SQLException {
        String sql="SELECT id FROM reservations WHERE room_id=? AND date=? AND (? < end_time AND ? > start_time)"+(ignorar==null?"":" AND id<>?");
        try(PreparedStatement p=c.prepareStatement(sql)) { p.setLong(1,room);p.setString(2,date);p.setString(3,start);p.setString(4,end);if(ignorar!=null)p.setLong(5,Long.parseLong(ignorar));try(ResultSet r=p.executeQuery()){return r.next();} }
    }
    private boolean funcionamento(Map<String,String> room,String date,String start,String end) {
        List<String> allowed=slots(room.get("slots"));
        if(allowed==null)return false;
        List<String> required=HorarioUtfpr.codigosOcupados(date,start,end);
        return !required.isEmpty() && allowed.containsAll(required);
    }
    private OperationResult validarReserva(String date,String start,String end,String topic,String participants) {
        if(!HorarioUtfpr.dataValida(date)||HorarioUtfpr.dataPassada(date)||!HorarioUtfpr.horarioValido(start,end)
            || topic==null||!topic.matches("^[A-Za-z0-9 ,.-]{1,60}$")
            || participants==null||!participants.matches("^[1-9][0-9]{0,3}$"))
            return OperationResult.erro("400","Dados da reserva em formato invalido");
        return null;
    }
    public OperationResult verificarDisponibilidade(String token,String roomId,String date,String start,String end) {
        OperationResult a=acesso(token);if(a!=null)return a;
        if(!id(roomId)||!HorarioUtfpr.dataValida(date)||!HorarioUtfpr.horarioValido(start,end))return OperationResult.erro("400","Dados em formato invalido");
        try(Connection c=Database.conectar()) { long id=Long.parseLong(roomId);Map<String,String> room=sala(c,id);if(room==null)return OperationResult.erro("404","Sala nao encontrada");
            boolean available="active".equals(room.get("room_status"))&&funcionamento(room,date,start,end)&&!conflito(c,id,date,start,end,null);
            return OperationResult.sucesso("Consulta realizada com sucesso",map("room_id",roomId,"date",date,"start_time",start,"end_time",end,"available",String.valueOf(available)));
        } catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    public OperationResult criarReserva(String token,String roomId,String date,String start,String end,String topic,String participants) {
        OperationResult a=acesso(token);if(a!=null)return a;
        OperationResult v=validarReserva(date,start,end,topic,participants);if(v!=null)return v;
        if(!id(roomId))return OperationResult.erro("400","Dados da reserva em formato invalido");
        long rid=Long.parseLong(roomId);
        synchronized(lock(rid)) {
            try(Connection c=Database.conectar()) { Map<String,String> room=sala(c,rid);if(room==null)return OperationResult.erro("404","Sala nao encontrada");
                if(!"active".equals(room.get("room_status")))return OperationResult.erro("409","Sala indisponivel para reserva");
                if(!funcionamento(room,date,start,end))return OperationResult.erro("409","Horario fora do funcionamento da sala");
                if(Integer.parseInt(participants)>Integer.parseInt(room.get("capacity")))return OperationResult.erro("400","Dados da reserva em formato invalido");
                if(conflito(c,rid,date,start,end,null))return OperationResult.erro("409","Sala ja reservada no periodo solicitado");
                String user=usuarioDoToken(c,token);
                try(PreparedStatement p=c.prepareStatement("INSERT INTO reservations(room_id,user,date,start_time,end_time,topic,participants,created_at) VALUES(?,?,?,?,?,?,?,datetime('now','localtime'))",Statement.RETURN_GENERATED_KEYS)) {
                    p.setLong(1,rid);p.setString(2,user);p.setString(3,date);p.setString(4,start);p.setString(5,end);p.setString(6,topic);p.setString(7,participants);p.executeUpdate();
                    try(ResultSet r=p.getGeneratedKeys()){String id=r.next()?String.valueOf(r.getLong(1)):"";return OperationResult.criado("Reserva realizada com sucesso",map("reservation_id",id));}
                }
            }catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
        }
    }
    public OperationResult listarReservas(String token,String scope,String date,String roomId) {
        OperationResult a=acesso(token);if(a!=null)return a;
        if(scope==null||scope.isEmpty())scope="mine";
        if(!Set.of("mine","all").contains(scope)||date!=null&&!date.isEmpty()&&!HorarioUtfpr.dataValida(date)||roomId!=null&&!roomId.isEmpty()&&!id(roomId))return OperationResult.erro("400","Filtros em formato invalido");
        if("all".equals(scope)&&!admin(token))return OperationResult.erro("403","Permissao insuficiente");
        try(Connection c=Database.conectar()) {String user=usuarioDoToken(c,token);StringBuilder q=new StringBuilder("SELECT r.id reservation_id,r.room_id,rooms.name,r.user,r.date,r.start_time,r.end_time,r.topic,r.participants FROM reservations r JOIN rooms ON rooms.id=r.room_id WHERE 1=1");List<String> args=new ArrayList<>();
            if("mine".equals(scope)){q.append(" AND r.user=?");args.add(user);}if(date!=null&&!date.isEmpty()){q.append(" AND r.date=?");args.add(date);}if(roomId!=null&&!roomId.isEmpty()){q.append(" AND r.room_id=?");args.add(roomId);}q.append(" ORDER BY r.date,r.start_time");
            List<Map<String,Object>> list=new ArrayList<>();try(PreparedStatement p=c.prepareStatement(q.toString())){for(int i=0;i<args.size();i++)p.setString(i+1,args.get(i));try(ResultSet r=p.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();for(String k:List.of("reservation_id","room_id","name","user","date","start_time","end_time","topic","participants"))m.put(k,r.getString(k));list.add(m);}}}
            return OperationResult.sucesso("Consulta realizada com sucesso",map("count",String.valueOf(list.size()),"reservations",list));
        }catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    public OperationResult lerReserva(String token,String reservationId) {
        OperationResult a=acesso(token);if(a!=null)return a;if(!id(reservationId))return OperationResult.erro("400","Dados em formato invalido");
        try(Connection c=Database.conectar()){String user=usuarioDoToken(c,token);try(PreparedStatement p=c.prepareStatement("SELECT r.id reservation_id,r.room_id,rooms.name,r.user,r.date,r.start_time,r.end_time,r.topic,r.participants,r.created_at FROM reservations r JOIN rooms ON rooms.id=r.room_id WHERE r.id=?")){p.setLong(1,Long.parseLong(reservationId));try(ResultSet r=p.executeQuery()){if(!r.next())return OperationResult.erro("404","Reserva nao encontrada");if(!admin(token)&&!user.equals(r.getString("user")))return OperationResult.erro("403","Permissao insuficiente");Map<String,Object> m=new LinkedHashMap<>();for(String k:List.of("reservation_id","room_id","name","user","date","start_time","end_time","topic","participants","created_at"))m.put(k,r.getString(k));return OperationResult.sucesso("Consulta realizada com sucesso",m);}}}catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    public OperationResult atualizarReserva(String token,String reservationId,String start,String end,String topic,String participants) {
        OperationResult a=acesso(token);if(a!=null)return a;if(!id(reservationId)||start==null||end==null||topic==null||participants==null)return OperationResult.erro("400","Dados da reserva em formato invalido");
        try(Connection c=Database.conectar()){String user=usuarioDoToken(c,token);long id=Long.parseLong(reservationId);long roomId;String date,oldStart,oldEnd,oldTopic,oldParticipants,owner;
            try(PreparedStatement p=c.prepareStatement("SELECT * FROM reservations WHERE id=?")){p.setLong(1,id);try(ResultSet r=p.executeQuery()){if(!r.next())return OperationResult.erro("404","Reserva nao encontrada");owner=r.getString("user");if(!owner.equals(user))return OperationResult.erro("403","Permissao insuficiente");roomId=r.getLong("room_id");date=r.getString("date");oldStart=r.getString("start_time");oldEnd=r.getString("end_time");oldTopic=r.getString("topic");oldParticipants=r.getString("participants");}}
            if(LocalDateTime.of(LocalDate.parse(date),LocalTime.parse(oldEnd)).isBefore(LocalDateTime.now()))return OperationResult.erro("409","Reserva ja encerrada");
            String ns=start.isEmpty()?oldStart:start,ne=end.isEmpty()?oldEnd:end,nt=topic.isEmpty()?oldTopic:topic,np=participants.isEmpty()?oldParticipants:participants;
            OperationResult val=validarReserva(date,ns,ne,nt,np);if(val!=null)return val;
            synchronized(lock(roomId)){Map<String,String> room=sala(c,roomId);if(!funcionamento(room,date,ns,ne))return OperationResult.erro("409","Horario fora do funcionamento da sala");if(Integer.parseInt(np)>Integer.parseInt(room.get("capacity")))return OperationResult.erro("400","Dados da reserva em formato invalido");if(conflito(c,roomId,date,ns,ne,reservationId))return OperationResult.erro("409","Sala ja reservada no periodo solicitado");try(PreparedStatement p=c.prepareStatement("UPDATE reservations SET start_time=?,end_time=?,topic=?,participants=? WHERE id=?")){p.setString(1,ns);p.setString(2,ne);p.setString(3,nt);p.setString(4,np);p.setLong(5,id);p.executeUpdate();}return OperationResult.sucesso("Reserva atualizada com sucesso",null);}
        }catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    public OperationResult excluirReserva(String token,String reservationId) {
        OperationResult a=acesso(token);if(a!=null)return a;if(!id(reservationId))return OperationResult.erro("400","Dados em formato invalido");
        try(Connection c=Database.conectar()){String user=usuarioDoToken(c,token);long rid;String owner,date,end;try(PreparedStatement p=c.prepareStatement("SELECT room_id,user,date,end_time FROM reservations WHERE id=?")){p.setLong(1,Long.parseLong(reservationId));try(ResultSet r=p.executeQuery()){if(!r.next())return OperationResult.erro("404","Reserva nao encontrada");rid=r.getLong(1);owner=r.getString(2);date=r.getString(3);end=r.getString(4);}}
            if(!admin(token)&&!user.equals(owner))return OperationResult.erro("403","Permissao insuficiente");if(LocalDateTime.of(LocalDate.parse(date),LocalTime.parse(end)).isBefore(LocalDateTime.now()))return OperationResult.erro("409","Reserva ja encerrada");synchronized(lock(rid)){try(PreparedStatement p=c.prepareStatement("DELETE FROM reservations WHERE id=?")){p.setLong(1,Long.parseLong(reservationId));p.executeUpdate();}}return OperationResult.sucesso("Reserva cancelada com sucesso",null);
        }catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    private boolean id(String s){return s!=null&&s.matches("^[0-9]{1,10}$");}
    private Map<String,Object> map(Object... a){Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i<a.length;i+=2)m.put((String)a[i],a[i+1]);return m;}
}

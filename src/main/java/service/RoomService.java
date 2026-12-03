package service;

import database.Database;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class RoomService {
    private static final String NAME="^[A-Za-z0-9 -]{1,30}$", CAP="^[1-9][0-9]{0,3}$", LOC="^[A-Za-z0-9 ,.-]{1,60}$";
    private static final Gson G=new Gson();
    private static final Type LIST=new TypeToken<List<String>>(){}.getType();
    private final UserService users=new UserService();
    private final ReservationService reservations=new ReservationService();

    public OperationResult criarSala(String token,String name,String capacity,String location,List<String> resources,List<String> slots) {
        if(!validarDados(name,capacity,location,resources)||!HorarioUtfpr.validarSlots(slots))return OperationResult.erro("400","Dados da sala em formato invalido");
        String auth=users.verificarAdmin(token);if(!"200".equals(auth))return erroAcesso(auth);
        try(Connection c=Database.conectar()){
            try(PreparedStatement p=c.prepareStatement("SELECT id FROM rooms WHERE name=?")){p.setString(1,name);try(ResultSet r=p.executeQuery()){if(r.next())return OperationResult.erro("409","Sala ja cadastrada");}}
            try(PreparedStatement p=c.prepareStatement("INSERT INTO rooms(name,capacity,location,resources,room_status,slots) VALUES(?,?,?,?, 'active',?)",Statement.RETURN_GENERATED_KEYS)){
                p.setString(1,name);p.setString(2,capacity);p.setString(3,location);p.setString(4,G.toJson(resources));p.setString(5,G.toJson(slots));p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){return OperationResult.criado("Sala cadastrada com sucesso",map("room_id",r.next()?String.valueOf(r.getLong(1)):""));}}
        }catch(SQLException e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    public OperationResult listarSalas(String token,String date,String start,String end,String minCapacity) {
        boolean trio=notEmpty(date)||notEmpty(start)||notEmpty(end);
        if(date!=null&&date.isEmpty()||start!=null&&start.isEmpty()||end!=null&&end.isEmpty()
                ||minCapacity!=null&&minCapacity.isEmpty()
                ||trio&&(!notEmpty(date)||!notEmpty(start)||!notEmpty(end)||!HorarioUtfpr.dataValida(date)||!HorarioUtfpr.horarioValido(start,end))
                ||notEmpty(minCapacity)&&!minCapacity.matches("^[1-9][0-9]{0,3}$"))
            return OperationResult.erro("400","Filtros em formato invalido");
        String auth=users.verificarTokenLogado(token);if(!"200".equals(auth))return OperationResult.erro("401","Token invalido ou expirado");
        try(Connection c=Database.conectar();PreparedStatement p=c.prepareStatement("SELECT * FROM rooms ORDER BY id");ResultSet r=p.executeQuery()){
            List<Map<String,Object>> out=new ArrayList<>();while(r.next()){
                Map<String,Object> m=mapear(r);if(notEmpty(minCapacity)&&Integer.parseInt((String)m.get("capacity"))<Integer.parseInt(minCapacity))continue;
                if(trio){Map<String,String> room=Map.of("room_status",(String)m.get("room_status"),"slots",G.toJson(m.get("slots")));boolean ok="active".equals(room.get("room_status"))&&funcionamento(room,date,start,end)&&!ocupada(c,r.getLong("id"),date,start,end);m.put("available",String.valueOf(ok));}
                out.add(m);
            }return OperationResult.sucesso("Consulta realizada com sucesso",map("count",String.valueOf(out.size()),"rooms",out));
        }catch(Exception e){e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
    }
    public OperationResult lerSala(String token, String roomId, String date) {
        // room_id ausente significa consultar todas as salas; enviado vazio/invalido e 400.
        if ((roomId != null && !id(roomId))
                || (date != null && (date.isEmpty() || !HorarioUtfpr.dataValida(date)))) {
            return OperationResult.erro("400", "Dados em formato invalido");
        }

        String auth = users.verificarTokenLogado(token);
        if (!"200".equals(auth)) {
            return OperationResult.erro("401", "Token invalido ou expirado");
        }

        try (Connection c = Database.conectar()) {
            if (roomId == null) {
                List<Map<String, Object>> rooms = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("SELECT * FROM rooms ORDER BY id");
                     ResultSet r = p.executeQuery()) {
                    while (r.next()) {
                        Map<String, Object> room = mapear(r);
                        if (date != null) {
                            long currentRoomId = r.getLong("id");
                            room.put("date", date);
                            room.put("agenda", agenda(c, token, currentRoomId, date,
                                    (List<String>) room.get("slots"),
                                    (String) room.get("room_status")));
                        }
                        rooms.add(room);
                    }
                }
                return OperationResult.sucesso("Consulta realizada com sucesso",
                        map("count", String.valueOf(rooms.size()), "rooms", rooms));
            }

            long idSala = Long.parseLong(roomId);
            try (PreparedStatement p = c.prepareStatement("SELECT * FROM rooms WHERE id=?")) {
                p.setLong(1, idSala);
                try (ResultSet r = p.executeQuery()) {
                    if (!r.next()) {
                        return OperationResult.erro("404", "Sala nao encontrada");
                    }
                    Map<String, Object> data = mapear(r);
                    if (date != null) {
                        data.put("date", date);
                        data.put("agenda", agenda(c, token, idSala, date,
                                (List<String>) data.get("slots"),
                                (String) data.get("room_status")));
                    }
                    return OperationResult.sucesso("Consulta realizada com sucesso", data);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            return OperationResult.erro("500", "Erro interno do servidor");
        }
    }
    public OperationResult atualizarSala(String token,String roomId,String name,String capacity,String location,List<String> resources,String status,List<String> slots) {
        if(!id(roomId)||name==null||capacity==null||location==null||resources==null||status==null
                ||resources.stream().anyMatch(Objects::isNull)||slots!=null&&slots.stream().anyMatch(Objects::isNull))
            return OperationResult.erro("400","Dados da sala em formato invalido");
        if(!name.isEmpty()&&!name.matches(NAME)||!capacity.isEmpty()&&!capacity.matches(CAP)
                ||!location.isEmpty()&&!location.matches(LOC)||!status.isEmpty()&&!status.matches("^(active|inactive)$")
                ||slots!=null&&!slots.isEmpty()&&!HorarioUtfpr.validarSlots(slots)
                ||resources.stream().anyMatch(x->!x.equals("0")&&!x.matches("^[A-Za-z0-9 -]{1,30}$"))
                ||resources.contains("0")&&resources.size()!=1)
            return OperationResult.erro("400","Dados da sala em formato invalido");
        boolean nada=name.isEmpty()&&capacity.isEmpty()&&location.isEmpty()&&status.isEmpty()
                &&resources.isEmpty()&&(slots==null||slots.isEmpty());
        if(nada)return OperationResult.erro("400","Nenhum dado para atualizar");
        String auth=users.verificarAdmin(token);if(!"200".equals(auth))return erroAcesso(auth);
        long id=Long.parseLong(roomId);
        synchronized(ReservationService.lockDaSala(id)) {
            try(Connection c=Database.conectar()) {
                Map<String,Object> old;
                try(PreparedStatement p=c.prepareStatement("SELECT * FROM rooms WHERE id=?")) {
                    p.setLong(1,id);try(ResultSet r=p.executeQuery()) {
                        if(!r.next())return OperationResult.erro("404","Sala nao encontrada");
                        old=mapear(r);
                    }
                }
                String n=name.isEmpty()?(String)old.get("name"):name;
                String cap=capacity.isEmpty()?(String)old.get("capacity"):capacity;
                String loc=location.isEmpty()?(String)old.get("location"):location;
                String st=status.isEmpty()?(String)old.get("room_status"):status;
                List<String> sl=slots==null||slots.isEmpty()?(List<String>)old.get("slots"):slots;
                List<String> res=resources.isEmpty()?(List<String>)old.get("resources")
                        :resources.equals(List.of("0"))?List.of():resources;
                try(PreparedStatement p=c.prepareStatement("SELECT id FROM rooms WHERE name=? AND id<>?")) {
                    p.setString(1,n);p.setLong(2,id);try(ResultSet r=p.executeQuery()) {
                        if(r.next())return OperationResult.erro("409","Sala ja cadastrada");
                    }
                }
                try(PreparedStatement p=c.prepareStatement("SELECT participants FROM reservations WHERE room_id=? AND datetime(date || ' ' || end_time) > datetime('now','localtime')")) {
                    p.setLong(1,id);try(ResultSet r=p.executeQuery()) {
                        while(r.next())if(Integer.parseInt(cap)<Integer.parseInt(r.getString("participants")))
                            return OperationResult.erro("409","Capacidade menor que participantes de reservas ativas");
                    }
                }
                try(PreparedStatement p=c.prepareStatement("UPDATE rooms SET name=?,capacity=?,location=?,resources=?,room_status=?,slots=? WHERE id=?")) {
                    p.setString(1,n);p.setString(2,cap);p.setString(3,loc);p.setString(4,G.toJson(res));
                    p.setString(5,st);p.setString(6,G.toJson(sl));p.setLong(7,id);p.executeUpdate();
                }
                return OperationResult.sucesso("Sala atualizada com sucesso",null);
            } catch(Exception e) {e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
        }
    }
    public OperationResult excluirSala(String token,String roomId) {
        if(!id(roomId))return OperationResult.erro("400","Dados em formato invalido");
        String auth=users.verificarAdmin(token);if(!"200".equals(auth))return erroAcesso(auth);
        long id=Long.parseLong(roomId);
        synchronized(ReservationService.lockDaSala(id)) {
            try(Connection c=Database.conectar()) {
                try(PreparedStatement p=c.prepareStatement("SELECT id FROM rooms WHERE id=?")) {
                    p.setLong(1,id);try(ResultSet r=p.executeQuery()) {
                        if(!r.next())return OperationResult.erro("404","Sala nao encontrada");
                    }
                }
                try(PreparedStatement p=c.prepareStatement("SELECT id FROM reservations WHERE room_id=? AND datetime(date || ' ' || end_time) > datetime('now','localtime') LIMIT 1")) {
                    p.setLong(1,id);try(ResultSet r=p.executeQuery()) {
                        if(r.next())return OperationResult.erro("409","Sala possui reservas ativas");
                    }
                }
                try(PreparedStatement p=c.prepareStatement("DELETE FROM reservations WHERE room_id=?")) {p.setLong(1,id);p.executeUpdate();}
                try(PreparedStatement p=c.prepareStatement("DELETE FROM rooms WHERE id=?")) {p.setLong(1,id);p.executeUpdate();}
                return OperationResult.sucesso("Sala removida com sucesso",null);
            } catch(Exception e) {e.printStackTrace();return OperationResult.erro("500","Erro interno do servidor");}
        }
    }
    private List<Map<String,Object>> agenda(Connection c,String token,long roomId,String date,List<String> slots,String status)throws Exception {
        List<Map<String,Object>> result=new ArrayList<>();String currentUser=null;try(PreparedStatement p=c.prepareStatement("SELECT user FROM users WHERE token=?")){p.setString(1,token);try(ResultSet r=p.executeQuery()){if(r.next())currentUser=r.getString(1);}}
        boolean isAdmin="200".equals(users.verificarAdmin(token));
        for(HorarioUtfpr.Aula a:HorarioUtfpr.aulasDoDia(slots,LocalDate.parse(date))){Map<String,Object> item=new LinkedHashMap<>();item.put("slot",a.codigo());item.put("start_time",a.inicio());item.put("end_time",a.fim());
            try(PreparedStatement p=c.prepareStatement("SELECT id,user FROM reservations WHERE room_id=? AND date=? AND start_time < ? AND end_time > ? LIMIT 1")){
                p.setLong(1,roomId);p.setString(2,date);p.setString(3,a.fim());p.setString(4,a.inicio());
                try(ResultSet r=p.executeQuery()){
                    boolean reserved=r.next();
                    if(reserved || !"active".equals(status)){
                        item.put("slot_status","indisponivel");
                        if(reserved){String owner=r.getString("user");item.put("user",owner);if(isAdmin||owner.equals(currentUser))item.put("reservation_id",String.valueOf(r.getLong("id")));}
                    } else item.put("slot_status","livre");
                }
            }
            result.add(item);
        }return result;
    }
    private boolean funcionamento(Map<String,String> room,String date,String start,String end){List<String> allowed=G.fromJson(room.get("slots"),LIST);return allowed!=null&&allowed.containsAll(HorarioUtfpr.codigosOcupados(date,start,end))&&!HorarioUtfpr.codigosOcupados(date,start,end).isEmpty();}
    private boolean ocupada(Connection c,long id,String date,String start,String end)throws SQLException{try(PreparedStatement p=c.prepareStatement("SELECT id FROM reservations WHERE room_id=? AND date=? AND start_time < ? AND end_time > ? LIMIT 1")){p.setLong(1,id);p.setString(2,date);p.setString(3,end);p.setString(4,start);try(ResultSet r=p.executeQuery()){return r.next();}}}
    private Map<String,Object> mapear(ResultSet r)throws SQLException{Map<String,Object> m=new LinkedHashMap<>();m.put("room_id",String.valueOf(r.getLong("id")));m.put("name",r.getString("name"));m.put("capacity",r.getString("capacity"));m.put("location",r.getString("location"));List<String> res=G.fromJson(r.getString("resources"),LIST);m.put("resources",res==null?List.of():res);m.put("room_status",r.getString("room_status"));List<String> sl=G.fromJson(r.getString("slots"),LIST);m.put("slots",sl==null?List.of():sl);return m;}
    private boolean validarDados(String n,String c,String l,List<String> r){
        return n!=null&&n.matches(NAME)&&c!=null&&c.matches(CAP)&&l!=null&&l.matches(LOC)
            &&r!=null&&r.stream().allMatch(x->x!=null&&!x.equals("0")&&x.matches("^[A-Za-z0-9 -]{1,30}$"));
    }
    private boolean id(String s){return s!=null&&s.matches("^[0-9]{1,10}$");}private boolean notEmpty(String s){return s!=null&&!s.isEmpty();}
    private OperationResult erroAcesso(String s){if("401".equals(s))return OperationResult.erro("401","Token invalido ou expirado");if("403".equals(s))return OperationResult.erro("403","Permissao insuficiente");return OperationResult.erro("500","Erro interno do servidor");}
    private Map<String,Object> map(Object... a){Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i<a.length;i+=2)m.put((String)a[i],a[i+1]);return m;}
}

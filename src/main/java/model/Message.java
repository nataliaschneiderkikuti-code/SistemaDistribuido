package model;

import java.util.List;
import java.util.Map;

public class Message {
    private String op;
    private String user;
    private String email;
    private String password;
    private String token;
    private String status;
    private String message;
    private String role;
    private String created_at;
    private String target_user;
    private String room_id;
    private String name;
    private String capacity;
    private String location;
    private String room_status;
    private String count;
    private List<String> resources;
    private List<Map<String, Object>> users;
    private List<Map<String, Object>> rooms;

    public Message() {}
    public Message(String op) { this.op = op; }

    public String getOp() { return op; }
    public void setOp(String op) { this.op = op; }
    public String getUser() { return user; }
    public void setUser(String user) { this.user = user; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getCreatedAt() { return created_at; }
    public void setCreatedAt(String created_at) { this.created_at = created_at; }
    public String getTargetUser() { return target_user; }
    public void setTargetUser(String target_user) { this.target_user = target_user; }
    public String getRoomId() { return room_id; }
    public void setRoomId(String room_id) { this.room_id = room_id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCapacity() { return capacity; }
    public void setCapacity(String capacity) { this.capacity = capacity; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getRoomStatus() { return room_status; }
    public void setRoomStatus(String room_status) { this.room_status = room_status; }
    public String getCount() { return count; }
    public void setCount(String count) { this.count = count; }
    public List<String> getResources() { return resources; }
    public void setResources(List<String> resources) { this.resources = resources; }
    public List<Map<String, Object>> getUsers() { return users; }
    public void setUsers(List<Map<String, Object>> users) { this.users = users; }
    public List<Map<String, Object>> getRooms() { return rooms; }
    public void setRooms(List<Map<String, Object>> rooms) { this.rooms = rooms; }
}

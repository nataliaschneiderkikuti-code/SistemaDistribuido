package service;

import java.util.Map;

public class OperationResult {
    private final String status;
    private final String message;
    private final Map<String, Object> data;

    public OperationResult(String status, String message, Map<String, Object> data) {
        this.status = status;
        this.message = message;
        this.data = data;
    }

    public static OperationResult sucesso(String message, Map<String, Object> data) {
        return new OperationResult("200", message, data);
    }

    public static OperationResult criado(String message, Map<String, Object> data) {
        return new OperationResult("201", message, data);
    }

    public static OperationResult erro(String status, String message) {
        return new OperationResult(status, message, null);
    }

    public String getStatus() { return status; }
    public String getMessage() { return message; }
    public Map<String, Object> getData() { return data; }
}

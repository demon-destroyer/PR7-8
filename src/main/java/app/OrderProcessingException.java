package app;

import java.util.Map;

public class OrderProcessingException extends Exception {
    private final String errorCode;
    private final Map<String, Object> contextData;

    public OrderProcessingException(String message, String errorCode, Map<String, Object> contextData) {
        super(message);
        this.errorCode = errorCode;
        this.contextData = contextData;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Map<String, Object> getContextData() {
        return contextData;
    }
}

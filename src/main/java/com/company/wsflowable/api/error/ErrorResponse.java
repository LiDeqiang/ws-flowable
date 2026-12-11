package com.company.wsflowable.api.error;

/**
 * 统一错误响应体，字段与 contracts/openapi.yaml 的 ErrorResponse 严格一致。
 */
public class ErrorResponse {

    /** 机器可读错误码，如 ACTION_NOT_SUPPORTED。 */
    private final String code;

    /** 中文可读错误提示。 */
    private final String message;

    /** 链路追踪 id，便于与日志关联。 */
    private final String traceId;

    public ErrorResponse(String code, String message, String traceId) {
        this.code = code;
        this.message = message;
        this.traceId = traceId;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public String getTraceId() {
        return traceId;
    }
}

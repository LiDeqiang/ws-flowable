package com.company.wsflowable.api.error;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * 全局异常处理器：把领域异常翻译为契约规定的 {@link ErrorResponse}。
 * 引擎异常的翻译边界在 workflow 包的 FlowableExceptionTranslator，本类不依赖引擎类型。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String TRACE_ID_KEY = "traceId";

    /**
     * 业务异常按其错误码直接翻译。
     *
     * @param ex 业务异常
     * @return 标准错误响应
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
        return build(ex.getErrorCode(), ex.getMessage());
    }

    /**
     * Bean 校验失败汇总为中文提示。
     *
     * @param ex 校验异常
     * @return 400 错误响应
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("；"));
        return build(ErrorCode.VALIDATION_FAILED, "请求参数校验失败：" + detail);
    }

    /**
     * 请求体缺失或无法解析翻译为 400。
     *
     * @param ex 消息不可读异常
     * @return 400 错误响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return build(ErrorCode.VALIDATION_FAILED, "请求体缺失或格式非法");
    }

    /**
     * 未归类异常兜底为 500，避免堆栈泄漏到响应体。
     *
     * @param ex 任意未处理异常
     * @return 500 错误响应
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        return build(ErrorCode.INTERNAL_ERROR, "服务内部错误，请联系平台管理员");
    }

    private ResponseEntity<ErrorResponse> build(ErrorCode errorCode, String message) {
        ErrorResponse body = new ErrorResponse(
                errorCode.getCode(), message, MDC.get(TRACE_ID_KEY));
        return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
    }

    private String formatFieldError(FieldError fieldError) {
        return fieldError.getField() + " " + fieldError.getDefaultMessage();
    }

    /**
     * 供过滤器等非控制器组件写入链路 id。
     *
     * @param traceId 链路 id
     */
    public static void putTraceId(String traceId) {
        MDC.put(TRACE_ID_KEY, traceId);
    }
}

package com.company.wsflowable.domain.exception;

import org.springframework.http.HttpStatus;

/**
 * 平台标准错误码与 HTTP 状态映射。错误码为稳定契约，禁止随意改名。
 * 放在 domain 层使 workflow 等内层抛错时不反向依赖 api 适配层。
 */
public enum ErrorCode {

    /** 接入方认证失败或已停用。 */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED"),
    /** 越权访问其他接入方数据或无办理权限。 */
    FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN"),
    /** 资源不存在。 */
    NOT_FOUND(HttpStatus.NOT_FOUND, "NOT_FOUND"),
    /** 并发冲突，如任务已被他人处理。 */
    CONFLICT(HttpStatus.CONFLICT, "CONFLICT"),
    /** 请求语义不被支持，如节点未启用该操作、前置条件不满足。 */
    ACTION_NOT_SUPPORTED(HttpStatus.UNPROCESSABLE_ENTITY, "ACTION_NOT_SUPPORTED"),
    /** 请求参数或路由数据非法。 */
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED"),
    /** 未归类的服务端异常。 */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");

    private final HttpStatus httpStatus;
    private final String code;

    ErrorCode(HttpStatus httpStatus, String code) {
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return code;
    }
}

package com.company.wsflowable.config.security;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;

/**
 * 接入方上下文访问器：认证过滤器写入请求属性，业务层经此读取。
 */
public final class ConsumerContextHolder {

    private static final String ATTRIBUTE = ConsumerContextHolder.class.getName() + ".CONTEXT";

    private ConsumerContextHolder() {
    }

    /**
     * 由认证过滤器写入当前请求的接入方上下文。
     *
     * @param request 当前请求
     * @param context 接入方上下文
     */
    public static void set(HttpServletRequest request, ConsumerContext context) {
        request.setAttribute(ATTRIBUTE, context);
    }

    /**
     * 读取当前接入方上下文；未认证场景直接拒绝，防止绕过过滤器编码。
     *
     * @return 当前接入方上下文
     */
    public static ConsumerContext current() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "缺少接入方认证上下文");
        }
        Object context = attributes.getRequest().getAttribute(ATTRIBUTE);
        if (!(context instanceof ConsumerContext)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请求未通过接入方认证");
        }
        return (ConsumerContext) context;
    }
}

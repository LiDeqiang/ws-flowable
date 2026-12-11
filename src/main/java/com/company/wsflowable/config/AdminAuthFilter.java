package com.company.wsflowable.config;

import com.company.wsflowable.api.error.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 管理端 Bearer 令牌认证过滤器，仅拦截 /admin/**。
 *
 * <p>无 Authorization 头返回 401；携带了非 Bearer 方案返回 403；令牌不匹配返回 401。
 * 令牌经环境变量 {@code PWF_ADMIN_TOKEN} 注入，不写入任何库表。</p>
 */
@Component
@Order(0)
public class AdminAuthFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final String adminToken;
    private final ObjectMapper objectMapper;

    public AdminAuthFilter(@Value("${wsflowable.security.admin-token}") String adminToken,
                           ObjectMapper objectMapper) {
        this.adminToken = adminToken;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/admin");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || authorization.trim().isEmpty()) {
            reject(response, HttpStatus.UNAUTHORIZED, "缺少管理端令牌");
            return;
        }
        if (!authorization.startsWith(BEARER_PREFIX)) {
            reject(response, HttpStatus.FORBIDDEN, "不支持的认证方案");
            return;
        }
        String presented = authorization.substring(BEARER_PREFIX.length());
        if (!constantTimeEquals(adminToken, presented)) {
            reject(response, HttpStatus.UNAUTHORIZED, "管理端令牌无效");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean constantTimeEquals(String expected, String actual) {
        byte[] a = expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = actual.getBytes(StandardCharsets.UTF_8);
        if (a.length != b.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length; i++) {
            diff |= a[i] ^ b[i];
        }
        return diff == 0;
    }

    private void reject(HttpServletResponse response, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                new ErrorResponse(status.name(), message, MDC.get("traceId"))));
    }
}

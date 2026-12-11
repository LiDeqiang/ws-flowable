package com.company.wsflowable.config;

import com.company.wsflowable.api.error.ErrorResponse;
import com.company.wsflowable.config.crypto.SecretCipher;
import com.company.wsflowable.config.security.CachedBodyHttpServletRequest;
import com.company.wsflowable.config.security.ConsumerContext;
import com.company.wsflowable.config.security.ConsumerContextHolder;
import com.company.wsflowable.config.security.HmacSignatureVerifier;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.consumer.ConsumerStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

/**
 * 接入方 HMAC 认证过滤器。
 *
 * <p>校验 X-Consumer-Key / X-Timestamp / X-Signature 三个请求头，时间戳超出
 * 配置容差、凭证不存在或已停用、签名不匹配一律返回 401；通过后写入
 * {@link ConsumerContext} 与 MDC 关联字段。管理端路径由 {@link AdminAuthFilter}
 * 负责，本过滤器直接放行。</p>
 */
@Component
@Order(1)
public class ConsumerAuthFilter extends OncePerRequestFilter {

    public static final String HEADER_CONSUMER_KEY = "X-Consumer-Key";
    public static final String HEADER_TIMESTAMP = "X-Timestamp";
    public static final String HEADER_SIGNATURE = "X-Signature";

    private final ConsumerRepository consumerRepository;
    private final SecretCipher secretCipher;
    private final HmacSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;
    private final long toleranceSeconds;

    public ConsumerAuthFilter(ConsumerRepository consumerRepository,
                              SecretCipher secretCipher,
                              HmacSignatureVerifier signatureVerifier,
                              ObjectMapper objectMapper,
                              @Value("${wsflowable.security.signature-tolerance-seconds:300}") long toleranceSeconds) {
        this.consumerRepository = consumerRepository;
        this.secretCipher = secretCipher;
        this.signatureVerifier = signatureVerifier;
        this.objectMapper = objectMapper;
        this.toleranceSeconds = toleranceSeconds;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/admin")
                || path.startsWith("/actuator")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        CachedBodyHttpServletRequest wrapped = new CachedBodyHttpServletRequest(request);
        String consumerKey = request.getHeader(HEADER_CONSUMER_KEY);
        String timestamp = request.getHeader(HEADER_TIMESTAMP);
        String signature = request.getHeader(HEADER_SIGNATURE);

        if (isBlank(consumerKey) || isBlank(timestamp) || isBlank(signature)
                || !timestampWithinTolerance(timestamp)) {
            reject(response, "接入方认证信息缺失或请求时间戳超出容差");
            return;
        }

        Optional<ConsumerEntity> consumerOpt = consumerRepository.findByConsumerKey(consumerKey);
        if (!consumerOpt.isPresent()
                || ConsumerStatus.DISABLED == consumerOpt.get().getStatus()) {
            reject(response, "接入方凭证无效或已停用");
            return;
        }

        ConsumerEntity consumer = consumerOpt.get();
        byte[] body = wrapped.getCachedBody();
        String expected = signatureVerifier.sign(
                secretCipher.decrypt(consumer.getSecretCipher()),
                timestamp, request.getMethod(), request.getRequestURI(), body);
        if (!signatureVerifier.matches(expected, signature)) {
            reject(response, "请求签名校验失败");
            return;
        }

        ConsumerContextHolder.set(request, new ConsumerContext(consumer.getId(), consumerKey));
        MDC.put("consumerKey", consumerKey);
        try {
            filterChain.doFilter(wrapped, response);
        } finally {
            MDC.remove("consumerKey");
        }
    }

    private boolean timestampWithinTolerance(String timestamp) {
        try {
            long requestTime = Long.parseLong(timestamp);
            long now = Instant.now().getEpochSecond();
            return Math.abs(now - requestTime) <= toleranceSeconds;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                new ErrorResponse("UNAUTHORIZED", message, MDC.get("traceId"))));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

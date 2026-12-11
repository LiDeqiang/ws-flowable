package com.company.wsflowable.identity;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 基于网关传播头的身份提供方适配器。
 *
 * <p>网关完成统一认证后透传 {@code X-User-Id} 与 {@code X-User-Groups}
 * （多个组以逗号分隔）；平台信任边界止于内网网关，禁止外部流量绕过网关直连。</p>
 */
@Component
public class GatewayHeaderIdentityProvider implements IdentityProvider {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_GROUPS = "X-User-Groups";

    @Override
    public String currentUserId() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : request.getHeader(HEADER_USER_ID);
    }

    @Override
    public Set<String> currentGroupIds() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return Collections.emptySet();
        }
        String groups = request.getHeader(HEADER_USER_GROUPS);
        if (groups == null || groups.trim().isEmpty()) {
            return Collections.emptySet();
        }
        return Arrays.stream(groups.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(HashSet::new));
    }

    @Override
    public boolean userExists(String userId) {
        // 首版由网关保证传播身份的有效性；目录存活校验接口待统一身份目录 SDK 就绪后接入
        return userId != null && !userId.trim().isEmpty();
    }

    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }
}

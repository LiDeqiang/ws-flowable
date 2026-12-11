package com.company.wsflowable.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理端认证过滤器测试（T011b）：无令牌 401、非 Bearer 方案 403、
 * 错误令牌 401、正确令牌通过过滤器（当前无控制器，穿过过滤器后为 404）。
 * 对 /admin/** 全部路径生效，此处以 consumers 端点为代表。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void missingTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(post("/admin/consumers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void nonBearerSchemeIsRejectedWith403() throws Exception {
        mockMvc.perform(post("/admin/consumers")
                        .header(HttpHeaders.AUTHORIZATION, "Basic abc"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void wrongBearerTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(post("/admin/consumers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer wrong-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void correctBearerTokenPassesFilter() throws Exception {
        // 过滤器放行后到达注册控制器；缺少请求体触发校验错误（400），证明认证已通过
        mockMvc.perform(post("/admin/consumers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-admin-token"))
                .andExpect(status().isBadRequest());
    }
}

package com.company.wsflowable.integration;

import com.company.wsflowable.notify.ConsumerCallbackClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flowable.engine.RepositoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 发起流程集成测试（T020）：正常发起、幂等重复、签名失败、非法路由、跨租户隔离。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StartInstanceIntegrationTest extends HmacTestSupport {

    private static final String URI = "/process-instances";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RepositoryService repositoryService;

    @MockBean
    private ConsumerCallbackClient callbackClient;

    private String deploymentId;
    private TestConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = prepareConsumer("ck-it-start");
        // 定义按接入方租户部署，与发起时透传的 tenantId 匹配
        deploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/sample-approval.bpmn20.xml")
                .tenantId(consumer.consumerKey)
                .deploy().getId();
        doNothing().when(callbackClient).validateBizNo(any(), any());
    }

    @AfterEach
    void tearDown() {
        repositoryService.deleteDeployment(deploymentId, true);
        // 同一 H2 上下文跨方法复用，清理平台表避免唯一键污染
        consumerRepository.deleteAll();
    }

    private byte[] startBody(String bizNo, Map<String, Object> routeVariables) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("processDefKey", "sample-approval");
        request.put("bizNo", bizNo);
        request.put("routeVariables", routeVariables);
        return objectMapper.writeValueAsBytes(request);
    }

    @Test
    void validStartCreatesInstance() throws Exception {
        byte[] body = startBody("BIZ-2001", singletonMap("amount", 500));
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder =
                post(URI).contentType(MediaType.APPLICATION_JSON).content(body);
        sign(builder, consumer, "POST", URI, body);

        mockMvc.perform(builder)
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Idempotent-Hit", "false"))
                .andExpect(jsonPath("$.instanceId").isNotEmpty())
                .andExpect(jsonPath("$.bizNo").value("BIZ-2001"))
                .andExpect(jsonPath("$.status").value("RUNNING"));
    }

    @Test
    void duplicateBizNoReturnsSameInstance() throws Exception {
        byte[] body = startBody("BIZ-2002", singletonMap("amount", 500));
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder first =
                post(URI).contentType(MediaType.APPLICATION_JSON).content(body);
        sign(first, consumer, "POST", URI, body);
        mockMvc.perform(first).andExpect(status().isCreated());

        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder second =
                post(URI).contentType(MediaType.APPLICATION_JSON).content(body);
        sign(second, consumer, "POST", URI, body);
        mockMvc.perform(second)
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Idempotent-Hit", "true"));
    }

    @Test
    void invalidSignatureIsRejected() throws Exception {
        byte[] body = startBody("BIZ-2003", singletonMap("amount", 1));
        mockMvc.perform(post(URI).contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("X-Consumer-Key", consumer.consumerKey)
                        .header("X-Timestamp", String.valueOf(System.currentTimeMillis() / 1000))
                        .header("X-Signature", "deadbeef"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void undeclaredRouteVariableIsRejected() throws Exception {
        byte[] body = startBody("BIZ-2004", singletonMap("notAllowed", 1));
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder =
                post(URI).contentType(MediaType.APPLICATION_JSON).content(body);
        sign(builder, consumer, "POST", URI, body);
        mockMvc.perform(builder).andExpect(status().isBadRequest());
    }

    @Test
    void crossTenantQueryIsForbidden() throws Exception {
        byte[] body = startBody("BIZ-2005", singletonMap("amount", 1));
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder start =
                post(URI).contentType(MediaType.APPLICATION_JSON).content(body);
        sign(start, consumer, "POST", URI, body);
        mockMvc.perform(start).andExpect(status().isCreated());

        TestConsumer other = prepareConsumer("ck-it-other");
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder query =
                get(URI + "/by-biz/BIZ-2005");
        sign(query, other, "GET", URI + "/by-biz/BIZ-2005", new byte[0]);
        mockMvc.perform(query).andExpect(status().isNotFound());
    }

    private Map<String, Object> singletonMap(String key, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put(key, value);
        return map;
    }
}

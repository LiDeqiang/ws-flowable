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
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 定义治理集成测试（T053a/T050）：部署、错误资源原子失败、停用阻断新发起、列表查询。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DefinitionGovernanceIntegrationTest extends HmacTestSupport {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private RepositoryService repositoryService;

    @MockBean
    private ConsumerCallbackClient callbackClient;

    @Autowired
    private com.company.wsflowable.domain.outbox.EventOutboxRepository outboxRepository;

    @Autowired
    private com.company.wsflowable.domain.defstate.ProcessDefStateRepository defStateRepository;

    private TestConsumer consumer;
    private String deploymentId;

    @BeforeEach
    void setUp() {
        consumer = prepareConsumer("ck-it-def");
        doNothing().when(callbackClient).validateBizNo(any(), any());
    }

    @AfterEach
    void tearDown() {
        if (deploymentId != null) {
            repositoryService.deleteDeployment(deploymentId, true);
        }
        outboxRepository.deleteAll();
        defStateRepository.deleteAll();
        consumerRepository.deleteAll();
    }

    @Test
    void deployListDisableThenStartRejected() throws Exception {
        // 管理员部署合法 BPMN
        MockMultipartFile bpmn = new MockMultipartFile("resource", "sample-approval.bpmn20.xml",
                MediaType.APPLICATION_XML_VALUE,
                new ClassPathResource("processes/sample-approval.bpmn20.xml").getInputStream());
        String deployResponse = mockMvc.perform(multipart("/admin/process-definitions")
                        .file(bpmn)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-admin-token"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.processDefKey").value("sample-approval"))
                .andExpect(jsonPath("$.version").isNumber())
                .andReturn().getResponse().getContentAsString();
        deploymentId = objectMapper.readTree(deployResponse).get("deploymentId").asText();

        // 列表能查到且默认启用
        mockMvc.perform(get("/admin/process-definitions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // 公共定义 + 默认租户回退：接入方可以发起
        String firstInstance = startInstance("BIZ-7001");
        org.junit.jupiter.api.Assertions.assertNotNull(firstInstance);

        // 停用定义
        Map<String, String> disableBody = new HashMap<>();
        disableBody.put("operatorId", "admin-1");
        mockMvc.perform(post("/admin/process-definitions/sample-approval/disable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(disableBody)))
                .andExpect(status().isOk());

        // 停用后新发起被拒（422）
        mockMvc.perform(signedStart("BIZ-7002"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void invalidBpmnDeploymentFailsAtomically() throws Exception {
        long before = repositoryService.createDeploymentQuery().count();
        MockMultipartFile broken = new MockMultipartFile("resource", "broken.bpmn20.xml",
                MediaType.APPLICATION_XML_VALUE, "<definitions><broken></definitions>".getBytes());
        mockMvc.perform(multipart("/admin/process-definitions")
                        .file(broken)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-admin-token"))
                .andExpect(status().is4xxClientError());
        long after = repositoryService.createDeploymentQuery().count();
        org.junit.jupiter.api.Assertions.assertEquals(before, after, "错误部署不得留下半成品");
    }

    private String startInstance(String bizNo) throws Exception {
        String response = mockMvc.perform(signedStart(bizNo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("instanceId").asText();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder signedStart(
            String bizNo) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("processDefKey", "sample-approval");
        request.put("bizNo", bizNo);
        Map<String, Object> route = new HashMap<>();
        route.put("amount", 100);
        request.put("routeVariables", route);
        byte[] body = objectMapper.writeValueAsBytes(request);
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder start =
                post("/process-instances").contentType(MediaType.APPLICATION_JSON).content(body);
        sign(start, consumer, "POST", "/process-instances", body);
        return start;
    }
}

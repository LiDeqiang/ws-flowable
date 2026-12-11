package com.company.wsflowable.integration;

import com.company.wsflowable.notify.ConsumerCallbackClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计检索集成测试（T038a，FR-022/023）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditQueryIntegrationTest extends HmacTestSupport {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private RepositoryService repositoryService;
    @Autowired
    private TaskService taskService;

    @MockBean
    private ConsumerCallbackClient callbackClient;

    private String deploymentId;
    private TestConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = prepareConsumer("ck-it-audit");
        deploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/multi-approval.bpmn20.xml")
                .tenantId(consumer.consumerKey)
                .deploy().getId();
        doNothing().when(callbackClient).validateBizNo(any(), any());
    }

    @AfterEach
    void tearDown() {
        repositoryService.deleteDeployment(deploymentId, true);
        consumerRepository.deleteAll();
    }

    @Test
    void auditTrailIsQueryableByThreeDimensionsAndDeniedAcrossTenant() throws Exception {
        String instanceId = startInstance("BIZ-5001");
        Task task = taskService.createTaskQuery().processInstanceId(instanceId).singleResult();
        approve(task.getId());

        // 按操作人检索
        mockMvc.perform(signedGet("/audit-logs?operatorId=u100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items[0].action").value("APPROVE"));

        // 按业务单据标识检索
        mockMvc.perform(signedGet("/audit-logs?bizNo=BIZ-5001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // 按实例 id 检索
        mockMvc.perform(signedGet("/audit-logs?instanceId=" + instanceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].instanceId").value(instanceId));

        // 跨接入方检索不到数据（租户隔离）
        TestConsumer other = prepareConsumer("ck-it-audit-other");
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder cross =
                get("/audit-logs?bizNo=BIZ-5001");
        sign(cross, other, "GET", "/audit-logs", new byte[0]);
        mockMvc.perform(cross)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    private void approve(String taskId) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("action", "APPROVE");
        body.put("operatorId", "u100");
        body.put("comment", "同意");
        byte[] json = objectMapper.writeValueAsBytes(body);
        String uri = "/tasks/" + taskId + "/actions";
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder =
                post(uri).contentType(MediaType.APPLICATION_JSON)
                        .header("X-User-Id", "u100").header("X-User-Groups", "manager")
                        .content(json);
        sign(builder, consumer, "POST", uri, json);
        mockMvc.perform(builder).andExpect(status().isOk());
    }

    private String startInstance(String bizNo) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("processDefKey", "multi-approval");
        request.put("bizNo", bizNo);
        Map<String, Object> route = new HashMap<>();
        route.put("amount", 100);
        request.put("routeVariables", route);
        byte[] body = objectMapper.writeValueAsBytes(request);
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder start =
                post("/process-instances").contentType(MediaType.APPLICATION_JSON).content(body);
        sign(start, consumer, "POST", "/process-instances", body);
        String response = mockMvc.perform(start).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("instanceId").asText();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder signedGet(
            String uriWithQuery) {
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder = get(uriWithQuery);
        // 过滤器签名只覆盖请求路径（不含查询串），签名 URI 须与其一致
        String pathOnly = uriWithQuery.contains("?")
                ? uriWithQuery.substring(0, uriWithQuery.indexOf('?'))
                : uriWithQuery;
        sign(builder, consumer, "GET", pathOnly, new byte[0]);
        return builder;
    }
}

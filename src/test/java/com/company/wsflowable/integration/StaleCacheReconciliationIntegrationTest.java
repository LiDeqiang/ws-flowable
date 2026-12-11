package com.company.wsflowable.integration;

import com.company.wsflowable.notify.ConsumerCallbackClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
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
 * 缓存纠偏集成测试（T042a，FR-010a/SC-008）。
 *
 * <p>模拟接入方本地缓存陈旧（漏收事件）：平台查询始终是权威数据源，重新调用
 * GET /tasks 即可得到与引擎一致的结果，平台逻辑不依赖任何接入方侧缓存。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaleCacheReconciliationIntegrationTest extends HmacTestSupport {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private RepositoryService repositoryService;
    @Autowired
    private RuntimeService runtimeService;
    @Autowired
    private TaskService taskService;

    @MockBean
    private ConsumerCallbackClient callbackClient;

    private String deploymentId;
    private TestConsumer consumer;

    @BeforeEach
    void setUp() {
        // 共享 H2 上下文可能残留其他测试的运行中实例，先全部清理保证待办计数可预测
        runtimeService.createProcessInstanceQuery().list()
                .forEach(instance -> runtimeService.deleteProcessInstance(instance.getId(), "测试清理"));
        consumer = prepareConsumer("ck-it-cache");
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
    void repeatedQueriesReflectEngineTruthAfterExternalStateChange() throws Exception {
        String instanceId = startInstance("BIZ-6001");

        // 第一次查询：当前节点有一个待办
        String firstResponse = queryTasks();
        org.springframework.test.web.servlet.MvcResult first = mockMvc.perform(signedGetTasks())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andReturn();
        assertEqualsJson(first.getResponse().getContentAsString(), firstResponse);

        // 模拟接入方缓存陈旧：引擎侧任务已被办理，接入方未收到事件
        Task task = taskService.createTaskQuery().processInstanceId(instanceId).singleResult();
        taskService.complete(task.getId());

        // 重新查询立即与引擎权威状态一致：首节点经理组待办消失，复审任务属总监组
        mockMvc.perform(signedGetTasks())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(signedGetTasks("director"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].activityName").value("复审"));
    }

    private void assertEqualsJson(String a, String b) {
        org.junit.jupiter.api.Assertions.assertEquals(a, b);
    }

    private String queryTasks() throws Exception {
        return mockMvc.perform(signedGetTasks())
                .andReturn().getResponse().getContentAsString();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder signedGetTasks() {
        return signedGetTasks("manager");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder signedGetTasks(String group) {
        String uri = "/tasks?status=TODO&userId=u100&groupId=" + group;
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder = get(uri);
        sign(builder, consumer, "GET", "/tasks", new byte[0]);
        return builder;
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
}

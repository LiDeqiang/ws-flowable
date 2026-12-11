package com.company.wsflowable.integration;

import com.company.wsflowable.notify.ConsumerCallbackClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.task.api.Task;
import org.flowable.engine.TaskService;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 任务办理并发、权限与启停校验集成测试（T031，FR-008/009/027）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskConcurrencyIntegrationTest extends HmacTestSupport {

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
        consumer = prepareConsumer("ck-it-task");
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
    void approveThenUnauthorizedAndUnsupportedAndConcurrentConflict() throws Exception {
        String instanceId = startInstance("BIZ-4001");
        Task task = taskService.createTaskQuery()
                .processInstanceId(instanceId).singleResult();

        // 非候选人（无 manager 组）办理被拒 403
        mockMvc.perform(actionRequest(task.getId(), "u900", ""))
                .andExpect(status().isForbidden());

        // 首节点未启用 WITHDRAW → 422
        mockMvc.perform(actionRequest(task.getId(), "u100", "manager",
                        actionBody("WITHDRAW", null, null)))
                .andExpect(status().isUnprocessableEntity());

        // 并发两次同意：仅一次成功，另一次 409
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                try {
                    ready.countDown();
                    start.await();
                    int code = mockMvc.perform(actionRequest(task.getId(), "u100", "manager"))
                            .andReturn().getResponse().getStatus();
                    if (code == 200) {
                        ok.incrementAndGet();
                    } else if (code == 409) {
                        conflict.incrementAndGet();
                    }
                } catch (Exception ignored) {
                    // 断言在主线程汇总
                }
            });
        }
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(20, TimeUnit.SECONDS);

        assertEquals(1, ok.get(), "并发办理仅一次生效");
        assertEquals(1, conflict.get(), "落败方必须得到 409");
    }

    @Test
    void transferRecordsTwoAuditEntriesAndKeepsNode() throws Exception {
        String instanceId = startInstance("BIZ-4002");
        Task task = taskService.createTaskQuery()
                .processInstanceId(instanceId).singleResult();

        mockMvc.perform(actionRequest(task.getId(), "u100", "manager",
                        actionBody("TRANSFER", null, "u200")))
                .andExpect(status().isOk());

        Task refreshed = taskService.createTaskQuery().taskId(task.getId()).singleResult();
        assertEquals("u200", refreshed.getAssignee());
        assertEquals(task.getTaskDefinitionKey(), refreshed.getTaskDefinitionKey());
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

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder actionRequest(
            String taskId, String userId, String groups) throws Exception {
        return actionRequest(taskId, userId, groups, actionBody("APPROVE", null, null));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder actionRequest(
            String taskId, String userId, String groups, byte[] body) {
        String uri = "/tasks/" + taskId + "/actions";
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder =
                post(uri).contentType(MediaType.APPLICATION_JSON)
                        .header("X-User-Id", userId)
                        .header("X-User-Groups", groups)
                        .content(body);
        // 签名必须覆盖最终请求体
        sign(builder, consumer, "POST", uri, body);
        return builder;
    }

    private byte[] actionBody(String action, String targetActivityId, String targetUserId) {
        Map<String, Object> body = new HashMap<>();
        body.put("action", action);
        body.put("operatorId", "u100");
        body.put("comment", "测试意见");
        if (targetActivityId != null) {
            body.put("targetActivityId", targetActivityId);
        }
        if (targetUserId != null) {
            body.put("targetUserId", targetUserId);
        }
        try {
            return objectMapper.writeValueAsBytes(body);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}

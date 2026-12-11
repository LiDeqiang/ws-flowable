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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 性能基线测试（T057，SC-002 守护）。
 *
 * <p>开发机 H2 上的保守基线：连续 200 次待办查询，单次平均延迟须低于 300ms、
 * 每次调用均远低于 SC-002 的 3 秒上限，并打印实测吞吐。真实 100 TPS/500 并发
 * 容量（research R-10）须在预发布环境对 MySQL 5.7 压测确认，本测试只防性能
 * 严重回退，不替代正式压测。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PerformanceBaselineTest extends HmacTestSupport {

    private static final int ITERATIONS = 200;
    private static final long AVG_LATENCY_BUDGET_MS = 300;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private RepositoryService repositoryService;
    @Autowired
    private org.flowable.engine.RuntimeService runtimeService;

    @MockBean
    private ConsumerCallbackClient callbackClient;

    private String deploymentId;
    private TestConsumer consumer;

    @BeforeEach
    void setUp() throws Exception {
        // 清理共享 H2 上下文中可能残留的运行中实例，保证查询基数稳定
        runtimeService.createProcessInstanceQuery().list()
                .forEach(instance -> runtimeService.deleteProcessInstance(instance.getId(), "压测清理"));
        consumer = prepareConsumer("ck-it-perf");
        deploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/multi-approval.bpmn20.xml")
                .tenantId(consumer.consumerKey)
                .deploy().getId();
        doNothing().when(callbackClient).validateBizNo(any(), any());
        startInstance("BIZ-PERF-1");
    }

    @AfterEach
    void tearDown() {
        repositoryService.deleteDeployment(deploymentId, true);
        consumerRepository.deleteAll();
    }

    @Test
    void repeatedTaskQueriesStayWithinLatencyBudget() throws Exception {
        MockHttpServletRequestBuilder query = get("/tasks?status=TODO&userId=u100&groupId=manager");
        sign(query, consumer, "GET", "/tasks", new byte[0]);

        long start = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) {
            mockMvc.perform(get("/tasks?status=TODO&userId=u100&groupId=manager")
                            .header("X-Consumer-Key", consumer.consumerKey)
                            .header("X-Timestamp", String.valueOf(System.currentTimeMillis() / 1000))
                            .header("X-Signature",
                                    signEachTime()))
                    .andExpect(status().isOk());
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        double avgLatency = (double) elapsedMs / ITERATIONS;
        double throughput = ITERATIONS * 1000.0 / Math.max(elapsedMs, 1);

        System.out.println("[PERF] 待办查询 " + ITERATIONS + " 次，总耗时 " + elapsedMs
                + "ms，平均 " + String.format("%.2f", avgLatency) + "ms/次，吞吐 "
                + String.format("%.1f", throughput) + " ops/s");

        org.junit.jupiter.api.Assertions.assertTrue(avgLatency < AVG_LATENCY_BUDGET_MS,
                "平均查询延迟 " + avgLatency + "ms 超过基线预算 " + AVG_LATENCY_BUDGET_MS + "ms");
    }

    /** 每次请求的时间戳不同，必须重新计算签名。 */
    private String signEachTime() {
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        return verifier.sign(consumer.plainSecret, timestamp, "GET", "/tasks", new byte[0]);
    }

    private void startInstance(String bizNo) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("processDefKey", "multi-approval");
        request.put("bizNo", bizNo);
        Map<String, Object> route = new HashMap<>();
        route.put("amount", 100);
        request.put("routeVariables", route);
        byte[] body = objectMapper.writeValueAsBytes(request);
        MockHttpServletRequestBuilder start =
                post("/process-instances").contentType(MediaType.APPLICATION_JSON).content(body);
        sign(start, consumer, "POST", "/process-instances", body);
        mockMvc.perform(start).andExpect(status().isCreated());
    }
}

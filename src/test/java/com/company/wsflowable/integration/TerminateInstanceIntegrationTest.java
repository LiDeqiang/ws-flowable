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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接入方终止实例集成测试（T027a，FR-024）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TerminateInstanceIntegrationTest extends HmacTestSupport {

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
        consumer = prepareConsumer("ck-it-term");
        deploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/sample-approval.bpmn20.xml")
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
    void ownerCanTerminateAndCrossTenantCannot() throws Exception {
        String instanceId = startInstance("BIZ-3001");

        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder terminate =
                post("/process-instances/" + instanceId + "/termination");
        sign(terminate, consumer, "POST",
                "/process-instances/" + instanceId + "/termination", new byte[0]);
        mockMvc.perform(terminate)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TERMINATED"));

        TestConsumer other = prepareConsumer("ck-it-term-other");
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder cross =
                post("/process-instances/" + instanceId + "/termination");
        sign(cross, other, "POST",
                "/process-instances/" + instanceId + "/termination", new byte[0]);
        mockMvc.perform(cross).andExpect(status().isForbidden());
    }

    private String startInstance(String bizNo) throws Exception {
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

        String response = mockMvc.perform(start)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("instanceId").asText();
    }
}

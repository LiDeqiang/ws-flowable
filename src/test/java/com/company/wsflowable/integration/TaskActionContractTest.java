package com.company.wsflowable.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 任务端点契约测试（T028）。
 */
@SpringBootTest
@ActiveProfiles("test")
class TaskActionContractTest extends ContractTestBase {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void taskEndpointsMatchContract() throws Exception {
        Set<String> contracted = contractedEndpoints();
        Set<String> actual = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getMethodsCondition().getMethods().stream()
                        .map(method -> method.name() + " "
                                + info.getPatternValues().iterator().next()))
                .filter(endpoint -> endpoint.contains("/tasks") || endpoint.contains("/audit-logs"))
                .collect(Collectors.toSet());

        assertTrue(actual.contains("GET /tasks"));
        assertTrue(actual.contains("GET /tasks/{taskId}/reject-targets"));
        assertTrue(actual.contains("POST /tasks/{taskId}/actions"));
        assertTrue(actual.contains("GET /audit-logs"));
        for (String endpoint : actual) {
            assertTrue(contracted.contains(endpoint), "实现了契约未声明的端点：" + endpoint);
        }
    }
}

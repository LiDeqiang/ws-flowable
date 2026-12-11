package com.company.wsflowable.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流程实例端点契约测试（T018）：实际注册的 MVC 映射必须是 openapi.yaml 声明端点的子集。
 */
@SpringBootTest
@ActiveProfiles("test")
class ProcessInstanceContractTest extends ContractTestBase {

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void instanceEndpointsMatchContract() throws Exception {
        Set<String> contracted = contractedEndpoints();
        Set<String> actual = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getMethodsCondition().getMethods().stream()
                        .map(method -> method.name() + " " + normalize(info)))
                // 只比对平台业务端点，排除 springdoc 与 actuator 等基础设施路径
                .filter(endpoint -> !endpoint.contains("/v3/api-docs")
                        && !endpoint.contains("/swagger")
                        && !endpoint.contains("/actuator"))
                .collect(Collectors.toSet());

        assertTrue(contracted.contains("POST /process-instances"), "契约必须声明发起端点");
        assertTrue(actual.contains("POST /process-instances"), "实际必须注册发起端点");
        assertTrue(actual.contains("GET /process-instances/by-biz/{bizNo}"));
        assertTrue(actual.contains("GET /process-instances/{instanceId}"));
        // 实际端点不得超出契约范围
        for (String endpoint : actual) {
            assertTrue(contracted.contains(endpoint), "实现了契约未声明的端点：" + endpoint);
        }
    }

    private String normalize(RequestMappingInfo info) {
        return info.getPatternValues().iterator().next();
    }
}

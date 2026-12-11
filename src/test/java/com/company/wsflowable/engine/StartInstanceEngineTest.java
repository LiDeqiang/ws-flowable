package com.company.wsflowable.engine;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.workflow.engine.RouteVariableWhitelist;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 发起流程引擎测试（T021）：tenantId、businessKey 透传与路由变量白名单。
 */
class StartInstanceEngineTest extends AbstractEngineTest {

    private static final String TENANT = "ck-test-tenant";
    private static final String BPMN_RESOURCE = "processes/sample-approval.bpmn20.xml";

    @Autowired
    private RuntimeService runtimeService;

    private String deploymentId;

    @BeforeEach
    void setUp() {
        createConsumer(TENANT);
        // 按租户部署：以 tenantId 发起时引擎要求定义携带相同租户标识
        deploymentId = repositoryService.createDeployment()
                .addClasspathResource(BPMN_RESOURCE)
                .tenantId(TENANT)
                .deploy().getId();
    }

    @AfterEach
    void tearDown() {
        deleteDeployment(deploymentId);
        cleanupPlatformTables();
    }

    @Test
    void startCarriesTenantIdAndBusinessKey() {
        Map<String, Object> variables = new HashMap<>();
        variables.put("amount", 1000);

        ProcessInstance instance = runtimeService.createProcessInstanceBuilder()
                .processDefinitionKey("sample-approval")
                .tenantId(TENANT)
                .businessKey("BIZ-1001")
                .variables(variables)
                .start();

        ProcessInstance queried = runtimeService.createProcessInstanceQuery()
                .processInstanceId(instance.getId())
                .processInstanceTenantId(TENANT)
                .singleResult();
        assertEquals("BIZ-1001", queried.getBusinessKey());
        assertEquals(TENANT, queried.getTenantId());
        assertEquals(1000, runtimeService.getVariable(instance.getId(), "amount"));

        runtimeService.deleteProcessInstance(instance.getId(), "测试清理");
    }

    @Test
    void whitelistRejectsUndeclaredVariable() {
        RouteVariableWhitelist whitelist = new RouteVariableWhitelist(
                new String[]{"amount", "approveResult"});

        Map<String, Object> illegal = new HashMap<>();
        illegal.put("amount", 100);
        illegal.put("secretToken", "abc");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> whitelist.validate(illegal));
        assertTrue(ex.getMessage().contains("secretToken"));
    }

    @Test
    void whitelistRejectsNestedCollection() {
        RouteVariableWhitelist whitelist = new RouteVariableWhitelist(
                new String[]{"amount", "approveResult"});
        Map<String, Object> nested = new HashMap<>();
        nested.put("approveResult", Collections.singletonList("a"));
        assertThrows(BusinessException.class, () -> whitelist.validate(nested));
    }
}

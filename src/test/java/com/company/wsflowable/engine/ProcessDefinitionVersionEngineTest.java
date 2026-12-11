package com.company.wsflowable.engine;

import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 流程定义版本化引擎测试（T049，FR-015）：
 * 新版本部署后新实例走新版本，在途实例继续绑定旧版本。
 */
class ProcessDefinitionVersionEngineTest extends AbstractEngineTest {

    private static final String DEF_KEY = "sample-approval";

    @Autowired
    private org.flowable.engine.RuntimeService runtimeService;

    private String firstDeploymentId;
    private String secondDeploymentId;

    @BeforeEach
    void setUp() {
        // 共享 H2 上下文可能被其他测试类部署过同名定义，先清场保证版本号从 1 开始
        cleanupExistingDeployments();
        firstDeploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/sample-approval.bpmn20.xml")
                .deploy().getId();
    }

    @AfterEach
    void tearDown() {
        if (secondDeploymentId != null) {
            repositoryService.deleteDeployment(secondDeploymentId, true);
        }
        repositoryService.deleteDeployment(firstDeploymentId, true);
    }

    @Test
    void inFlightInstanceStaysOnOldVersionAfterNewDeployment() {
        ProcessDefinition v1 = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(DEF_KEY).latestVersion().singleResult();
        ProcessInstance inFlight = runtimeService.createProcessInstanceBuilder()
                .processDefinitionKey(DEF_KEY)
                .businessKey("BIZ-VERSION-1")
                .start();
        String v1DefinitionId = inFlight.getProcessDefinitionId();
        assertEquals(v1.getId(), v1DefinitionId);

        secondDeploymentId = repositoryService.createDeployment()
                .addClasspathResource("processes/sample-approval.bpmn20.xml")
                .deploy().getId();
        ProcessDefinition v2 = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(DEF_KEY).latestVersion().singleResult();
        assertNotEquals(v1.getVersion(), v2.getVersion());
        assertEquals(v1.getVersion() + 1, v2.getVersion());

        ProcessInstance newInstance = runtimeService.createProcessInstanceBuilder()
                .processDefinitionKey(DEF_KEY)
                .businessKey("BIZ-VERSION-2")
                .start();
        assertEquals(v2.getId(), newInstance.getProcessDefinitionId());

        ProcessInstance stillOld = runtimeService.createProcessInstanceQuery()
                .processInstanceId(inFlight.getId()).singleResult();
        assertEquals(v1DefinitionId, stillOld.getProcessDefinitionId());

        runtimeService.deleteProcessInstance(newInstance.getId(), "测试清理");
        runtimeService.deleteProcessInstance(inFlight.getId(), "测试清理");
    }

    private void cleanupExistingDeployments() {
        List<Deployment> existing = repositoryService.createDeploymentQuery().list();
        for (Deployment deployment : existing) {
            long count = repositoryService.createProcessDefinitionQuery()
                    .deploymentId(deployment.getId())
                    .processDefinitionKey(DEF_KEY)
                    .count();
            if (count > 0) {
                repositoryService.deleteDeployment(deployment.getId(), true);
            }
        }
    }
}

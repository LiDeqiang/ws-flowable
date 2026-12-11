package com.company.wsflowable.engine;

import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.consumer.ConsumerStatus;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * H2 流程引擎测试基座。
 *
 * <p>test profile 下 Flowable 自动建表（宪法允许的唯一自动建表例外），
 * 子类以字符串资源部署 BPMN/DMN，验证流程行为而非 MySQL 方言细节。</p>
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractEngineTest {

    @Autowired
    protected RepositoryService repositoryService;

    @Autowired
    protected ConsumerRepository consumerRepository;

    @Autowired
    protected com.company.wsflowable.domain.outbox.EventOutboxRepository eventOutboxRepository;

    /**
     * 为租户创建接入方记录：流程事件监听器同事务写发件箱时需要解析到接入方。
     *
     * @param tenantId 租户/接入标识
     */
    protected void createConsumer(String tenantId) {
        ConsumerEntity consumer = new ConsumerEntity();
        consumer.setConsumerKey(tenantId);
        consumer.setSecretCipher("cipher");
        consumer.setName("引擎测试-" + tenantId);
        consumer.setNotifyUrl("https://consumer.test/callbacks/ws-flowable");
        consumer.setStatus(ConsumerStatus.ENABLED);
        consumerRepository.save(consumer);
    }

    /**
     * 以类路径资源部署流程定义，并在方法结束后自动清理。
     *
     * @param resourceName 类路径下的 BPMN 资源名
     * @return 部署对象
     */
    protected Deployment deployClasspathResource(String resourceName) {
        return repositoryService.createDeployment()
                .addClasspathResource(resourceName)
                .name("test-deployment-" + resourceName)
                .deploy();
    }

    /**
     * 删除部署及其级联数据，保持用例间隔离。
     *
     * @param deploymentId 部署 id
     */
    protected void deleteDeployment(String deploymentId) {
        repositoryService.deleteDeployment(deploymentId, true);
    }

    /**
     * 清理平台表，保证同一 H2 上下文内各用例数据隔离。
     */
    protected void cleanupPlatformTables() {
        eventOutboxRepository.deleteAll();
        consumerRepository.deleteAll();
    }
}

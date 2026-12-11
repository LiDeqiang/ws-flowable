package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.workflow.listener.FlowableProcessEventListener;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.EngineConfigurationConfigurer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;

/**
 * 流程引擎集中配置（research R-01、R-08）。
 *
 * <p>数据源、schema 策略与历史级别在 application.yml 的顶层 {@code flowable.*}
 * 键中声明；此处只定制异步作业执行参数：有界队列防止流量高峰无限堆积，
 * 作业失败重试次数显式收敛，配合发件箱重试满足宪法对异步作业可靠性的约束。</p>
 */
@Configuration
public class FlowableEngineConfig {

    /** 异步作业队列上限，超出后由引擎拒绝策略与上游重试兜底。 */
    private static final int ASYNC_QUEUE_SIZE = 200;

    /** 单个异步作业的引擎级重试次数；最终失败转人工处置并告警。 */
    private static final int ASYNC_RETRY_TIMES = 3;

    /**
     * 定制引擎配置：异步作业队列、重试边界与流程事件监听器注册。
     *
     * <p>监听器经 {@link ObjectProvider} 懒解析：配置器 Bean 创建期不触发
     * RuntimeService 初始化，从而避免与引擎 Bean 的构造循环；lambda 在引擎构建期
     * 执行时容器已就绪，可以安全取得监听器。</p>
     *
     * @param listenerProvider 监听器懒加载提供者
     * @return 引擎配置定制器
     */
    @Bean
    public EngineConfigurationConfigurer<SpringProcessEngineConfiguration> engineConfigurer(
            ObjectProvider<FlowableProcessEventListener> listenerProvider) {
        return configuration -> {
            configuration.setAsyncExecutorThreadPoolQueueSize(ASYNC_QUEUE_SIZE);
            configuration.setAsyncExecutorNumberOfRetries(ASYNC_RETRY_TIMES);
            configuration.setAsyncExecutorThreadFactory(r -> {
                Thread thread = new Thread(r, "pwf-flowable-async");
                thread.setDaemon(true);
                return thread;
            });
            configuration.setEventListeners(
                    Collections.singletonList(listenerProvider.getObject()));
        };
    }
}

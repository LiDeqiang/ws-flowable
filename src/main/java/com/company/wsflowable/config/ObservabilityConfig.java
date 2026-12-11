package com.company.wsflowable.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.actuate.autoconfigure.metrics.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 可观测性集中配置。
 *
 * <p>为所有 Micrometer 指标附加统一公共标签；业务指标（办理耗时、任务积压、
 * 发件箱投递计数、孤儿任务告警）在各使用点注册，命名规范在此约定：</p>
 * <ul>
 *     <li>{@code pwf.task.action.duration}：标准办理操作耗时</li>
 *     <li>{@code pwf.task.backlog}：待办任务积压量</li>
 *     <li>{@code pwf.outbox.delivery}：发件箱投递结果计数（tag：result）</li>
 *     <li>{@code pwf.task.orphaned}：孤儿任务告警计数</li>
 * </ul>
 */
@Configuration
public class ObservabilityConfig {

    /**
     * 为指标注册表附加应用名公共标签，便于多实例部署时区分来源。
     *
     * @return 注册表定制器
     */
    @Bean
    public MeterRegistryCustomizer<MeterRegistry> commonTagsCustomizer() {
        return registry -> registry.config().commonTags("application", "ws-flowable");
    }
}

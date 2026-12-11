package com.company.wsflowable.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时调度开关：测试 profile 通过 wsflowable.scheduling.enabled=false 关闭，
 * 避免发件箱投递与孤儿检测作业在测试过程中并发干扰断言。
 */
@Configuration
@EnableScheduling
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "wsflowable.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}

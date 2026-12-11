package com.company.wsflowable;

import org.flowable.spring.boot.eventregistry.EventRegistryAutoConfiguration;
import org.flowable.spring.boot.eventregistry.EventRegistryServicesAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ws-flowable 流程中台启动入口。
 *
 * <p>排除事件注册表自动配置：首版不使用事件注册表能力（宪法原则五，高级构造须显式
 * 论证），同时避免其内置 Liquibase 旁路 Flyway 自行建表，保证 schema 变更唯一通道
 * 是 Flyway 版本化脚本（宪法工程约束）。定时调度由 SchedulingConfig 按条件开启，
 * 测试 profile 可关闭以避免后台作业干扰断言。</p>
 */
@SpringBootApplication(exclude = {
        EventRegistryAutoConfiguration.class,
        EventRegistryServicesAutoConfiguration.class
})
public class WsFlowableApplication {

    public static void main(String[] args) {
        SpringApplication.run(WsFlowableApplication.class, args);
    }
}

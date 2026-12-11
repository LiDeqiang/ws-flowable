package com.company.wsflowable.config;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 数据库初始化顺序约束。
 *
 * <p>Spring Boot 只为 JPA、MyBatis 等内置 ORM 自动建立"先迁移后建引擎"的依赖关系，
 * Flowable 引擎不在其列，默认情况下流程引擎可能先于 Flyway 初始化，在空库上触发
 * 引擎版本校验失败。本配置显式声明流程引擎与身份引擎均依赖 {@code flywayInitializer}，
 * 保证所有版本化迁移脚本执行完毕后引擎才启动。</p>
 */
@Configuration
public class FlywayOrderingConfig {

    /**
     * 为 Flowable 引擎相关 bean 定义追加对 Flyway 初始化器的依赖。
     *
     * @return bean 工厂后处理器
     */
    @Bean
    public static BeanFactoryPostProcessor flowableEnginesDependsOnFlyway() {
        return (ConfigurableListableBeanFactory beanFactory) -> {
            // H2 引擎测试 profile 关闭 Flyway 时不存在该 bean，此时无需也无法声明依赖
            if (!beanFactory.containsBeanDefinition("flywayInitializer")) {
                return;
            }
            // Flowable 引擎以固定名称的 FactoryBean 注册（processEngine、idmEngine），
            // BeanDefinition 上的类名是工厂类而非引擎接口，因此按名称与工厂类双重匹配
            for (String beanName : beanFactory.getBeanDefinitionNames()) {
                BeanDefinition definition = beanFactory.getBeanDefinition(beanName);
                String beanClassName = definition.getBeanClassName();
                boolean fixedEngineBean = "processEngine".equals(beanName) || "idmEngine".equals(beanName);
                boolean flowableEngineFactory = beanClassName != null
                        && beanClassName.startsWith("org.flowable.")
                        && beanClassName.endsWith("EngineFactoryBean");
                if (fixedEngineBean || flowableEngineFactory) {
                    String[] existing = definition.getDependsOn();
                    if (existing == null) {
                        definition.setDependsOn("flywayInitializer");
                    } else {
                        String[] merged = new String[existing.length + 1];
                        System.arraycopy(existing, 0, merged, 0, existing.length);
                        merged[existing.length] = "flywayInitializer";
                        definition.setDependsOn(merged);
                    }
                }
            }
        };
    }
}

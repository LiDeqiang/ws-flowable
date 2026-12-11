package com.company.wsflowable.integration;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Testcontainers MySQL 集成测试基座。
 *
 * <p>镜像固定 mysql:5.7.44 与生产基线一致（research R-12）；容器内启用 Flyway
 * 全量迁移（V1 引擎 DDL + V2 平台表），同时关闭 Flowable 自动建表，
 * 完整验证生产初始化路径。需要本机 Docker 守护进程。</p>
 */
@Testcontainers
@SpringBootTest
@ActiveProfiles("integration-test")
public abstract class AbstractIntegrationTest {

    /** 单例容器在同类所有用例间复用，降低启动开销。 */
    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:5.7.44")
            .withDatabaseName("ws_flowable_it")
            .withUsername("it")
            .withPassword("it-pwd")
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_general_ci");

    static {
        MYSQL.start();
    }

    /**
     * 用容器连接信息覆盖数据源，并切回 Flyway 唯一迁移通道。
     *
     * @param registry 动态属性注册器
     */
    @DynamicPropertySource
    static void registerDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("flowable.database-schema-update", () -> "false");
    }
}

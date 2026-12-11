package com.company.wsflowable.integration;

import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * OpenAPI 契约测试基座（T017）。
 *
 * <p>从仓库内 contracts/openapi.yaml 读取声明的端点集合，子类将其与 Spring MVC
 * 实际注册的 RequestMapping 路径对拍，防止实现与契约漂移。SnakeYAML 随
 * Spring Boot 传递引入，无需额外依赖。</p>
 */
public abstract class ContractTestBase {

    private static final Path CONTRACT_PATH = Paths.get(
            "specs", "001-workflow-platform", "contracts", "openapi.yaml");

    /**
     * 读取契约中声明的全部端点，返回 "HTTP方法 路径" 集合。
     *
     * @return 契约端点集合
     * @throws Exception 契约文件缺失或解析失败
     */
    @SuppressWarnings("unchecked")
    protected Set<String> contractedEndpoints() throws Exception {
        if (!Files.exists(CONTRACT_PATH)) {
            throw new IllegalStateException("未找到 OpenAPI 契约文件：" + CONTRACT_PATH.toAbsolutePath());
        }
        try (InputStream in = Files.newInputStream(CONTRACT_PATH)) {
            Map<String, Object> root = new Yaml().load(in);
            Map<String, Object> paths = (Map<String, Object>) root.get("paths");
            return paths.entrySet().stream()
                    .flatMap(entry -> {
                        Map<String, Object> operations = (Map<String, Object>) entry.getValue();
                        return operations.keySet().stream()
                                .filter(key -> !key.startsWith("x-"))
                                .map(method -> method.toUpperCase() + " " + entry.getKey());
                    })
                    .collect(Collectors.toSet());
        }
    }
}

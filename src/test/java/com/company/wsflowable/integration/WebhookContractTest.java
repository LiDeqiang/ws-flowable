package com.company.wsflowable.integration;

import com.company.wsflowable.domain.outbox.EventType;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Webhook 契约测试（T039）：平台事件枚举必须与 event-webhook.yaml 完全一致。
 */
class WebhookContractTest {

    @Test
    void eventTypesMatchWebhookContract() throws Exception {
        Path contract = Paths.get("specs", "001-workflow-platform",
                "contracts", "event-webhook.yaml");
        try (java.io.InputStream in = Files.newInputStream(contract)) {
            Map<String, Object> root = new Yaml().load(in);
            Map<String, Object> schema = (Map<String, Object>) ((Map<String, Object>)
                    ((Map<String, Object>) root.get("components")).get("schemas"))
                    .get("WorkflowEvent");
            Map<String, Object> eventType = (Map<String, Object>)
                    ((Map<String, Object>) schema.get("properties")).get("eventType");
            @SuppressWarnings("unchecked")
            List<String> contracted = (List<String>) eventType.get("enum");

            Set<String> actual = java.util.Arrays.stream(EventType.values())
                    .map(Enum::name).collect(Collectors.toSet());
            assertEquals(8, contracted.size(), "契约定义八类事件");
            assertEquals(new java.util.HashSet<>(contracted), actual);
            assertTrue(actual.contains("TASK_ORPHANED"));
        }
    }
}

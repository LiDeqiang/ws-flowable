package com.company.wsflowable.workflow.action;

import org.flowable.bpmn.model.ExtensionElement;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 节点级标准操作启停解析器（research R-03）。
 *
 * <p>读取 BPMN 用户任务上 {@code <flowable:property name="enabledActions" .../>}
 * 扩展元素；配置随流程定义版本化，无独立配置表。未声明时默认仅启用 APPROVE，
 * 体现"显式启用、默认最小权限"原则。</p>
 */
@Component
public class ActionExtensionParser {

    /** 扩展元素 Map 以 BPMN 元素名 property 为键（不是属性名）。 */
    private static final String ELEMENT_KEY = "property";
    private static final String PROPERTY_NAME = "enabledActions";
    private static final Set<TaskAction> DEFAULT_ACTIONS = EnumSet.of(TaskAction.APPROVE);

    private final RepositoryService repositoryService;

    public ActionExtensionParser(RepositoryService repositoryService) {
        this.repositoryService = repositoryService;
    }

    /**
     * 解析任务所在节点启用的操作集合。
     *
     * @param task 引擎任务
     * @return 启用的标准操作集合
     */
    public Set<TaskAction> parseEnabledActions(Task task) {
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionId(task.getProcessDefinitionId())
                .singleResult();
        if (definition == null) {
            return EnumSet.noneOf(TaskAction.class);
        }
        FlowElement element = repositoryService.getBpmnModel(task.getProcessDefinitionId())
                .getFlowElement(task.getTaskDefinitionKey());
        if (!(element instanceof UserTask)) {
            return EnumSet.noneOf(TaskAction.class);
        }
        Map<String, List<ExtensionElement>> extensions = element.getExtensionElements();
        if (extensions == null || !extensions.containsKey(ELEMENT_KEY)) {
            return EnumSet.copyOf(DEFAULT_ACTIONS);
        }
        Set<TaskAction> enabled = EnumSet.noneOf(TaskAction.class);
        for (ExtensionElement property : extensions.get(ELEMENT_KEY)) {
            String propertyName = readAttribute(property, "name");
            if (!PROPERTY_NAME.equals(propertyName)) {
                continue;
            }
            String value = readAttribute(property, "value");
            if (value == null || value.trim().isEmpty()) {
                continue;
            }
            Arrays.stream(value.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(TaskAction::valueOf)
                    .forEach(enabled::add);
        }
        return enabled.isEmpty() ? EnumSet.copyOf(DEFAULT_ACTIONS) : enabled;
    }

    /**
     * 按属性名读取扩展元素属性值；Flowable 解析后属性按名称挂在 BaseElement 的
     * attributes Map 中，不依赖命名空间参数匹配。
     */
    private String readAttribute(ExtensionElement element, String attributeName) {
        List<org.flowable.bpmn.model.ExtensionAttribute> attributes =
                element.getAttributes().get(attributeName);
        if (attributes == null || attributes.isEmpty()) {
            return null;
        }
        return attributes.get(0).getValue();
    }
}

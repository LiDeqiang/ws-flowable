package com.company.wsflowable.arch;

import com.company.wsflowable.WsFlowableApplication;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 引擎封装边界架构测试（宪法原则二，research R-11）。
 *
 * <p>Flowable 引擎类型只能出现在 workflow 包；启动类排除事件注册表自动配置
 * 属于框架装配例外，单独豁免。</p>
 */
class EngineBoundaryTest {

    private final JavaClasses importedClasses = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.company.wsflowable");

    /** 仅 workflow 包允许引用 org.flowable。 */
    @Test
    void onlyWorkflowPackageMayReferenceFlowable() {
        ArchRule rule = noClasses()
                .that().resideOutsideOfPackage("com.company.wsflowable.workflow..")
                .and().doNotHaveFullyQualifiedName(WsFlowableApplication.class.getName())
                .should().dependOnClassesThat().resideInAPackage("org.flowable..")
                .as("除 workflow 封装包与启动类装配外，禁止引用 Flowable 引擎类型");
        rule.check(importedClasses);
    }

    /** api 层不得出现引擎实体或引擎服务类型。 */
    @Test
    void apiLayerMustNotExposeEngineTypes() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.company.wsflowable.api..")
                .should().dependOnClassesThat().resideInAPackage("org.flowable..")
                .as("api 层严禁出现 Flowable 引擎类型");
        rule.check(importedClasses);
    }

    /** 控制器只能依赖应用服务抽象，不能直接触碰仓储实现。 */
    @Test
    void controllersMustNotDependOnRepositories() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.company.wsflowable.api..")
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
                .as("控制器不得直接依赖仓储");
        rule.check(importedClasses);
    }

    /** workflow 包内确实存在引擎封装类，防止规则因包被清空而空转。 */
    @Test
    void workflowPackageExists() {
        boolean exists = importedClasses.stream()
                .anyMatch(c -> c.getPackageName().startsWith("com.company.wsflowable.workflow"));
        org.junit.jupiter.api.Assertions.assertTrue(exists, "workflow 封装包必须包含引擎封装类");
    }
}

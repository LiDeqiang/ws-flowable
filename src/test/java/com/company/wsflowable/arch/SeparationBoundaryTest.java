package com.company.wsflowable.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 流程/业务分离可执行门禁（FR-018～FR-020，T015a）。
 *
 * <p>三条规则分别守护：依赖方向（workflow 不反向依赖 api/notify 实现）、
 * 引擎变量入口收敛（只有 workflow 包可触达 RuntimeService 变量 API）、
 * 包结构冻结（类只能落在规划的分层包内，禁止以具体业务系统命名私包）。</p>
 */
class SeparationBoundaryTest {

    private final JavaClasses importedClasses = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.company.wsflowable");

    /** workflow 包不得依赖 api 包，保证引擎封装不反向耦合对外适配层。 */
    @Test
    void workflowMustNotDependOnApiLayer() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.company.wsflowable.workflow..")
                .should().dependOnClassesThat().resideInAPackage("com.company.wsflowable.api..")
                .as("workflow 封装层不得依赖 api 适配层（FR-018）");
        rule.check(importedClasses);
    }

    /** workflow 包不得依赖 notify 的具体投递实现，只能依赖 domain 与抽象。 */
    @Test
    void workflowMustNotDependOnNotifyImplementations() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.company.wsflowable.workflow..")
                .should().dependOnClassesThat().resideInAPackage("com.company.wsflowable.notify..")
                .as("流程引擎封装不得耦合通知投递实现（FR-020）");
        rule.check(importedClasses);
    }

    /** 引擎运行时服务（含流程变量写入 API）只允许 workflow 包触达。 */
    @Test
    void engineServicesOnlyAccessibleFromWorkflow() {
        ArchRule rule = noClasses()
                .that().resideOutsideOfPackage("com.company.wsflowable.workflow..")
                .should().dependOnClassesThat().haveSimpleName("RuntimeService")
                .as("流程变量与运行时操作只能经 workflow 白名单入口（FR-019）");
        rule.check(importedClasses);
    }

    /** 禁止出现以具体业务系统命名的包，公共平台只允许规划的分层包。 */
    @Test
    void noBusinessSystemSpecificPackages() {
        // 注意：不含 "contract"——平台自身的 contract.dto 契约包是合法分层，非业务系统专属命名
        String[] forbiddenFragments = {"expense", "purchase", "contractmgmt", "oa", "hr", "crm"};
        for (String fragment : forbiddenFragments) {
            long hits = importedClasses.stream()
                    .filter(c -> c.getName().matches(".*\\." + fragment + "\\..*"))
                    .count();
            org.junit.jupiter.api.Assertions.assertEquals(
                    0, hits, "禁止出现业务系统专属包：" + fragment + "（FR-021）");
        }
    }
}

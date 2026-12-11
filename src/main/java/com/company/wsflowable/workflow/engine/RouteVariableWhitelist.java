package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 路由变量白名单校验入口（data-model.md §5，FR-019）。
 *
 * <p>流程变量只能是显式声明的最小路由数据；未声明变量、null 值与嵌套集合一律
 * 拒绝，业务明细、密钥、敏感信息不得进入引擎变量表。白名单首版以配置承载，
 * 后续可演进为随流程定义版本化的声明（research R-03 的扩展元素机制）。</p>
 */
@Component
public class RouteVariableWhitelist {

    private final Set<String> allowedNames;

    public RouteVariableWhitelist(
            @Value("${wsflowable.route.allowed-variables:amount,approveResult,targetDept}")
            String[] allowedNames) {
        this.allowedNames = new HashSet<>();
        Collections.addAll(this.allowedNames, allowedNames);
    }

    /**
     * 校验并返回可写入引擎的路由变量。
     *
     * @param routeVariables 接入方提交的原始变量
     * @return 校验通过的变量副本
     */
    public Map<String, Object> validate(Map<String, Object> routeVariables) {
        if (routeVariables == null || routeVariables.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "路由数据不能为空");
        }
        for (Map.Entry<String, Object> entry : routeVariables.entrySet()) {
            if (!allowedNames.contains(entry.getKey())) {
                throw new BusinessException(
                        ErrorCode.VALIDATION_FAILED, "未声明的路由变量：" + entry.getKey());
            }
            if (entry.getValue() == null) {
                throw new BusinessException(
                        ErrorCode.VALIDATION_FAILED, "路由变量值不能为空：" + entry.getKey());
            }
            if (entry.getValue() instanceof Map || entry.getValue() instanceof Iterable) {
                throw new BusinessException(
                        ErrorCode.VALIDATION_FAILED, "路由变量仅允许基本类型：" + entry.getKey());
            }
        }
        return routeVariables;
    }
}

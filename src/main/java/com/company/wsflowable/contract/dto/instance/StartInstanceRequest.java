package com.company.wsflowable.contract.dto.instance;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

/**
 * 发起流程实例请求，字段与 contracts/openapi.yaml 的 StartInstanceRequest 一致。
 */
public class StartInstanceRequest {

    /** 流程定义标识。 */
    @NotBlank(message = "不能为空")
    @Size(max = 64, message = "长度不能超过 64")
    private String processDefKey;

    /** 业务单据标识，接入方侧唯一。 */
    @NotBlank(message = "不能为空")
    @Size(max = 128, message = "长度不能超过 128")
    private String bizNo;

    /** 仅用于决定流程走向的最小路由数据，禁止业务明细与密钥。 */
    @NotNull(message = "不能为 null")
    private Map<String, Object> routeVariables;

    public String getProcessDefKey() {
        return processDefKey;
    }

    public void setProcessDefKey(String processDefKey) {
        this.processDefKey = processDefKey;
    }

    public String getBizNo() {
        return bizNo;
    }

    public void setBizNo(String bizNo) {
        this.bizNo = bizNo;
    }

    public Map<String, Object> getRouteVariables() {
        return routeVariables;
    }

    public void setRouteVariables(Map<String, Object> routeVariables) {
        this.routeVariables = routeVariables;
    }
}

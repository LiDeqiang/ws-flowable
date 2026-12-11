package com.company.wsflowable.contract.dto.admin;

import javax.validation.constraints.NotBlank;

/**
 * 停用流程定义请求。
 */
public class DisableDefinitionRequest {

    /** 执行停用的管理员 id。 */
    @NotBlank(message = "不能为空")
    private String operatorId;

    public String getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(String operatorId) {
        this.operatorId = operatorId;
    }
}

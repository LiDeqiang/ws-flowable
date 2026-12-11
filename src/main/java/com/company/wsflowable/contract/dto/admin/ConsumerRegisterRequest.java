package com.company.wsflowable.contract.dto.admin;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 接入方注册请求。
 */
public class ConsumerRegisterRequest {

    /** 接入系统名称。 */
    @NotBlank(message = "不能为空")
    @Size(max = 128, message = "长度不能超过 128")
    private String name;

    /** 事件接收地址，必须为 https。 */
    @NotBlank(message = "不能为空")
    @Size(max = 256, message = "长度不能超过 256")
    @Pattern(regexp = "https://.*", message = "必须为 https 地址")
    private String notifyUrl;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNotifyUrl() {
        return notifyUrl;
    }

    public void setNotifyUrl(String notifyUrl) {
        this.notifyUrl = notifyUrl;
    }
}

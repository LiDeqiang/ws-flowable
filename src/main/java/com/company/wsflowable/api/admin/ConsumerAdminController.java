package com.company.wsflowable.api.admin;

import com.company.wsflowable.contract.dto.admin.ConsumerCredentialView;
import com.company.wsflowable.contract.dto.admin.ConsumerRegisterRequest;
import com.company.wsflowable.application.ConsumerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 接入方管理端端点，认证由 AdminAuthFilter 在过滤器层强制。
 */
@RestController
@RequestMapping("/admin/consumers")
public class ConsumerAdminController {

    private final ConsumerService consumerService;

    public ConsumerAdminController(ConsumerService consumerService) {
        this.consumerService = consumerService;
    }

    /**
     * 注册接入方并一次性返回明文凭证。
     *
     * @param request 注册请求
     * @return 凭证视图
     */
    @PostMapping
    public ResponseEntity<ConsumerCredentialView> register(
            @Valid @RequestBody ConsumerRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(consumerService.register(request));
    }
}

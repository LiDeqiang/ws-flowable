package com.company.wsflowable.api.admin;

import com.company.wsflowable.application.ProcessDefinitionService;
import com.company.wsflowable.contract.dto.PageResponse;
import com.company.wsflowable.contract.dto.admin.DisableDefinitionRequest;
import com.company.wsflowable.contract.dto.admin.ProcessDefinitionView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;

/**
 * 流程定义治理端点：版本化部署、部署历史查询、停用（FR-014～FR-016）。
 * 认证由 AdminAuthFilter 强制。
 */
@RestController
@RequestMapping("/admin/process-definitions")
public class ProcessDefinitionAdminController {

    private final ProcessDefinitionService processDefinitionService;

    public ProcessDefinitionAdminController(ProcessDefinitionService processDefinitionService) {
        this.processDefinitionService = processDefinitionService;
    }

    /**
     * 部署新版本定义；结构错误整体失败，线上版本不受影响（FR-017）。
     *
     * @param resources BPMN/DMN 或 zip 资源包
     * @return 最新定义视图
     */
    @PostMapping
    public ResponseEntity<ProcessDefinitionView> deploy(
            @RequestParam("resource") MultipartFile[] resources) {
        ProcessDefinitionView view = processDefinitionService.deploy(resources);
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    /**
     * 分页查询定义列表，可按键过滤。
     *
     * @param key  定义键过滤，可空
     * @param page 页码
     * @param size 每页大小
     * @return 定义视图分页
     */
    @GetMapping
    public PageResponse<ProcessDefinitionView> list(
            @RequestParam(required = false) String key,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(processDefinitionService.list(key, page, size), view -> view);
    }

    /**
     * 停用定义：阻止新发起，在途实例继续执行（FR-016）。
     *
     * @param processDefKey 定义键
     * @param request       停用请求
     */
    @PostMapping("/{processDefKey}/disable")
    @ResponseStatus(HttpStatus.OK)
    public void disable(@PathVariable String processDefKey,
                        @Valid @RequestBody DisableDefinitionRequest request) {
        processDefinitionService.disable(processDefKey, request.getOperatorId());
    }
}

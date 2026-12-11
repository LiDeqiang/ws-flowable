package com.company.wsflowable.api.audit;

import com.company.wsflowable.audit.AuditService;
import com.company.wsflowable.config.security.ConsumerContextHolder;
import com.company.wsflowable.contract.dto.PageResponse;
import com.company.wsflowable.contract.dto.audit.AuditLogView;
import com.company.wsflowable.domain.audit.AuditLogEntity;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计检索端点（FR-023）：三维过滤、只读取，无任何更新/删除入口。
 */
@RestController
@RequestMapping("/audit-logs")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * 按实例 id、业务单据标识、操作人组合检索审计记录。
     *
     * @param instanceId 实例 id，可空
     * @param bizNo      业务单据标识，可空
     * @param operatorId 操作人，可空
     * @param page       页码
     * @param size       每页大小
     * @return 审计视图分页
     */
    @GetMapping
    public PageResponse<AuditLogView> query(@RequestParam(required = false) String instanceId,
                                            @RequestParam(required = false) String bizNo,
                                            @RequestParam(required = false) String operatorId,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(auditService.query(
                ConsumerContextHolder.current().getConsumerId(),
                instanceId, bizNo, operatorId, PageRequest.of(page - 1, size)), this::toView);
    }

    private AuditLogView toView(AuditLogEntity entity) {
        AuditLogView view = new AuditLogView();
        view.setAuditId(entity.getId());
        view.setInstanceId(entity.getProcessInstanceId());
        view.setBizNo(entity.getBizNo());
        view.setOperatorId(entity.getOperatorId());
        view.setAction(entity.getAction());
        view.setDetail(entity.getDetail());
        view.setOccurredAt(entity.getOccurredAt() == null ? null : entity.getOccurredAt().toString());
        return view;
    }
}

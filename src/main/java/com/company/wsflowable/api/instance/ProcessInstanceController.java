package com.company.wsflowable.api.instance;

import com.company.wsflowable.contract.dto.instance.ProcessInstanceView;
import com.company.wsflowable.contract.dto.instance.StartInstanceRequest;
import com.company.wsflowable.application.ProcessInstanceService;
import com.company.wsflowable.contract.dto.instance.TraceEvent;
import com.company.wsflowable.workflow.engine.TraceQueryFacade;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 流程实例端点：发起（幂等）、查询、接入方终止。接入方认证由过滤器层强制。
 */
@RestController
@RequestMapping("/process-instances")
public class ProcessInstanceController {

    private final ProcessInstanceService processInstanceService;
    private final TraceQueryFacade traceQueryFacade;

    public ProcessInstanceController(ProcessInstanceService processInstanceService,
                                     TraceQueryFacade traceQueryFacade) {
        this.processInstanceService = processInstanceService;
        this.traceQueryFacade = traceQueryFacade;
    }

    /**
     * 发起流程实例；重复业务单据返回 200 级幂等结果并带 X-Idempotent-Hit 头。
     *
     * @param request 发起请求
     * @return 实例视图
     */
    @PostMapping
    public ResponseEntity<ProcessInstanceView> start(
            @Valid @RequestBody StartInstanceRequest request) {
        ProcessInstanceService.StartResult result = processInstanceService.start(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("X-Idempotent-Hit", String.valueOf(result.isIdempotentHit()))
                .body(result.getView());
    }

    /**
     * 按业务单据标识查询实例。
     *
     * @param bizNo 业务单据标识
     * @return 实例视图
     */
    @GetMapping("/by-biz/{bizNo}")
    public ProcessInstanceView getByBizNo(@PathVariable String bizNo) {
        return processInstanceService.getByBizNo(bizNo);
    }

    /**
     * 按实例 id 查询。
     *
     * @param instanceId 实例 id
     * @return 实例视图
     */
    @GetMapping("/{instanceId}")
    public ProcessInstanceView getById(@PathVariable String instanceId) {
        return processInstanceService.getById(instanceId);
    }

    /**
     * 接入方申请终止本接入方名下实例（FR-024）。
     *
     * @param instanceId 实例 id
     * @return 终止后视图
     */
    @PostMapping("/{instanceId}/termination")
    public ProcessInstanceView terminate(@PathVariable String instanceId) {
        return processInstanceService.terminate(instanceId);
    }

    /**
     * 查询完整流转轨迹，供对账与补偿（FR-013）。
     *
     * @param instanceId 实例 id
     * @return 轨迹事件列表
     */
    @GetMapping("/{instanceId}/trace")
    public List<TraceEvent> trace(@PathVariable String instanceId) {
        // 先经服务做租户归属校验，再由门面读取引擎历史
        processInstanceService.getById(instanceId);
        return traceQueryFacade.trace(instanceId);
    }
}

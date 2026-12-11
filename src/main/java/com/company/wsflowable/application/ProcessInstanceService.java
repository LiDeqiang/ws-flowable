package com.company.wsflowable.application;

import com.company.wsflowable.contract.dto.instance.ProcessInstanceView;
import com.company.wsflowable.contract.dto.instance.StartInstanceRequest;
import com.company.wsflowable.config.security.ConsumerContext;
import com.company.wsflowable.config.security.ConsumerContextHolder;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.defstate.ProcessDefStateEntity;
import com.company.wsflowable.domain.defstate.ProcessDefStateRepository;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import com.company.wsflowable.domain.instance.InstanceBizEntity;
import com.company.wsflowable.domain.instance.InstanceBizRepository;
import com.company.wsflowable.notify.ConsumerCallbackClient;
import com.company.wsflowable.workflow.engine.ProcessEngineFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 流程实例用例编排（FR-004～FR-006、FR-016、FR-024）。
 *
 * <p>编排顺序：幂等映射检查 → 定义停用检查 → 业务单据回调校验 → 白名单发起 →
 * 落幂等映射。引擎细节全部封装在 {@link ProcessEngineFacade}。</p>
 */
@Service
public class ProcessInstanceService {

    private final IdempotencyService idempotencyService;
    private final ConsumerRepository consumerRepository;
    private final ProcessDefStateRepository defStateRepository;
    private final ProcessEngineFacade engineFacade;
    private final ConsumerCallbackClient callbackClient;
    private final InstanceBizRepository instanceBizRepository;

    public ProcessInstanceService(IdempotencyService idempotencyService,
                                  ConsumerRepository consumerRepository,
                                  ProcessDefStateRepository defStateRepository,
                                  ProcessEngineFacade engineFacade,
                                  ConsumerCallbackClient callbackClient,
                                  InstanceBizRepository instanceBizRepository) {
        this.idempotencyService = idempotencyService;
        this.consumerRepository = consumerRepository;
        this.defStateRepository = defStateRepository;
        this.engineFacade = engineFacade;
        this.callbackClient = callbackClient;
        this.instanceBizRepository = instanceBizRepository;
    }

    /**
     * 发起流程实例；重复业务单据返回既有实例并标记幂等命中。
     *
     * @param request 发起请求
     * @return 实例视图与是否幂等命中的组合结果
     */
    @Transactional
    public StartResult start(StartInstanceRequest request) {
        ConsumerContext context = ConsumerContextHolder.current();
        ConsumerEntity consumer = consumerRepository.findById(context.getConsumerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "接入方不存在"));

        Optional<InstanceBizEntity> existing =
                idempotencyService.findExisting(consumer.getId(), request.getBizNo());
        if (existing.isPresent()) {
            ProcessInstanceView view = engineFacade.getInstanceView(
                    context.getTenantId(), existing.get().getProcessInstanceId());
            return new StartResult(view, true);
        }

        ensureDefinitionEnabled(consumer.getConsumerKey(), request.getProcessDefKey());
        callbackClient.validateBizNo(consumer, request.getBizNo());

        String instanceId = engineFacade.startProcess(
                context.getTenantId(),
                request.getProcessDefKey(),
                request.getBizNo(),
                request.getRouteVariables());

        InstanceBizEntity mapping = new InstanceBizEntity();
        mapping.setConsumerId(consumer.getId());
        mapping.setBizNo(request.getBizNo());
        mapping.setProcessInstanceId(instanceId);
        mapping.setProcessDefKey(request.getProcessDefKey());
        InstanceBizEntity saved = idempotencyService.saveOrGetExisting(mapping);

        if (!saved.getProcessInstanceId().equals(instanceId)) {
            // 并发下唯一键兜底：回读得到另一事务创建的既有实例
            ProcessInstanceView view = engineFacade.getInstanceView(
                    context.getTenantId(), saved.getProcessInstanceId());
            return new StartResult(view, true);
        }
        return new StartResult(
                engineFacade.getInstanceView(context.getTenantId(), instanceId), false);
    }

    /**
     * 按业务单据标识查询。
     *
     * @param bizNo 业务单据标识
     * @return 实例视图
     */
    @Transactional(readOnly = true)
    public ProcessInstanceView getByBizNo(String bizNo) {
        ConsumerContext context = ConsumerContextHolder.current();
        ProcessInstanceView view = engineFacade.findRunningByBizNo(context.getTenantId(), bizNo);
        if (view == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "未找到业务单据对应的流程实例");
        }
        return view;
    }

    /**
     * 按实例 id 查询，租户隔离由门面强制。
     *
     * @param instanceId 实例 id
     * @return 实例视图
     */
    @Transactional(readOnly = true)
    public ProcessInstanceView getById(String instanceId) {
        return engineFacade.getInstanceView(ConsumerContextHolder.current().getTenantId(), instanceId);
    }

    /**
     * 接入方终止本接入方名下实例（FR-024）。
     *
     * @param instanceId 实例 id
     * @return 终止后的实例视图
     */
    @Transactional
    public ProcessInstanceView terminate(String instanceId) {
        ConsumerContext context = ConsumerContextHolder.current();
        InstanceBizEntity mapping = instanceBizRepository.findByProcessInstanceId(instanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "流程实例不存在"));
        if (!mapping.getConsumerId().equals(context.getConsumerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权终止其他接入方的实例");
        }
        engineFacade.terminate(context.getTenantId(), instanceId);
        // 终止后运行时数据已删除，依据幂等映射构造终止视图
        ProcessInstanceView view = new ProcessInstanceView();
        view.setInstanceId(instanceId);
        view.setBizNo(mapping.getBizNo());
        view.setProcessDefKey(mapping.getProcessDefKey());
        view.setStatus("TERMINATED");
        return view;
    }

    private void ensureDefinitionEnabled(String tenantId, String processDefKey) {
        // 公共定义的停用状态挂在平台统一租户下
        Optional<ProcessDefStateEntity> state =
                defStateRepository.findByProcessDefKeyAndTenantId(
                        processDefKey, ProcessDefinitionService.PLATFORM_TENANT);
        if (state.isPresent() && Boolean.FALSE.equals(state.get().getEnabled())) {
            throw new BusinessException(
                    ErrorCode.ACTION_NOT_SUPPORTED, "该流程定义已停用，禁止新发起");
        }
    }

    /**
     * 发起结果：实例视图 + 幂等命中标记。
     */
    public static class StartResult {
        private final ProcessInstanceView view;
        private final boolean idempotentHit;

        public StartResult(ProcessInstanceView view, boolean idempotentHit) {
            this.view = view;
            this.idempotentHit = idempotentHit;
        }

        public ProcessInstanceView getView() {
            return view;
        }

        public boolean isIdempotentHit() {
            return idempotentHit;
        }
    }
}

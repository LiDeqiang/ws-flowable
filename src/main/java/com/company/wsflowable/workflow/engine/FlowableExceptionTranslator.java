package com.company.wsflowable.workflow.engine;

import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.common.engine.api.FlowableOptimisticLockingException;
import org.springframework.stereotype.Component;

/**
 * 引擎异常翻译器：Flowable 异常类型只允许在 workflow 包内出现（ArchUnit 强制），
 * 引擎门面捕获异常后经本类翻译为平台 {@link BusinessException}，再由 api 层统一处理。
 */
@Component
public class FlowableExceptionTranslator {

    /**
     * 执行引擎操作并把已知引擎异常翻译为业务异常，未知异常原样抛出由全局兜底处理。
     *
     * @param action 引擎操作
     * @param <T>    返回类型
     * @return 操作结果
     */
    public <T> T run(EngineAction<T> action) {
        try {
            return action.execute();
        } catch (FlowableObjectNotFoundException ex) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "请求的流程资源不存在", ex);
        } catch (FlowableOptimisticLockingException ex) {
            throw new BusinessException(ErrorCode.CONFLICT, "任务已被处理，请刷新后重试", ex);
        }
    }

    /**
     * 无返回值的引擎操作。
     */
    @FunctionalInterface
    public interface EngineAction<T> {
        T execute();
    }
}

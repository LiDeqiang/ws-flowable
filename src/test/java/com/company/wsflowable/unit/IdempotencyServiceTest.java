package com.company.wsflowable.unit;

import com.company.wsflowable.application.IdempotencyService;
import com.company.wsflowable.domain.instance.InstanceBizEntity;
import com.company.wsflowable.domain.instance.InstanceBizRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 幂等服务单元测试（T019，FR-005）：唯一键冲突时必须回读既有实例而非抛错。
 */
@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private InstanceBizRepository repository;

    @InjectMocks
    private IdempotencyService idempotencyService;

    @Test
    void uniqueKeyConflictReturnsExistingMapping() {
        InstanceBizEntity incoming = buildEntity("pi-new");
        InstanceBizEntity existing = buildEntity("pi-existing");

        when(repository.saveAndFlush(incoming))
                .thenThrow(new DataIntegrityViolationException("uk_consumer_biz"));
        when(repository.findByConsumerIdAndBizNo(1L, "BIZ-1"))
                .thenReturn(Optional.of(existing));

        InstanceBizEntity result = idempotencyService.saveOrGetExisting(incoming);

        assertSame(existing, result);
        assertEquals("pi-existing", result.getProcessInstanceId());
    }

    @Test
    void normalSavePassesThrough() {
        InstanceBizEntity incoming = buildEntity("pi-new");
        when(repository.saveAndFlush(incoming)).thenReturn(incoming);

        assertEquals("pi-new", idempotencyService.saveOrGetExisting(incoming).getProcessInstanceId());
    }

    private InstanceBizEntity buildEntity(String instanceId) {
        InstanceBizEntity entity = new InstanceBizEntity();
        entity.setConsumerId(1L);
        entity.setBizNo("BIZ-1");
        entity.setProcessInstanceId(instanceId);
        entity.setProcessDefKey("sample-approval");
        return entity;
    }
}

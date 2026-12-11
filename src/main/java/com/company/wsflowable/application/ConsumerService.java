package com.company.wsflowable.application;

import com.company.wsflowable.contract.dto.admin.ConsumerCredentialView;
import com.company.wsflowable.contract.dto.admin.ConsumerRegisterRequest;
import com.company.wsflowable.config.crypto.SecretCipher;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * 接入方注册与凭证管理（FR-001）。
 *
 * <p>明文密钥仅在注册响应中出现一次，库内只存 AES-GCM 密文；接入标识同时作为
 * Flowable tenantId，保证引擎级租户隔离（research R-01）。</p>
 */
@Service
public class ConsumerService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int KEY_BYTES = 16;
    private static final int SECRET_BYTES = 32;

    private final ConsumerRepository consumerRepository;
    private final SecretCipher secretCipher;

    public ConsumerService(ConsumerRepository consumerRepository, SecretCipher secretCipher) {
        this.consumerRepository = consumerRepository;
        this.secretCipher = secretCipher;
    }

    /**
     * 注册新接入方并签发一次性凭证。
     *
     * @param request 注册请求
     * @return 仅本次返回的明文凭证
     */
    @Transactional
    public ConsumerCredentialView register(ConsumerRegisterRequest request) {
        String consumerKey = generateUniqueKey();
        String plainSecret = generateToken(SECRET_BYTES);

        ConsumerEntity entity = new ConsumerEntity();
        entity.setConsumerKey(consumerKey);
        entity.setSecretCipher(secretCipher.encrypt(plainSecret));
        entity.setName(request.getName());
        entity.setNotifyUrl(request.getNotifyUrl());
        consumerRepository.save(entity);

        return new ConsumerCredentialView(consumerKey, plainSecret);
    }

    private String generateUniqueKey() {
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "ck-" + generateToken(KEY_BYTES);
            if (!consumerRepository.existsByConsumerKey(candidate)) {
                return candidate;
            }
        }
        throw new BusinessException(ErrorCode.INTERNAL_ERROR, "接入标识生成冲突，请重试");
    }

    private String generateToken(int byteLength) {
        byte[] bytes = new byte[byteLength];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

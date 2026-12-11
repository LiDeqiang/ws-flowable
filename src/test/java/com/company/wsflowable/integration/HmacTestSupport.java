package com.company.wsflowable.integration;

import com.company.wsflowable.config.ConsumerAuthFilter;
import com.company.wsflowable.config.crypto.SecretCipher;
import com.company.wsflowable.config.security.HmacSignatureVerifier;
import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.consumer.ConsumerRepository;
import com.company.wsflowable.domain.consumer.ConsumerStatus;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 集成测试辅助：构造接入方记录并生成合法 HMAC 请求头。
 */
public abstract class HmacTestSupport {

    @Autowired
    protected ConsumerRepository consumerRepository;

    @Autowired
    protected SecretCipher secretCipher;

    @Autowired
    protected HmacSignatureVerifier verifier;

    /**
     * 持久化一个启用状态的接入方，返回其明文密钥与实体。
     *
     * @param key 接入标识
     * @return 测试接入方材料
     */
    protected TestConsumer prepareConsumer(String key) {
        String plainSecret = "test-secret-" + key;
        ConsumerEntity entity = new ConsumerEntity();
        entity.setConsumerKey(key);
        entity.setSecretCipher(secretCipher.encrypt(plainSecret));
        entity.setName("测试系统-" + key);
        entity.setNotifyUrl("https://consumer.test/callbacks/ws-flowable");
        entity.setStatus(ConsumerStatus.ENABLED);
        consumerRepository.save(entity);
        return new TestConsumer(key, plainSecret, entity);
    }

    /**
     * 计算签名并填充三个认证请求头。
     *
     * @param builder   请求构建器
     * @param consumer  接入方材料
     * @param method    HTTP 方法
     * @param uri       请求路径
     * @param body      请求体字节
     */
    protected void sign(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder,
                        TestConsumer consumer, String method, String uri, byte[] body) {
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
        String signature = verifier.sign(consumer.plainSecret, timestamp, method, uri, body);
        builder.header(ConsumerAuthFilter.HEADER_CONSUMER_KEY, consumer.consumerKey)
                .header(ConsumerAuthFilter.HEADER_TIMESTAMP, timestamp)
                .header(ConsumerAuthFilter.HEADER_SIGNATURE, signature);
    }

    /** 测试接入方材料。 */
    protected static class TestConsumer {
        final String consumerKey;
        final String plainSecret;
        final ConsumerEntity entity;

        TestConsumer(String consumerKey, String plainSecret, ConsumerEntity entity) {
            this.consumerKey = consumerKey;
            this.plainSecret = plainSecret;
            this.entity = entity;
        }
    }
}

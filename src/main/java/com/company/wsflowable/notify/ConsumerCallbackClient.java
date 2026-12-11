package com.company.wsflowable.notify;

import com.company.wsflowable.domain.consumer.ConsumerEntity;
import com.company.wsflowable.domain.exception.BusinessException;
import com.company.wsflowable.domain.exception.ErrorCode;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * 接入方业务能力回调客户端（FR-020）。
 *
 * <p>平台不内嵌业务判定；发起前需要确认业务单据有效性时，回调接入方获取结果。
 * 所有外部调用带显式超时（宪法可靠性约束），失败统一翻译为 422，不产生状态不明实例。</p>
 */
@Component
public class ConsumerCallbackClient {

    /** 连接与读取超时均为 3 秒，避免外部系统故障拖垮发起链路。 */
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final RestTemplate restTemplate;

    public ConsumerCallbackClient(RestTemplateBuilder builder) {
        this.restTemplate = builder
                .setConnectTimeout(TIMEOUT)
                .setReadTimeout(TIMEOUT)
                .build();
    }

    /**
     * 回调接入方校验业务单据是否存在且未作废。
     *
     * @param consumer 接入方配置（取通知地址的源站作为回调基址）
     * @param bizNo    业务单据标识
     * @throws BusinessException 回调失败或单据无效时抛出 422
     */
    public void validateBizNo(ConsumerEntity consumer, String bizNo) {
        String callbackUrl = resolveValidationUrl(consumer.getNotifyUrl());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, String> body = new HashMap<>();
        body.put("bizNo", bizNo);
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    callbackUrl, new HttpEntity<>(body, headers), Map.class);
            if (!response.getStatusCode().is2xxSuccessful() || !isValid(response.getBody())) {
                throw new BusinessException(
                        ErrorCode.ACTION_NOT_SUPPORTED, "业务单据校验未通过：" + bizNo);
            }
        } catch (RestClientException ex) {
            throw new BusinessException(
                    ErrorCode.ACTION_NOT_SUPPORTED, "业务系统回调失败，发起已拒绝：" + bizNo, ex);
        }
    }

    @SuppressWarnings("unchecked")
    private boolean isValid(Map body) {
        return body != null && Boolean.TRUE.equals(body.get("valid"));
    }

    private String resolveValidationUrl(String notifyUrl) {
        // 通知地址形如 https://host/callbacks/ws-flowable，校验端点固定为同级 biz-validation
        int lastSlash = notifyUrl.lastIndexOf('/');
        return notifyUrl.substring(0, lastSlash) + "/biz-validation";
    }
}

package com.company.wsflowable.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * HTTP 客户端集中配置：所有出站调用统一 3 秒超时（宪法可靠性约束）。
 */
@Configuration
public class HttpConfig {

    /**
     * 平台统一 RestTemplate，供 Webhook 投递与接入方回调共用。
     *
     * @param builder Spring Boot 构造器
     * @return 带超时的 RestTemplate
     */
    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(3))
                .setReadTimeout(Duration.ofSeconds(3))
                .build();
    }
}

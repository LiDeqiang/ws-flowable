package com.company.wsflowable.domain.consumer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 接入方仓储。仅声明平台所需查询，不暴露通用删除能力。
 */
public interface ConsumerRepository extends JpaRepository<ConsumerEntity, Long> {

    /**
     * 按接入标识查找，供 HMAC 认证过滤器使用。
     *
     * @param consumerKey 接入标识
     * @return 接入方实体（可能不存在）
     */
    Optional<ConsumerEntity> findByConsumerKey(String consumerKey);

    /**
     * 判断接入标识是否已被占用，注册时做唯一性预校验（最终兜底仍是数据库唯一键）。
     *
     * @param consumerKey 接入标识
     * @return 是否存在
     */
    boolean existsByConsumerKey(String consumerKey);
}

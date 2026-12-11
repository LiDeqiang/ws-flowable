package com.company.wsflowable.identity;

import java.util.Set;

/**
 * 身份提供方抽象：对接公司统一身份与组织目录（research R-07）。
 *
 * <p>平台不管理终端用户口令；参与者身份由入口网关认证后以传播头带入，
 * 本接口负责解析当前参与者及其候选组。</p>
 */
public interface IdentityProvider {

    /**
     * 获取当前请求的参与者 id。
     *
     * @return 参与者 id；匿名场景返回 null
     */
    String currentUserId();

    /**
     * 获取当前参与者所属候选组集合。
     *
     * @return 候选组 id 集合，无组时返回空集合
     */
    Set<String> currentGroupIds();

    /**
     * 校验目标参与者是否存在于统一身份目录（转办等场景使用）。
     *
     * @param userId 目标参与者 id
     * @return 是否存在
     */
    boolean userExists(String userId);
}

-- V2：流程中台平台自有表（pwf_ 前缀），权威字段定义见 specs/001-workflow-platform/data-model.md §2
-- 方言目标：MySQL 5.7.44，引擎 InnoDB + utf8mb4

-- 接入方（业务系统）登记信息
create table pwf_consumer (
    id              bigint       not null auto_increment comment '内部主键',
    consumer_key    varchar(64)  not null comment '接入标识，同时作为引擎 tenantId',
    secret_cipher   varchar(256) not null comment 'AES-GCM 加密后的接入方密钥，主密钥经环境变量注入',
    name            varchar(128) not null comment '接入系统名称',
    notify_url      varchar(256) not null comment '事件 Webhook 接收地址（https）',
    status          varchar(16)  not null default 'ENABLED' comment 'ENABLED/DISABLED',
    created_at      datetime(3)  not null default current_timestamp(3),
    updated_at      datetime(3)  not null default current_timestamp(3) on update current_timestamp(3),
    primary key (id),
    unique key uk_consumer_key (consumer_key)
) engine=InnoDB default charset=utf8mb4 comment='流程接入方登记';

-- 实例幂等映射：(接入方, 业务单据标识) 唯一键是发起幂等的最终兜底
create table pwf_instance_biz (
    id                   bigint      not null auto_increment comment '内部主键',
    consumer_id          bigint      not null comment '归属接入方',
    biz_no               varchar(128) not null comment '业务单据标识',
    process_instance_id  varchar(64) not null comment '引擎流程实例 id',
    process_def_key      varchar(64) not null comment '发起时的流程定义标识',
    created_at           datetime(3) not null default current_timestamp(3),
    primary key (id),
    unique key uk_consumer_biz (consumer_id, biz_no),
    key idx_instance_id (process_instance_id)
) engine=InnoDB default charset=utf8mb4 comment='业务单据与流程实例幂等映射';

-- 事务发件箱：与流程状态变更同事务写入，调度器退避投递
create table pwf_event_outbox (
    id                   bigint       not null auto_increment comment '内部主键',
    event_id             varchar(64)  not null comment '事件唯一标识，接入方据此幂等去重',
    consumer_id          bigint       not null comment '投递目标接入方',
    process_instance_id  varchar(64)  not null comment '关联流程实例',
    biz_no               varchar(128) not null comment '冗余业务单据标识，免回查定位',
    event_type           varchar(32)  not null comment '八值事件枚举，含 TASK_ORPHANED',
    payload              text         not null comment '事件 JSON 载荷',
    status               varchar(16)  not null default 'PENDING' comment 'PENDING/RETRYING/DELIVERED/MANUAL_REPLAY',
    retry_count          int          not null default 0 comment '已重试次数',
    next_retry_at        datetime(3)  null comment '退避后的下次投递时间',
    last_error           varchar(2000) null comment '最近一次失败原因（截断存储）',
    created_at           datetime(3)  not null default current_timestamp(3),
    delivered_at         datetime(3)  null comment '实际送达时间',
    primary key (id),
    unique key uk_event_id (event_id),
    key idx_consumer_status (consumer_id, status),
    key idx_next_retry (status, next_retry_at)
) engine=InnoDB default charset=utf8mb4 comment='流程事件事务发件箱';

-- 审计记录：只追加，应用层不提供更新与删除能力
create table pwf_audit_log (
    id                   bigint       not null auto_increment comment '内部主键',
    process_instance_id  varchar(64)  not null comment '关联流程实例',
    biz_no               varchar(128) not null comment '业务单据标识',
    operator_id          varchar(64)  not null comment '操作人（参与者或接入方）',
    action               varchar(32)  not null comment '标准操作枚举值或管理动作',
    detail               json         null comment '操作内容快照（意见、转办/驳回目标等）',
    occurred_at          datetime(3)  not null comment '操作时间',
    primary key (id),
    key idx_audit_instance (process_instance_id),
    key idx_audit_biz (biz_no),
    key idx_audit_operator (operator_id)
) engine=InnoDB default charset=utf8mb4 comment='不可篡改的操作审计';

-- 流程定义停用标记：引擎无对应状态，停用只阻止新发起，不影响在途实例
create table pwf_process_def_state (
    id                bigint      not null auto_increment comment '内部主键',
    process_def_key   varchar(64) not null comment '流程定义标识',
    tenant_id         varchar(64) not null comment '接入方标识；公共定义为平台统一租户',
    enabled           bit(1)      not null default b'1' comment 'false 时拒绝新发起',
    updated_by        varchar(64) not null comment '最后变更人',
    updated_at        datetime(3) not null default current_timestamp(3) on update current_timestamp(3),
    primary key (id),
    unique key uk_def_tenant (process_def_key, tenant_id)
) engine=InnoDB default charset=utf8mb4 comment='流程定义启用/停用治理状态';

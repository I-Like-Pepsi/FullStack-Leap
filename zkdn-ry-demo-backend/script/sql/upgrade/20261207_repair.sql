-- 内部设备报修 V1。先初始化平台表，在选定的 MySQL 业务库中执行一次。
-- 执行前备份，确认四张报修表及以下预留角色和菜单 ID 未被使用。
-- MySQL DDL 隐式提交。遇到错误时先核对已创建的表和配置，再从失败处恢复。
-- 确认 max_allowed_packet 大于 5 MiB 并留出协议开销。测试账号通过用户管理分配角色。

CREATE TABLE repair_draft (
    id BIGINT NOT NULL COMMENT '草稿主键，由平台生成',
    reporter_id BIGINT NOT NULL COMMENT '草稿所有人 ID，逻辑关联 sys_user.user_id',
    draft_key CHAR(36) NOT NULL COMMENT '首次保存的请求 UUID，用于同一报修人下的请求去重',
    state VARCHAR(12) NOT NULL DEFAULT 'ACTIVE' COMMENT '生命周期：ACTIVE 编辑中，SUBMITTED 已提交，DELETED 已删除',
    version INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '并发校验版本，更新、提交或删除成功后加 1',
    device_type VARCHAR(16) NULL COMMENT '设备类型代码，未填写时为空',
    device_location VARCHAR(100) NULL COMMENT '设备上发生故障的部件或区域，未填写时为空',
    fault_description VARCHAR(500) NULL COMMENT '故障描述，未填写时为空',
    contact_phone VARCHAR(30) NULL COMMENT '联系电话，保留输入的分隔符，未填写时为空',
    created_at DATETIME(3) NOT NULL COMMENT '首次保存时间，UTC 毫秒精度',
    saved_at DATETIME(3) NOT NULL COMMENT '最近保存时间，用于草稿列表排序，UTC 毫秒精度',
    finalized_at DATETIME(3) NULL COMMENT '正式提交或确认删除的时间，UTC 毫秒精度',
    PRIMARY KEY (id),
    UNIQUE KEY uk_repair_draft_key (reporter_id, draft_key),
    KEY idx_repair_draft_owner_saved (reporter_id, state, saved_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE repair_order (
    id BIGINT NOT NULL COMMENT '工单主键，由平台生成',
    order_no VARCHAR(24) NOT NULL COMMENT '唯一报修单号，由 BX- 前缀和十进制主键组成',
    reporter_id BIGINT NOT NULL COMMENT '报修人 ID，逻辑关联 sys_user.user_id',
    reporter_name VARCHAR(30) NOT NULL COMMENT '提交时的报修人名称快照，优先使用昵称',
    source_draft_id BIGINT NULL COMMENT '来源草稿 ID，关联 repair_draft.id，直接提交时为空',
    submit_key CHAR(36) NULL COMMENT '直接提交的请求 UUID，用于同一报修人下的请求去重',
    request_hash CHAR(64) NULL COMMENT '直接提交的归一化表单和照片的 SHA-256 指纹，用于识别请求键复用',
    device_type VARCHAR(16) NOT NULL COMMENT '设备类型：COMPUTER 电脑，MONITOR 显示器，PRINTER 打印机，PROJECTOR 投影仪，OTHER 其他',
    device_location VARCHAR(100) NOT NULL COMMENT '设备上发生故障的部件或区域，例如屏幕、键盘、进纸口',
    fault_description VARCHAR(500) NOT NULL COMMENT '报修人填写的故障现象',
    contact_phone VARCHAR(30) NOT NULL COMMENT '报修联系电话，保留输入的分隔符',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '工单状态：PENDING 待接单，REPAIRING 维修中，COMPLETED 已完成，UNREPAIRABLE 无法修复',
    assignee_id BIGINT NULL COMMENT '接单人 ID，逻辑关联 sys_user.user_id，接单前为空',
    assignee_name VARCHAR(30) NULL COMMENT '接单时的接单人名称快照，优先使用昵称',
    repair_result VARCHAR(500) NULL COMMENT '维修结果，工单已完成时必填',
    repair_note VARCHAR(300) NULL COMMENT '维修备注，工单已完成时必填',
    unrepairable_reason VARCHAR(500) NULL COMMENT '无法修复原因，工单判定无法修复时必填',
    submitted_at DATETIME(3) NOT NULL COMMENT '正式提交时间，用于列表排序和新增统计，UTC 毫秒精度',
    updated_at DATETIME(3) NOT NULL COMMENT '最近一次状态变更时间，初始等于提交时间，UTC 毫秒精度',
    PRIMARY KEY (id),
    UNIQUE KEY uk_repair_order_no (order_no),
    UNIQUE KEY uk_repair_order_draft (source_draft_id),
    UNIQUE KEY uk_repair_order_submit (reporter_id, submit_key),
    KEY idx_repair_order_owner_time (reporter_id, submitted_at, order_no),
    KEY idx_repair_order_time (submitted_at, order_no),
    KEY idx_repair_order_status_time (status, submitted_at, order_no),
    CONSTRAINT fk_repair_order_draft FOREIGN KEY (source_draft_id) REFERENCES repair_draft (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE repair_order_event (
    id BIGINT NOT NULL COMMENT '流转事件主键，由平台生成',
    order_id BIGINT NOT NULL COMMENT '所属工单 ID，关联 repair_order.id',
    event_no TINYINT UNSIGNED NOT NULL COMMENT '工单内流转顺序：1 提交，2 接单，3 关闭',
    action VARCHAR(20) NOT NULL COMMENT '操作：SUBMIT 提交，ACCEPT 接单，COMPLETE 完成维修，MARK_UNREPAIRABLE 判定无法修复',
    from_status VARCHAR(16) NULL COMMENT '操作前的工单状态，首次提交时为空',
    to_status VARCHAR(16) NOT NULL COMMENT '操作后的工单状态',
    actor_id BIGINT NOT NULL COMMENT '操作人 ID，逻辑关联 sys_user.user_id',
    actor_name VARCHAR(30) NOT NULL COMMENT '操作时的操作人名称快照',
    occurred_at DATETIME(3) NOT NULL COMMENT '事件发生时间，与对应工单时间一致，UTC 毫秒精度',
    PRIMARY KEY (id),
    UNIQUE KEY uk_repair_event_seq (order_id, event_no),
    CONSTRAINT fk_repair_event_order FOREIGN KEY (order_id) REFERENCES repair_order (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE repair_photo (
    id BIGINT NOT NULL COMMENT '照片主键，由平台生成',
    draft_id BIGINT NULL COMMENT '所属草稿 ID，关联 repair_draft.id，与 order_id 仅一个有值',
    order_id BIGINT NULL COMMENT '所属工单 ID，关联 repair_order.id，与 draft_id 仅一个有值',
    content_type VARCHAR(16) NOT NULL COMMENT '服务端识别的媒体类型，支持 image/jpeg 和 image/png',
    size_bytes INT UNSIGNED NOT NULL COMMENT '照片大小，单位为字节，范围 1 至 5242880',
    content MEDIUMBLOB NOT NULL COMMENT '现场照片的二进制内容',
    created_at DATETIME(3) NOT NULL COMMENT '当前照片的保存时间，替换时更新，UTC 毫秒精度',
    PRIMARY KEY (id),
    UNIQUE KEY uk_repair_photo_draft (draft_id),
    UNIQUE KEY uk_repair_photo_order (order_id),
    CONSTRAINT fk_repair_photo_draft FOREIGN KEY (draft_id) REFERENCES repair_draft (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_repair_photo_order FOREIGN KEY (order_id) REFERENCES repair_order (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

START TRANSACTION;

INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, status, del_flag, create_time)
VALUES (1761600000000000101, '报修人', 'repair_reporter', 20, '5', '0', '0', CURRENT_TIMESTAMP),
       (1761600000000000102, '运维人员', 'repair_operator', 21, '1', '0', '0', CURRENT_TIMESTAMP);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, is_cache, menu_type, visible, status, perms, icon, create_time)
VALUES
    (1761600000000000200, '设备报修', 0, 6, 'repair', NULL, 'N', 'M', '0', '0', NULL, 'tool', CURRENT_TIMESTAMP),
    (1761600000000000201, '提交报修', 1761600000000000200, 1, 'submit', 'repair/submit/index', 'N', 'C', '0', '0', 'repair:order:create', 'edit', CURRENT_TIMESTAMP),
    (1761600000000000202, '我的报修', 1761600000000000200, 2, 'mine', 'repair/mine/index', 'N', 'C', '0', '0', 'repair:order:mine', 'list', CURRENT_TIMESTAMP),
    (1761600000000000203, '状态概览', 1761600000000000200, 3, 'ops/overview', 'repair/overview/index', 'N', 'C', '0', '0', 'repair:overview:view', 'dashboard', CURRENT_TIMESTAMP),
    (1761600000000000204, '工单列表', 1761600000000000200, 4, 'ops/orders', 'repair/orders/index', 'N', 'C', '0', '0', 'repair:order:list', 'list', CURRENT_TIMESTAMP),
    (1761600000000000205, '工单详情', 1761600000000000200, 5, 'orders/:orderNo', 'repair/detail/index', 'N', 'C', '1', '0', 'repair:order:view', '#', CURRENT_TIMESTAMP),
    (1761600000000000206, '草稿管理', 1761600000000000202, 1, '', NULL, 'N', 'F', '0', '0', 'repair:draft:manage', '#', CURRENT_TIMESTAMP),
    (1761600000000000207, '接单', 1761600000000000205, 1, '', NULL, 'N', 'F', '0', '0', 'repair:order:accept', '#', CURRENT_TIMESTAMP),
    (1761600000000000208, '关闭工单', 1761600000000000205, 2, '', NULL, 'N', 'F', '0', '0', 'repair:order:close', '#', CURRENT_TIMESTAMP);

INSERT INTO sys_role_menu (role_id, menu_id)
VALUES
    (1761600000000000101, 1761600000000000200),
    (1761600000000000101, 1761600000000000201),
    (1761600000000000101, 1761600000000000202),
    (1761600000000000101, 1761600000000000205),
    (1761600000000000101, 1761600000000000206),
    (1761600000000000102, 1761600000000000200),
    (1761600000000000102, 1761600000000000203),
    (1761600000000000102, 1761600000000000204),
    (1761600000000000102, 1761600000000000205),
    (1761600000000000102, 1761600000000000207),
    (1761600000000000102, 1761600000000000208);

COMMIT;

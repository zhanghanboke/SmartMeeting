-- ============================================================================
-- 智能会议系统（SmartMeeting）数据库建库脚本
-- ----------------------------------------------------------------------------
-- 文件：01_工程源码/SmartMeeting/sql/init_smart_meeting_pro.sql
-- 数据库：smart_meeting_pro（MySQL 9.0，InnoDB，utf8mb4 / utf8mb4_general_ci）
-- 依据：05_过程文档/03_数据模型与建表契约_定稿.md（列名/类型/枚举/索引一字不改）
--
-- 对应需求模块（武汉商学院《面向对象程序设计》期末综合实训 6 个模块）：
--   1. 会议注册模块        -> t_user（会员名称/联系方式/用户类型/会员开始时间/会员结束时间/创建时间）
--   2. 登录模块            -> t_user（member_name 即登录账号、password_hash + salt、last_login_time）
--   3. 会议模块            -> t_meeting（会议号/状态/录制文件/异常中断标记）+ t_meeting_member + t_meeting_event
--   4. 会议用户会员功能    -> t_recharge_order（月 30 天 / 季度 90 天 / 年 120 天，原文如此）+ t_user 会员时间
--   5. 会议纪要模块        -> t_minutes（Whisper 转写文本落库 + 文件路径 minutes/meeting_{会议号}.txt）
--   6. 会议纪要查询        -> t_minutes（title / content / keywords 按词 AND 匹配）
--                            + t_meeting_member（EXISTS 数据隔离：仅本人主持或参加的会议）
--
-- 执行方式（cmd / PowerShell / Git Bash 均可，-p 后交互输入密码或紧跟密码）：
--   "D:/Program Files/MySQL/MySQL Server 9.0/bin/mysql.exe" -uroot -p【本机口令已脱敏，见不入库的 config.local.properties】 ^
--       --default-character-set=utf8mb4 < "01_工程源码/SmartMeeting/sql/init_smart_meeting_pro.sql"
-- 或在 mysql 客户端内：SOURCE 本文件绝对路径;
--
-- 可重复执行：CREATE DATABASE IF NOT EXISTS -> USE -> 关闭外键检查 ->
--             DROP TABLE IF EXISTS（先子表后父表）-> 建 6 张表 -> 恢复外键检查 -> 写入种子。
--
-- 密码存储约定（与 Java 侧 PasswordUtil 一致）：
--   salt          = 16 字节 SecureRandom 的十六进制小写串（32 位 hex 常量）
--   password_hash = SHA-256(salt + 明文密码) 的十六进制小写串（64 位 hex）
--   本脚本用 MySQL 内置函数生成：SHA2(CONCAT(salt, '明文'), 256)
--   —— 与 Java 的 MessageDigest("SHA-256").digest((salt + rawPassword).getBytes(UTF_8))
--      再转十六进制的结果完全一致（见 05_过程文档/04_数据库设计说明.md「验证记录」）。
--
-- 会员有效期口径（写进列注释，业务层每次操作前动态判定）：
--   有效会员 <=> user_type = 'VIP' AND member_end_time > NOW()
--   充值（T = 支付时间，D = 套餐天数）：未到期 -> 结束时间 = 原结束时间 + D（开始时间不变）；
--   首次 / 已到期 -> 开始时间 = T，结束时间 = T + D；订单与用户表更新在同一事务。
--
-- 种子账号（演示用，明文只用于本次演示说明，不入业务表）：
--   demo01 / Demo1234  NORMAL，会员时间 NULL，contact 13500000001
--   vip001 / Vip12345  VIP，member_start_time = NOW()，member_end_time = NOW() + 30 天，contact 13500000002
-- ============================================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `smart_meeting_pro`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

USE `smart_meeting_pro`;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `t_meeting_event`;
DROP TABLE IF EXISTS `t_minutes`;
DROP TABLE IF EXISTS `t_meeting_member`;
DROP TABLE IF EXISTS `t_recharge_order`;
DROP TABLE IF EXISTS `t_meeting`;
DROP TABLE IF EXISTS `t_user`;

-- ----------------------------------------------------------------------------
-- 2.1 t_user 用户/会员信息表
--     注册写 member_name / contact / user_type='NORMAL' / 会员时间 NULL / create_time；
--     member_name 同时是登录账号（不另设 username 列）。
-- ----------------------------------------------------------------------------
CREATE TABLE `t_user` (
  `id`                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '用户ID（主键，自增）',
  `member_name`       VARCHAR(20) NOT NULL                COMMENT '会员名称（登录账号；^[A-Za-z][A-Za-z0-9_]{3,19}$，全库唯一）',
  `password_hash`     CHAR(64)    NOT NULL                COMMENT '密码哈希：hex(SHA-256(salt + 明文密码))，64 位小写十六进制',
  `salt`              CHAR(32)    NOT NULL                COMMENT '随机盐：16 字节随机数的十六进制串（32 位小写 hex）',
  `contact`           VARCHAR(20) NOT NULL                COMMENT '联系方式（11 位手机号）',
  `user_type`         VARCHAR(10) NOT NULL DEFAULT 'NORMAL' COMMENT '用户类型枚举：NORMAL-普通用户 / VIP-会员用户',
  `member_start_time` DATETIME    NULL     DEFAULT NULL    COMMENT '会员开始时间（普通用户为 NULL；首次开通/到期重算时=支付时间）',
  `member_end_time`   DATETIME    NULL     DEFAULT NULL    COMMENT '会员结束时间（普通用户为 NULL；有效会员判定 user_type=VIP AND member_end_time>NOW()）',
  `create_time`       DATETIME    NOT NULL                COMMENT '创建时间（注册时间）',
  `last_login_time`   DATETIME    NULL     DEFAULT NULL    COMMENT '最后登录时间（登录成功时写入）',
  `status`            TINYINT     NOT NULL DEFAULT 1      COMMENT '账号状态：1-正常（本期不做停用，固定写 1）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_member_name` (`member_name`),
  KEY `idx_contact` (`contact`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='用户/会员信息表（注册、登录、会员身份与有效期）';

-- ----------------------------------------------------------------------------
-- 2.2 t_recharge_order 会员充值订单表
--     订单号 = SM + yyyyMMddHHmmss + 4 位随机数字（共 20 位）；
--     套餐固定：MONTH 月会员 30 天 30.00 / QUARTER 季度会员 90 天 68.00 / YEAR 年会员 120 天 198.00。
--     before_end_time / after_start_time / after_end_time 三元组用于审计顺延或重算。
-- ----------------------------------------------------------------------------
CREATE TABLE `t_recharge_order` (
  `id`                BIGINT        NOT NULL AUTO_INCREMENT COMMENT '订单ID（自增主键）',
  `order_no`          VARCHAR(24)   NOT NULL                COMMENT '订单号：SM+yyyyMMddHHmmss+4位随机数字（共20位，唯一）',
  `user_id`           BIGINT        NOT NULL                COMMENT '用户ID（外键 -> t_user.id）',
  `member_name`       VARCHAR(20)   NOT NULL                COMMENT '会员名称（冗余，订单展示用）',
  `member_type`       VARCHAR(16)   NOT NULL                COMMENT '套餐枚举：MONTH-月会员 / QUARTER-季度会员 / YEAR-年会员',
  `member_type_name`  VARCHAR(20)   NOT NULL                COMMENT '套餐中文名：月会员 / 季度会员 / 年会员',
  `duration_days`     INT           NOT NULL                COMMENT '套餐天数：30 / 90 / 120（年会员按原文 120 天）',
  `amount`            DECIMAL(10,2) NOT NULL                COMMENT '金额：30.00 / 68.00 / 198.00',
  `pay_method`        VARCHAR(20)   NOT NULL                COMMENT '支付方式枚举：ALIPAY_SIM-支付宝模拟 / WECHAT_SIM-微信模拟',
  `pay_status`        VARCHAR(10)   NOT NULL DEFAULT 'PAID' COMMENT '支付状态：PAID-已支付（模拟支付成功才落单，取消不落单）',
  `before_end_time`   DATETIME      NULL     DEFAULT NULL   COMMENT '充值前会员结束时间（首次开通为 NULL）',
  `after_start_time`  DATETIME      NOT NULL                COMMENT '充值后会员开始时间（未到期续费=原开始时间；首次/已到期=支付时间）',
  `after_end_time`    DATETIME      NOT NULL                COMMENT '充值后会员结束时间（未到期续费=原结束时间+天数；首次/已到期=支付时间+天数）',
  `create_time`       DATETIME      NOT NULL                COMMENT '下单时间',
  `pay_time`          DATETIME      NOT NULL                COMMENT '支付时间（模拟支付确认时间）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_order_user` (`user_id`, `create_time`),
  CONSTRAINT `fk_order_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='会员充值订单表（月/季/年套餐模拟支付流水与会员时间变更审计）';

-- ----------------------------------------------------------------------------
-- 2.3 t_meeting 会议信息表
--     meeting_no 为 9 位纯数字（^[1-9]\\d{8}$），全库唯一；
--     recording_path 存相对路径 recordings/meeting_{会议号}.mp4；
--     abnormal_flag=1 表示应用启动兜底（ONGOING -> ENDED）恢复的异常中断会议。
-- ----------------------------------------------------------------------------
CREATE TABLE `t_meeting` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '会议ID（自增主键）',
  `meeting_no`        CHAR(9)      NOT NULL                COMMENT '会议号：9位纯数字，正则 ^[1-9]\\d{8}$，全库唯一',
  `title`             VARCHAR(50)  NOT NULL                COMMENT '会议主题（1~50 字符）',
  `host_user_id`      BIGINT       NOT NULL                COMMENT '主持人用户ID（外键 -> t_user.id）',
  `status`            VARCHAR(16)  NOT NULL DEFAULT 'SCHEDULED' COMMENT '会议状态枚举：SCHEDULED-待开始 / ONGOING-进行中 / ENDED-已结束',
  `actual_start_time` DATETIME     NULL     DEFAULT NULL    COMMENT '实际开始时间（主持人开始会议时写入）',
  `actual_end_time`   DATETIME     NULL     DEFAULT NULL    COMMENT '实际结束时间（正常结束或启动兜底时写入）',
  `duration_sec`      INT          NULL     DEFAULT NULL    COMMENT '会议时长（秒）= actual_end_time - actual_start_time',
  `recording_path`    VARCHAR(255) NULL     DEFAULT NULL    COMMENT '录制文件相对路径：recordings/meeting_{会议号}.mp4',
  `recording_size`    BIGINT       NULL     DEFAULT NULL    COMMENT '录制文件字节数（落盘校验时写入）',
  `recording_status`  VARCHAR(16)  NOT NULL DEFAULT 'NONE'  COMMENT '录制状态枚举：NONE-未录制 / RECORDING-录制中 / SAVED-已保存 / FAILED-录制失败',
  `abnormal_flag`     TINYINT      NOT NULL DEFAULT 0       COMMENT '异常中断标记：0-正常 / 1-异常中断（启动兜底置位）',
  `create_time`       DATETIME     NOT NULL                COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_meeting_no` (`meeting_no`),
  KEY `idx_meeting_host` (`host_user_id`),
  KEY `idx_meeting_status` (`status`, `create_time`),
  CONSTRAINT `fk_meeting_host` FOREIGN KEY (`host_user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='会议信息表（会议号、状态机、录制结果、异常中断标记）';

-- ----------------------------------------------------------------------------
-- 2.4 t_meeting_member 会议成员表
--     创建会议时写主持人 1 行（role=HOST），加入会议写 PARTICIPANT 行；
--     (meeting_id, user_id) 唯一保证同账号重复加入幂等；
--     idx_member_user_meeting(user_id, meeting_id) 支撑纪要查询的 EXISTS 数据隔离。
-- ----------------------------------------------------------------------------
CREATE TABLE `t_meeting_member` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '成员记录ID（自增主键）',
  `meeting_id`  BIGINT      NOT NULL                COMMENT '会议ID（外键 -> t_meeting.id）',
  `meeting_no`  CHAR(9)     NOT NULL                COMMENT '会议号（冗余，便于按会议号查询）',
  `user_id`     BIGINT      NOT NULL                COMMENT '用户ID（外键 -> t_user.id）',
  `role`        VARCHAR(16) NOT NULL DEFAULT 'PARTICIPANT' COMMENT '会议角色枚举：HOST-主持人 / PARTICIPANT-参会人',
  `join_time`   DATETIME    NOT NULL                COMMENT '加入时间（主持人=会议创建时间）',
  `leave_time`  DATETIME    NULL     DEFAULT NULL    COMMENT '离开时间（离开会议室时写入，重新加入时清空）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_meeting_user` (`meeting_id`, `user_id`),
  KEY `idx_member_user_meeting` (`user_id`, `meeting_id`),
  KEY `idx_member_meeting_no` (`meeting_no`),
  CONSTRAINT `fk_member_meeting` FOREIGN KEY (`meeting_id`) REFERENCES `t_meeting` (`id`),
  CONSTRAINT `fk_member_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='会议成员表（主持人/参会人与会议的 N:M 关系，兼做纪要查询权限隔离依据）';

-- ----------------------------------------------------------------------------
-- 2.5 t_minutes 会议纪要表
--     与 t_meeting 1:1（meeting_id 唯一、meeting_no 唯一）；
--     content 存转写全文（与 minutes/meeting_{会议号}.txt 一致），LONGTEXT 不参与默认排序/前缀索引；
--     keywords 为逗号分隔关键词，生成时把主持人 + 参会人姓名前置写入（支撑“按参会人姓名查”）。
--     status: PENDING-待生成/生成中 / DONE-已完成 / FAILED-失败（error_msg 记原因，retry_count 记重生成次数）。
-- ----------------------------------------------------------------------------
CREATE TABLE `t_minutes` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '纪要ID（自增主键）',
  `meeting_id`    BIGINT       NOT NULL                COMMENT '会议ID（外键 -> t_meeting.id，1:1 唯一）',
  `meeting_no`    CHAR(9)      NOT NULL                COMMENT '会议号（唯一）',
  `title`         VARCHAR(50)  NOT NULL                COMMENT '会议主题（冗余，查询结果直接展示）',
  `content`       LONGTEXT     NULL     DEFAULT NULL    COMMENT '纪要正文（Whisper 转写全文，含 [hh:mm:ss] 时间戳行）',
  `keywords`      VARCHAR(255) NULL     DEFAULT NULL    COMMENT '关键词（英文逗号分隔；最前面为参会人姓名，供按人名查询命中）',
  `file_path`     VARCHAR(255) NULL     DEFAULT NULL    COMMENT '纪要文本文件相对路径：minutes/meeting_{会议号}.txt',
  `word_count`    INT          NULL     DEFAULT NULL    COMMENT '正文字符数',
  `transcribe_ms` INT          NULL     DEFAULT NULL    COMMENT '转写耗时（毫秒）',
  `model`         VARCHAR(50)  NULL     DEFAULT NULL    COMMENT '转写模型名，如 small',
  `status`        VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT '纪要状态枚举：PENDING-待生成/生成中 / DONE-已完成 / FAILED-失败',
  `error_msg`     VARCHAR(255) NULL     DEFAULT NULL    COMMENT '失败原因（status=FAILED 时写入）',
  `retry_count`   INT          NOT NULL DEFAULT 0       COMMENT '重新生成次数（每次重新生成 +1）',
  `create_time`   DATETIME     NOT NULL                COMMENT '创建时间',
  `update_time`   DATETIME     NOT NULL                COMMENT '更新时间（状态/内容变更时刷新）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_minutes_meeting` (`meeting_id`),
  UNIQUE KEY `uk_minutes_meeting_no` (`meeting_no`),
  KEY `idx_minutes_status` (`status`),
  KEY `idx_minutes_create` (`create_time`),
  CONSTRAINT `fk_minutes_meeting` FOREIGN KEY (`meeting_id`) REFERENCES `t_meeting` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='会议纪要表（转写全文、关键词、文件路径、生成状态与失败重试）';

-- ----------------------------------------------------------------------------
-- 2.6 t_meeting_event 会议事件表（证据链/审计）
--     记录会议全生命周期事件，便于报告与测试核对；故意不设外键，避免清理会议数据时受限。
--     event_type 枚举（大写字符串）：
--       CREATED / JOIN / LEAVE / START / END / RECORD_START / RECORD_STOP / RECORD_FAILED /
--       CAPTURE_FAILED / CAPTURE_DEGRADED / MINUTES_START / MINUTES_DONE / MINUTES_FAILED /
--       LOGIN_OK / LOGIN_FAIL / RECHARGE_OK / RECOVERED
-- ----------------------------------------------------------------------------
CREATE TABLE `t_meeting_event` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '事件ID（自增主键）',
  `meeting_id`  BIGINT       NOT NULL                COMMENT '会议ID（不设外键，便于灵活清理）',
  `meeting_no`  CHAR(9)      NOT NULL                COMMENT '会议号',
  `event_type`  VARCHAR(32)  NOT NULL                COMMENT '事件类型枚举：CREATED/JOIN/LEAVE/START/END/RECORD_START/RECORD_STOP/RECORD_FAILED/CAPTURE_FAILED/CAPTURE_DEGRADED/MINUTES_START/MINUTES_DONE/MINUTES_FAILED/LOGIN_OK/LOGIN_FAIL/RECHARGE_OK/RECOVERED',
  `user_id`     BIGINT       NULL     DEFAULT NULL    COMMENT '触发用户ID（系统事件可为 NULL）',
  `detail`      VARCHAR(500) NULL     DEFAULT NULL    COMMENT '事件说明（如失败原因、恢复信息）',
  `create_time` DATETIME     NOT NULL                COMMENT '事件发生时间',
  PRIMARY KEY (`id`),
  KEY `idx_event_meeting` (`meeting_id`),
  KEY `idx_event_type` (`event_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci
  COMMENT='会议事件表（生命周期与异常证据链，便于测试与报告核对）';

SET FOREIGN_KEY_CHECKS = 1;

-- ----------------------------------------------------------------------------
-- 种子数据：2 个演示账号
--   demo01 / Demo1234  -> NORMAL（会员时间为 NULL）
--   vip001 / Vip12345  -> VIP（member_start_time = NOW()，member_end_time = NOW() + 30 天）
--   盐为固定 32 位十六进制常量（两个账号使用不同盐），password_hash 由 SHA2(CONCAT(salt, 明文), 256) 现场生成。
-- ----------------------------------------------------------------------------
INSERT INTO `t_user`
  (`member_name`, `password_hash`, `salt`, `contact`, `user_type`, `member_start_time`, `member_end_time`, `create_time`, `last_login_time`, `status`)
VALUES
  ('demo01',
   SHA2(CONCAT('a3f1c9e2b7d44506a8c2e1f0b9d34761', 'Demo1234'), 256),
   'a3f1c9e2b7d44506a8c2e1f0b9d34761',
   '13500000001',
   'NORMAL',
   NULL,
   NULL,
   NOW(),
   NULL,
   1),
  ('vip001',
   SHA2(CONCAT('5e7b2d9a4c1f8306f2a9d4c7e1b30862', 'Vip12345'), 256),
   '5e7b2d9a4c1f8306f2a9d4c7e1b30862',
   '13500000002',
   'VIP',
   NOW(),
   DATE_ADD(NOW(), INTERVAL 30 DAY),
   NOW(),
   NULL,
   1);

-- ----------------------------------------------------------------------------
-- 执行完成后的核对查询（可用 SELECT 直接验证）
--   SHOW TABLES;
--   SELECT id, member_name, user_type, member_start_time, member_end_time FROM t_user;
-- ----------------------------------------------------------------------------

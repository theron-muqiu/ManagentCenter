-- v2026.12.8 个人账单模块与隐私/审计增量结构（基于 V1__rbac_schema.sql 基线）

-- 1. 系统表增量：用户隐私密文字段、审计操作枚举范围扩展、记账菜单权限
ALTER TABLE sys_user
  ADD COLUMN phone_cipher VARBINARY(512) DEFAULT NULL,
  ADD COLUMN email_cipher VARBINARY(512) DEFAULT NULL;

ALTER TABLE sys_operation_log DROP CHECK chk_operation_type;
ALTER TABLE sys_operation_log ADD CONSTRAINT chk_operation_type CHECK (operation_type BETWEEN 0 AND 8);

INSERT INTO sys_permission (code, name, type, parent_id, route_path, sort_order, created_at)
SELECT 'menu:finance', '记账管理', 0, NULL, '/finance', 2, UTC_TIMESTAMP(3)
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'menu:finance');

-- 2. 隐私迁移门禁表
CREATE TABLE `privacy_migration_gate` (
  `id` tinyint unsigned NOT NULL DEFAULT '1',
  `state` tinyint unsigned NOT NULL DEFAULT '0',
  `expected_rows` bigint unsigned NOT NULL DEFAULT '0',
  `verified_rows` bigint unsigned NOT NULL DEFAULT '0',
  `updated_at` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_privacy_gate_single` CHECK ((`id` = 1)),
  CONSTRAINT `chk_privacy_gate_state` CHECK ((`state` between 0 and 4))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO privacy_migration_gate (id, state, expected_rows, verified_rows, updated_at)
SELECT 1, 0, 0, 0, NOW(3)
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM privacy_migration_gate WHERE id = 1);

-- 3. 个人账单模块核心表（多钱包、多支付渠道、二级分类、交易与分录）
CREATE TABLE `finance_book` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `owner_user_id` bigint unsigned NOT NULL,
  `name` varchar(64) NOT NULL,
  `currency_code` char(3) NOT NULL DEFAULT 'CNY',
  `timezone` varchar(64) NOT NULL DEFAULT 'Asia/Shanghai',
  `created_at` datetime(3) NOT NULL,
  `updated_at` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_finance_book_owner` (`owner_user_id`),
  CONSTRAINT `fk_finance_book_owner` FOREIGN KEY (`owner_user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `finance_account` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `book_id` bigint unsigned NOT NULL,
  `name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin DEFAULT NULL,
  `name_cipher` varbinary(1024) DEFAULT NULL,
  `name_hmac` binary(32) DEFAULT NULL,
  `account_type` tinyint NOT NULL,
  `opening_balance` decimal(18,2) NOT NULL DEFAULT '0.00',
  `opening_balance_at` datetime(3) NOT NULL,
  `icon` varchar(64) DEFAULT NULL,
  `color` varchar(20) DEFAULT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `remark` varchar(255) DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT '1',
  `version` bigint unsigned NOT NULL DEFAULT '0',
  `created_at` datetime(3) NOT NULL,
  `updated_at` datetime(3) NOT NULL,
  `remark_cipher` varbinary(1024) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_finance_account_name_hmac` (`book_id`,`name_hmac`),
  KEY `idx_finance_account_list` (`book_id`,`status`,`sort_order`,`id`),
  CONSTRAINT `fk_finance_account_book` FOREIGN KEY (`book_id`) REFERENCES `finance_book` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_finance_account_status` CHECK ((`status` in (0,1))),
  CONSTRAINT `chk_finance_account_type` CHECK ((`account_type` in (0,1,2,3)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `finance_category` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `book_id` bigint unsigned NOT NULL,
  `category_type` tinyint NOT NULL,
  `parent_id` bigint unsigned NOT NULL DEFAULT '0',
  `name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  `icon` varchar(64) DEFAULT NULL,
  `color` varchar(20) DEFAULT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `is_system` tinyint NOT NULL DEFAULT '0',
  `status` tinyint NOT NULL DEFAULT '1',
  `version` bigint unsigned NOT NULL DEFAULT '0',
  `created_at` datetime(3) NOT NULL,
  `updated_at` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_finance_category_name` (`book_id`,`category_type`,`parent_id`,`name`),
  KEY `idx_finance_category_tree` (`book_id`,`category_type`,`status`,`sort_order`,`id`),
  CONSTRAINT `fk_finance_category_book` FOREIGN KEY (`book_id`) REFERENCES `finance_book` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_finance_category_status` CHECK ((`status` in (0,1))),
  CONSTRAINT `chk_finance_category_system` CHECK ((`is_system` in (0,1))),
  CONSTRAINT `chk_finance_category_type` CHECK ((`category_type` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `finance_payment_channel` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `book_id` bigint unsigned NOT NULL,
  `name` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  `icon` varchar(64) DEFAULT NULL,
  `color` varchar(20) DEFAULT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `is_system` tinyint NOT NULL DEFAULT '0',
  `status` tinyint NOT NULL DEFAULT '1',
  `version` bigint unsigned NOT NULL DEFAULT '0',
  `created_at` datetime(3) NOT NULL,
  `updated_at` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_finance_channel_name` (`book_id`,`name`),
  KEY `idx_finance_channel_list` (`book_id`,`status`,`sort_order`,`id`),
  CONSTRAINT `fk_finance_channel_book` FOREIGN KEY (`book_id`) REFERENCES `finance_book` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_finance_channel_status` CHECK ((`status` in (0,1))),
  CONSTRAINT `chk_finance_channel_system` CHECK ((`is_system` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `finance_transaction` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `book_id` bigint unsigned NOT NULL,
  `transaction_no` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  `transaction_type` tinyint NOT NULL,
  `amount` decimal(18,2) NOT NULL,
  `category_id` bigint unsigned DEFAULT NULL,
  `from_account_id` bigint unsigned DEFAULT NULL,
  `to_account_id` bigint unsigned DEFAULT NULL,
  `channel_id` bigint unsigned DEFAULT NULL,
  `related_transaction_id` bigint unsigned DEFAULT NULL,
  `occurred_at` datetime(3) NOT NULL,
  `merchant` varchar(128) DEFAULT NULL,
  `remark` varchar(255) DEFAULT NULL,
  `source` tinyint NOT NULL DEFAULT '0',
  `request_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  `deleted_at` datetime(3) DEFAULT NULL,
  `version` bigint unsigned NOT NULL DEFAULT '0',
  `created_at` datetime(3) NOT NULL,
  `updated_at` datetime(3) NOT NULL,
  `merchant_cipher` varbinary(1024) DEFAULT NULL,
  `remark_cipher` varbinary(1024) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_finance_transaction_no` (`book_id`,`transaction_no`),
  UNIQUE KEY `uk_finance_transaction_request` (`book_id`,`request_id`),
  KEY `idx_finance_transaction_list` (`book_id`,`deleted_at`,`occurred_at`,`id`),
  KEY `idx_finance_transaction_type` (`book_id`,`transaction_type`,`deleted_at`,`occurred_at`),
  KEY `idx_finance_transaction_category` (`book_id`,`category_id`,`deleted_at`,`occurred_at`),
  KEY `idx_finance_transaction_related` (`related_transaction_id`),
  KEY `idx_finance_transaction_recycle` (`book_id`,`deleted_at`),
  KEY `fk_finance_transaction_category` (`category_id`),
  KEY `fk_finance_transaction_from` (`from_account_id`),
  KEY `fk_finance_transaction_to` (`to_account_id`),
  KEY `idx_finance_transaction_channel` (`book_id`,`channel_id`,`deleted_at`,`occurred_at`),
  KEY `fk_finance_transaction_channel` (`channel_id`),
  CONSTRAINT `fk_finance_transaction_book` FOREIGN KEY (`book_id`) REFERENCES `finance_book` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_transaction_category` FOREIGN KEY (`category_id`) REFERENCES `finance_category` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_transaction_channel` FOREIGN KEY (`channel_id`) REFERENCES `finance_payment_channel` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_transaction_from` FOREIGN KEY (`from_account_id`) REFERENCES `finance_account` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_transaction_related` FOREIGN KEY (`related_transaction_id`) REFERENCES `finance_transaction` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_transaction_to` FOREIGN KEY (`to_account_id`) REFERENCES `finance_account` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_finance_transaction_accounts` CHECK (((`from_account_id` is null) or (`to_account_id` is null) or (`from_account_id` <> `to_account_id`))),
  CONSTRAINT `chk_finance_transaction_amount` CHECK ((`amount` > 0)),
  CONSTRAINT `chk_finance_transaction_source` CHECK ((`source` in (0,1,2,3,4))),
  CONSTRAINT `chk_finance_transaction_type` CHECK ((`transaction_type` in (0,1,2,3,4)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `finance_transaction_entry` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `book_id` bigint unsigned NOT NULL,
  `transaction_id` bigint unsigned NOT NULL,
  `account_id` bigint unsigned NOT NULL,
  `direction` tinyint NOT NULL,
  `amount` decimal(18,2) NOT NULL,
  `created_at` datetime(3) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_finance_entry_account` (`book_id`,`account_id`,`transaction_id`),
  KEY `idx_finance_entry_transaction` (`transaction_id`),
  KEY `fk_finance_entry_account` (`account_id`),
  CONSTRAINT `fk_finance_entry_account` FOREIGN KEY (`account_id`) REFERENCES `finance_account` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_entry_book` FOREIGN KEY (`book_id`) REFERENCES `finance_book` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_finance_entry_transaction` FOREIGN KEY (`transaction_id`) REFERENCES `finance_transaction` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_finance_entry_amount` CHECK ((`amount` > 0)),
  CONSTRAINT `chk_finance_entry_direction` CHECK ((`direction` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

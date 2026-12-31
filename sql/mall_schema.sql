-- ============================================================
-- 单商户自营商城 + RAG 智能导购/客服 数据库结构
-- 数据库: mall  字符集: utf8mb4
-- 说明: 阶段 1 建业务表；阶段 2/3 使用 knowledge_* / chat_* 表
-- ============================================================

SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS `mall` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `mall`;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `chat_message`;
DROP TABLE IF EXISTS `chat_session`;
DROP TABLE IF EXISTS `knowledge_chunk`;
DROP TABLE IF EXISTS `knowledge_document`;
DROP TABLE IF EXISTS `order_detail`;
DROP TABLE IF EXISTS `orders`;
DROP TABLE IF EXISTS `shopping_cart`;
DROP TABLE IF EXISTS `product_combo_item`;
DROP TABLE IF EXISTS `product_sku`;
DROP TABLE IF EXISTS `product`;
DROP TABLE IF EXISTS `dish_flavor`;
DROP TABLE IF EXISTS `setmeal_dish`;
DROP TABLE IF EXISTS `setmeal`;
DROP TABLE IF EXISTS `dish`;
DROP TABLE IF EXISTS `address_book`;
DROP TABLE IF EXISTS `category`;
DROP TABLE IF EXISTS `employee`;
DROP TABLE IF EXISTS `user`;

-- ----------------------------
-- 员工（沿用苍穹外卖，权限由管理端 JWT 拦截器承担）
-- ----------------------------
CREATE TABLE `employee` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(32) NOT NULL COMMENT '姓名',
  `username` varchar(32) NOT NULL COMMENT '账号',
  `password` varchar(64) NOT NULL COMMENT '密码（MD5）',
  `phone` varchar(11) DEFAULT NULL,
  `sex` varchar(2) DEFAULT NULL,
  `id_number` varchar(18) DEFAULT NULL,
  `status` int NOT NULL DEFAULT 1 COMMENT '状态 0锁定 1启用',
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `create_user` bigint DEFAULT NULL,
  `update_user` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工信息';

-- ----------------------------
-- 用户（openid 语义调整为本地模拟登录标识 mock_{code}）
-- ----------------------------
CREATE TABLE `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `openid` varchar(64) DEFAULT NULL COMMENT '模拟登录标识 mock_{code}',
  `name` varchar(32) DEFAULT NULL,
  `phone` varchar(20) DEFAULT NULL,
  `sex` varchar(2) DEFAULT NULL,
  `id_number` varchar(18) DEFAULT NULL,
  `avatar` varchar(500) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_openid` (`openid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商城用户';

-- ----------------------------
-- 收货地址（沿用）
-- ----------------------------
CREATE TABLE `address_book` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `consignee` varchar(50) NOT NULL,
  `phone` varchar(20) NOT NULL,
  `sex` varchar(2) DEFAULT NULL,
  `province_code` varchar(12) DEFAULT NULL,
  `province_name` varchar(32) DEFAULT NULL,
  `city_code` varchar(12) DEFAULT NULL,
  `city_name` varchar(32) DEFAULT NULL,
  `district_code` varchar(12) DEFAULT NULL,
  `district_name` varchar(32) DEFAULT NULL,
  `detail` varchar(200) NOT NULL,
  `label` varchar(100) DEFAULT NULL,
  `is_default` tinyint(1) DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_address_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收货地址';

-- ----------------------------
-- 分类（type: 1 商品分类 2 组合套餐分类）
-- ----------------------------
CREATE TABLE `category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `type` int DEFAULT NULL COMMENT '1商品分类 2组合套餐分类',
  `name` varchar(64) NOT NULL,
  `sort` int DEFAULT 0,
  `status` int DEFAULT 1 COMMENT '0禁用 1启用',
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `create_user` bigint DEFAULT NULL,
  `update_user` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_category_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品/组合套餐分类';

-- ----------------------------
-- 商品 SPU（替代 dish；组合套餐也是 product，product_type=2）
-- ----------------------------
CREATE TABLE `product` (
  `spu_id` bigint NOT NULL AUTO_INCREMENT COMMENT 'SPU ID / spuId',
  `name` varchar(128) NOT NULL,
  `category_id` bigint NOT NULL,
  `price` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT '展示价/起售价',
  `image` varchar(500) DEFAULT NULL,
  `description` varchar(500) DEFAULT NULL COMMENT '描述（RAG 知识源）',
  `selling_point` varchar(255) DEFAULT NULL COMMENT '卖点（RAG 知识源）',
  `product_type` tinyint NOT NULL DEFAULT 1 COMMENT '1普通商品 2组合套餐',
  `status` int NOT NULL DEFAULT 1 COMMENT '0下架 1上架',
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `create_user` bigint DEFAULT NULL,
  `update_user` bigint DEFAULT NULL,
  PRIMARY KEY (`spu_id`),
  UNIQUE KEY `uk_product_name` (`name`),
  KEY `idx_product_category` (`category_id`),
  KEY `idx_product_type_status` (`product_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品 SPU';

-- ----------------------------
-- 商品 SKU
-- ----------------------------
CREATE TABLE `product_sku` (
  `sku_id` bigint NOT NULL AUTO_INCREMENT COMMENT 'SKU ID / skuId',
  `spu_id` bigint NOT NULL,
  `name` varchar(128) NOT NULL,
  `spec_json` varchar(1000) NOT NULL DEFAULT '{}' COMMENT '规格 JSON',
  `price` decimal(10,2) NOT NULL,
  `stock` int NOT NULL DEFAULT 0,
  `image` varchar(500) DEFAULT NULL,
  `status` int NOT NULL DEFAULT 1 COMMENT '0下架 1上架',
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`sku_id`),
  KEY `idx_sku_spu` (`spu_id`),
  KEY `idx_sku_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品 SKU';

-- ----------------------------
-- 组合套餐明细（替代 setmeal_dish）
-- ----------------------------
CREATE TABLE `product_combo_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `combo_spu_id` bigint NOT NULL COMMENT '组合套餐 SPU',
  `sku_id` bigint NOT NULL COMMENT '组合内商品 SKU',
  `name` varchar(128) DEFAULT NULL COMMENT 'SKU 名称快照',
  `price` decimal(10,2) DEFAULT NULL COMMENT 'SKU 单价快照',
  `copies` int NOT NULL DEFAULT 1 COMMENT '份数',
  PRIMARY KEY (`id`),
  KEY `idx_combo_spu` (`combo_spu_id`),
  KEY `idx_combo_sku` (`sku_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组合套餐明细';

-- ----------------------------
-- 购物车（按 SKU 存储）
-- ----------------------------
CREATE TABLE `shopping_cart` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(128) NOT NULL,
  `image` varchar(500) DEFAULT NULL,
  `user_id` bigint NOT NULL,
  `spu_id` bigint NOT NULL,
  `sku_id` bigint NOT NULL,
  `spec_json` varchar(1000) DEFAULT NULL,
  `number` int NOT NULL DEFAULT 1,
  `amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_cart_user_sku` (`user_id`, `sku_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='购物车';

-- ----------------------------
-- 订单（状态 1待支付 2待发货 3已发货 4已完成 5已取消）
-- ----------------------------
CREATE TABLE `orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `number` varchar(50) NOT NULL,
  `status` int NOT NULL DEFAULT 1 COMMENT '1待支付 2待发货 3已发货 4已完成 5已取消',
  `user_id` bigint NOT NULL,
  `address_book_id` bigint DEFAULT NULL,
  `order_time` datetime DEFAULT NULL,
  `checkout_time` datetime DEFAULT NULL,
  `pay_method` int DEFAULT 1 COMMENT '1模拟微信支付 2模拟支付宝',
  `pay_status` tinyint NOT NULL DEFAULT 0 COMMENT '0未支付 1已支付 2已退款',
  `amount` decimal(10,2) NOT NULL DEFAULT 0.00,
  `remark` varchar(255) DEFAULT NULL,
  `user_name` varchar(64) DEFAULT NULL,
  `phone` varchar(20) DEFAULT NULL,
  `address` varchar(500) DEFAULT NULL,
  `consignee` varchar(64) DEFAULT NULL,
  `cancel_reason` varchar(255) DEFAULT NULL,
  `merchant_cancel_reason` varchar(255) DEFAULT NULL,
  `cancel_time` datetime DEFAULT NULL,
  `estimated_delivery_time` datetime DEFAULT NULL,
  `shipping_type` tinyint NOT NULL DEFAULT 1 COMMENT '1立即发货 0预约发货',
  `receive_time` datetime DEFAULT NULL COMMENT '签收时间',
  `shipping_fee` decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT '运费',
  `shipping_company` varchar(64) DEFAULT NULL,
  `tracking_no` varchar(64) DEFAULT NULL,
  `shipped_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_orders_number` (`number`),
  KEY `idx_orders_user` (`user_id`),
  KEY `idx_orders_status` (`status`),
  KEY `idx_orders_time` (`order_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单';

-- ----------------------------
-- 订单明细（商品 SKU 快照）
-- ----------------------------
CREATE TABLE `order_detail` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `product_id` bigint DEFAULT NULL COMMENT '商品 SPU id',
  `sku_id` bigint DEFAULT NULL COMMENT '商品 SKU id',
  `product_name` varchar(128) DEFAULT NULL,
  `spec_json` varchar(1000) DEFAULT NULL,
  `image` varchar(500) DEFAULT NULL,
  `number` int DEFAULT NULL,
  `amount` decimal(10,2) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_detail_order` (`order_id`),
  KEY `idx_detail_sku` (`sku_id`),
  KEY `idx_detail_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单明细';

-- ----------------------------
-- 知识库文档（阶段 2 使用）
-- ----------------------------
CREATE TABLE `knowledge_document` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(255) NOT NULL,
  `domain` varchar(16) NOT NULL COMMENT 'product/rule',
  `source_type` varchar(32) NOT NULL COMMENT 'rule_file/product_sku',
  `source_id` varchar(64) DEFAULT NULL COMMENT '规则文档为空；商品文档为 skuId',
  `content` longtext NOT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_kdoc_domain` (`domain`, `status`),
  KEY `idx_kdoc_source` (`domain`, `source_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库文档';

-- ----------------------------
-- 知识片段 + 向量（float32 小端序 BLOB，阶段 2 使用）
-- ----------------------------
CREATE TABLE `knowledge_chunk` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `document_id` bigint NOT NULL,
  `domain` varchar(16) NOT NULL,
  `source_id` varchar(64) NOT NULL COMMENT '商品为 skuId；规则为 knowledge_document.id',
  `doc_title` varchar(255) NOT NULL,
  `chunk_index` int NOT NULL DEFAULT 0,
  `content` text NOT NULL,
  `token_count` int NOT NULL DEFAULT 0,
  `embedding` longblob,
  `embedding_model` varchar(64) DEFAULT NULL,
  `embedding_dim` int DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kchunk_doc_idx` (`document_id`, `chunk_index`),
  KEY `idx_kchunk_domain` (`domain`),
  KEY `idx_kchunk_source` (`domain`, `source_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库片段与向量';

-- ----------------------------
-- 对话会话 / 消息（阶段 3 使用）
-- ----------------------------
CREATE TABLE `chat_session` (
  `id` varchar(64) NOT NULL,
  `user_id` bigint NOT NULL,
  `title` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `last_message_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_chat_session_user` (`user_id`, `last_message_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话会话';

CREATE TABLE `chat_message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `session_id` varchar(64) NOT NULL,
  `role` varchar(16) NOT NULL COMMENT 'user/assistant/tool',
  `content` longtext,
  `tool_name` varchar(64) DEFAULT NULL,
  `tool_call_id` varchar(64) DEFAULT NULL,
  `sources_json` text,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_chat_msg_session` (`session_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话消息';

SET FOREIGN_KEY_CHECKS = 1;

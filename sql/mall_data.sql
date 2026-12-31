-- ============================================================
-- 商城演示数据：分类、商品/SKU、组合套餐、管理员、演示用户与订单
-- 管理员：admin / 123456
-- 用户模拟登录：POST /user/user/login {"code":"demo"} -> mock_demo
-- ============================================================
USE `mall`;
SET NAMES utf8mb4;

-- 管理员（密码 123456 的 MD5）
INSERT INTO `employee` (`id`, `name`, `username`, `password`, `phone`, `sex`, `id_number`, `status`, `create_time`, `update_time`, `create_user`, `update_user`)
VALUES (1, '管理员', 'admin', 'e10adc3949ba59abbe56e057f20f883e', '13800000001', '1', '110101199001010011', 1, NOW(), NOW(), 1, 1);

-- 分类：1 商品分类，2 组合套餐分类
INSERT INTO `category` (`id`, `type`, `name`, `sort`, `status`, `create_time`, `update_time`, `create_user`, `update_user`) VALUES
(1, 1, '护肤美妆', 1, 1, NOW(), NOW(), 1, 1),
(2, 1, '食品饮料', 2, 1, NOW(), NOW(), 1, 1),
(3, 1, '家居日用', 3, 1, NOW(), NOW(), 1, 1),
(4, 1, '数码配件', 4, 1, NOW(), NOW(), 1, 1),
(5, 2, '人气组合', 5, 1, NOW(), NOW(), 1, 1),
(6, 2, '超值套装', 6, 1, NOW(), NOW(), 1, 1);

-- 商品 SPU（product_type=1）
INSERT INTO `product` (`spu_id`, `name`, `category_id`, `price`, `image`, `description`, `selling_point`, `product_type`, `status`, `create_time`, `update_time`, `create_user`, `update_user`) VALUES
(1, '敏感肌修护保湿面霜', 1, 129.00, 'https://picsum.photos/seed/cream/600/600',
 '专为敏感肌研发的修护保湿面霜，核心成分为神经酰胺与泛醇（维生素B5），温和不刺激，深层补水保湿，帮助舒缓换季泛红与干燥紧绷，适合干性、敏感性肌肤日常护理。无酒精、无香精、无色素。',
 '敏感肌可用；神经酰胺修护屏障；48小时长效保湿；无酒精无香精', 1, 1, NOW(), NOW(), 1, 1),
(2, '氨基酸温和洁面乳', 1, 79.00, 'https://picsum.photos/seed/cleanser/600/600',
 '氨基酸表活配方，泡沫细腻，温和清洁面部油脂与污垢，洗后不紧绷不假滑。敏感肌、痘肌均可日常使用，pH 值接近肌肤弱酸性。',
 '氨基酸表活；温和不紧绷；敏感肌适用；弱酸性配方', 1, 1, NOW(), NOW(), 1, 1),
(3, '玻尿酸补水保湿面膜', 1, 69.00, 'https://picsum.photos/seed/mask/600/600',
 '多重分子玻尿酸复配，密集补水保湿，改善干燥起皮，晒后舒缓修护。膜布轻薄服帖，精华液清爽不黏腻，适合所有肤质，敏感肌也可使用。',
 '多重玻尿酸；密集补水；轻薄服帖；晒后舒缓', 1, 1, NOW(), NOW(), 1, 1),
(4, '每日坚果礼盒', 2, 89.00, 'https://picsum.photos/seed/nuts/600/600',
 '科学配比六种坚果与果干，独立小包装锁鲜，每日一包补充优质蛋白与膳食纤维，追剧办公健康零食。',
 '六种坚果果干；独立小包；每日一包；健康零食', 1, 1, NOW(), NOW(), 1, 1),
(5, '冷萃精品挂耳咖啡', 2, 59.00, 'https://picsum.photos/seed/coffee/600/600',
 '精选阿拉比卡咖啡豆中度烘焙，坚果与焦糖风味平衡，冷萃工艺保留顺滑口感，热水冲泡三分钟即可享用。',
 '阿拉比卡豆；中度烘焙；坚果焦糖风味；独立锁鲜', 1, 1, NOW(), NOW(), 1, 1),
(6, '蓝牙主动降噪耳机', 4, 299.00, 'https://picsum.photos/seed/headphone/600/600',
 '主动降噪深度 35dB，蓝牙 5.3 稳定连接，单次续航 8 小时，配合充电仓总续航 32 小时，通勤学习沉浸聆听。',
 '35dB主动降噪；蓝牙5.3；32小时续航；低延迟', 1, 1, NOW(), NOW(), 1, 1),
(7, '316不锈钢便携保温杯', 3, 99.00, 'https://picsum.photos/seed/cup/600/600',
 '316 食品级不锈钢内胆，真空锁温 12 小时，杯盖内置茶隔，便携防漏设计，适合通勤与户外使用。',
 '316不锈钢；12小时保温；防漏便携；内置茶隔', 1, 1, NOW(), NOW(), 1, 1);

-- SKU
INSERT INTO `product_sku` (`sku_id`, `spu_id`, `name`, `spec_json`, `price`, `stock`, `image`, `status`, `create_time`, `update_time`) VALUES
(1001, 1, '敏感肌修护保湿面霜 50ml', '{"规格":"50ml"}', 129.00, 100, 'https://picsum.photos/seed/cream/600/600', 1, NOW(), NOW()),
(1002, 1, '敏感肌修护保湿面霜 100ml', '{"规格":"100ml"}', 219.00, 60, 'https://picsum.photos/seed/cream/600/600', 1, NOW(), NOW()),
(1003, 2, '氨基酸温和洁面乳 120ml', '{"规格":"120ml"}', 79.00, 120, 'https://picsum.photos/seed/cleanser/600/600', 1, NOW(), NOW()),
(1004, 2, '氨基酸温和洁面乳 双支装', '{"规格":"120ml*2"}', 139.00, 50, 'https://picsum.photos/seed/cleanser/600/600', 1, NOW(), NOW()),
(1005, 3, '玻尿酸补水保湿面膜 10片装', '{"规格":"10片装"}', 69.00, 200, 'https://picsum.photos/seed/mask/600/600', 1, NOW(), NOW()),
(1006, 3, '玻尿酸补水保湿面膜 20片装', '{"规格":"20片装"}', 119.00, 80, 'https://picsum.photos/seed/mask/600/600', 1, NOW(), NOW()),
(1007, 4, '每日坚果礼盒 30包装', '{"规格":"30包"}', 89.00, 150, 'https://picsum.photos/seed/nuts/600/600', 1, NOW(), NOW()),
(1008, 5, '冷萃精品挂耳咖啡 10包', '{"规格":"10包"}', 59.00, 180, 'https://picsum.photos/seed/coffee/600/600', 1, NOW(), NOW()),
(1009, 6, '蓝牙主动降噪耳机 曜石黑', '{"颜色":"曜石黑"}', 299.00, 80, 'https://picsum.photos/seed/headphone/600/600', 1, NOW(), NOW()),
(1010, 6, '蓝牙主动降噪耳机 云雾白', '{"颜色":"云雾白"}', 299.00, 60, 'https://picsum.photos/seed/headphone/600/600', 1, NOW(), NOW()),
(1011, 7, '316不锈钢便携保温杯 500ml 雾蓝', '{"规格":"500ml","颜色":"雾蓝"}', 99.00, 100, 'https://picsum.photos/seed/cup/600/600', 1, NOW(), NOW());

-- 组合套餐 SPU（product_type=2，同时拥有默认 SKU）
INSERT INTO `product` (`spu_id`, `name`, `category_id`, `price`, `image`, `description`, `selling_point`, `product_type`, `status`, `create_time`, `update_time`, `create_user`, `update_user`) VALUES
(8, '敏感肌修护保湿套装', 5, 259.00, 'https://picsum.photos/seed/set1/600/600',
 '组合包含氨基酸温和洁面乳 120ml、敏感肌修护保湿面霜 50ml、玻尿酸补水保湿面膜 10 片装，一套完成清洁、修护、补水三步护肤，比单买更优惠。',
 '洁面+面霜+面膜三步修护；敏感肌适用；组合更省', 2, 1, NOW(), NOW(), 1, 1),
(9, '元气早餐组合', 6, 129.00, 'https://picsum.photos/seed/set2/600/600',
 '每日坚果礼盒 30 包装搭配冷萃精品挂耳咖啡 10 包，营养早餐与下午茶一次备齐。',
 '坚果+咖啡元气搭配；独立包装；超值组合价', 2, 1, NOW(), NOW(), 1, 1);

INSERT INTO `product_sku` (`sku_id`, `spu_id`, `name`, `spec_json`, `price`, `stock`, `image`, `status`, `create_time`, `update_time`) VALUES
(2001, 8, '敏感肌修护保湿套装', '{"套餐":"默认"}', 259.00, 40, 'https://picsum.photos/seed/set1/600/600', 1, NOW(), NOW()),
(2002, 9, '元气早餐组合', '{"套餐":"默认"}', 129.00, 50, 'https://picsum.photos/seed/set2/600/600', 1, NOW(), NOW());

INSERT INTO `product_combo_item` (`combo_spu_id`, `sku_id`, `name`, `price`, `copies`) VALUES
(8, 1003, '氨基酸温和洁面乳 120ml', 79.00, 1),
(8, 1001, '敏感肌修护保湿面霜 50ml', 129.00, 1),
(8, 1005, '玻尿酸补水保湿面膜 10片装', 69.00, 1),
(9, 1007, '每日坚果礼盒 30包装', 89.00, 1),
(9, 1008, '冷萃精品挂耳咖啡 10包', 59.00, 1);

-- 演示用户（模拟登录 code=demo）
INSERT INTO `user` (`id`, `openid`, `name`, `phone`, `sex`, `create_time`) VALUES
(1, 'mock_demo', 'demo', '13800000000', '1', NOW());

-- 演示收货地址
INSERT INTO `address_book` (`id`, `user_id`, `consignee`, `phone`, `sex`, `province_code`, `province_name`, `city_code`, `city_name`, `district_code`, `district_name`, `detail`, `label`, `is_default`) VALUES
(1, 1, '演示用户', '13800000000', '1', '310000', '上海市', '310100', '上海市', '310115', '浦东新区', '张江路 100 号 8 栋 501', '家', 1);

-- 演示订单（阶段 3 queryOrder / cancelOrder 验收用；均属于 demo 用户）
INSERT INTO `orders` (`id`, `number`, `status`, `user_id`, `address_book_id`, `order_time`, `checkout_time`, `pay_method`, `pay_status`, `amount`, `remark`, `user_name`, `phone`, `address`, `consignee`, `shipping_type`, `shipping_fee`) VALUES
(1, '20250101001', 2, 1, 1, '2025-01-01 10:00:00', '2025-01-01 10:01:00', 1, 1, 129.00, '请尽快发货', 'demo', '13800000000', '上海市上海市浦东新区张江路 100 号 8 栋 501', '演示用户', 1, 0.00),
(2, '20250101002', 2, 1, 1, '2025-01-01 11:00:00', '2025-01-01 11:01:00', 1, 1, 69.00, '演示可取消订单', 'demo', '13800000000', '上海市上海市浦东新区张江路 100 号 8 栋 501', '演示用户', 1, 0.00);

INSERT INTO `order_detail` (`order_id`, `product_id`, `sku_id`, `product_name`, `spec_json`, `image`, `number`, `amount`) VALUES
(1, 1, 1001, '敏感肌修护保湿面霜 50ml', '{"规格":"50ml"}', 'https://picsum.photos/seed/cream/600/600', 1, 129.00),
(2, 3, 1005, '玻尿酸补水保湿面膜 10片装', '{"规格":"10片装"}', 'https://picsum.photos/seed/mask/600/600', 1, 69.00);

ALTER TABLE `employee` AUTO_INCREMENT = 10;
ALTER TABLE `category` AUTO_INCREMENT = 20;
ALTER TABLE `product` AUTO_INCREMENT = 20;
ALTER TABLE `product_sku` AUTO_INCREMENT = 3000;
ALTER TABLE `product_combo_item` AUTO_INCREMENT = 100;
ALTER TABLE `user` AUTO_INCREMENT = 10;
ALTER TABLE `address_book` AUTO_INCREMENT = 10;
ALTER TABLE `orders` AUTO_INCREMENT = 100;
ALTER TABLE `order_detail` AUTO_INCREMENT = 100;

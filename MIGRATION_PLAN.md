# 苍穹外卖 → 单商户自营商城 + RAG 智能导购/客服 迁移计划

> 阶段 0 产出（只读扫描，不写业务代码）。
> 文档中的目标路径以基线导入后的项目根目录 `D:\ZCode_projects\cqwm\` 为准；当前工作区为空，基线导入在阶段 1 第一步执行。

## 0. 基线与环境结论

| 项目 | 结论 |
| --- | --- |
| 工作区扫描结果 | `D:\ZCode_projects\cqwm` 为空目录，无现有源码可扫描；已选择 GitHub 参考实现 `shuhongfan/sky-take-out`（commit `267313f948bba2001fbc497995a39ef61f2c621f`）作为基线，只读拉取到临时目录分析，未复制进工作区 |
| 基线后端路径 | 上游仓库 `sky-take-out/` 子目录：`pom.xml`、`sky-common`、`sky-pojo`、`sky-server` |
| 基线前端 | 上游仓库附 `project-rjwm-admin-vue-ts`（Vue 2 + Element UI 管理后台模板）与 `mp-weixin`（uni-app 小程序）；MVP 验收以 `curl` / Knife4j 后端闭环为准，前端适配作为阶段 1 的收尾项按接口映射同步 |
| Spring Boot 版本 | **2.7.3**（`org.springframework.boot:spring-boot-starter-parent:2.7.3`，根 `pom.xml`），**不升级到 3.x** |
| Java 基准 | 基线按 Java 8 语法/依赖构建；本地 JDK 21 通过 `--release 8`（或 Maven Compiler `source/target=8`）编译，运行兼容性在阶段 1 用 `mvn test` 验证 |
| 现有持久层 | MyBatis 2.2.0 + PageHelper 1.3.0 + Druid 1.2.1 + MySQL；Mapper 同时使用注解（`@Select`）与 XML（`resources/mapper/*.xml`） |
| 现有缓存/鉴权 | Spring Data Redis（`RedisTemplate`）+ JWT 双拦截器（`/admin/**` 与 `/user/**`）+ `BaseContext` ThreadLocal |
| 现有测试 | 基线没有任何 `src/test` 用例；阶段 1 起补单元测试与接口测试，每阶段至少 `mvn test` + `mvn compile` 通过 |
| 基线已知缺陷（阶段 1 一并修正） | ① `ShoppingCartMapper.xml` 的 `updateNumberById` 误把 `amount` 当数量更新；② `admin/OrderController.complete(Long id)` 缺少 `@PathVariable("id")`；③ 下单金额信任客户端、不校验/扣减库存；④ 无测试、密钥/第三方配置为明文占位。以上均不照搬 |
| 范围边界 | 单商户自营商城；模拟支付；不做多商户、真实微信支付、复杂推荐引擎、微服务拆分；不引入 Milvus/Kafka/Nacos 等新中间件 |

### 0.1 RAG 依赖结论（不升级 Boot 2.7.3）

- Spring AI 1.x / 2.x 依赖 Spring Boot 3.x / 4.x 与 Java 17+，**不存在兼容 Spring Boot 2.7.x 的 Spring AI 版本**；强行引入会连带升级 Boot 大版本，违反约束。
- 因此 **不引入 Spring AI**，RAG 与 Function Calling 全部基于现有依赖实现：
  - LLM / Embedding：使用 `spring-boot-starter-web` 自带的 `RestTemplate` + Jackson，调用 OpenAI 兼容协议 `POST {baseUrl}/chat/completions`（支持 `tools`、`stream: true`）与 `POST {baseUrl}/embeddings`；配置项 `sky.ai.*` 从环境变量注入，不提交真实密钥。
  - 流式输出：服务端用 Spring MVC `SseEmitter` 推送；调用上游流式接口用 `RestTemplate.execute` + `HttpURLConnection` 按行读取 `data:` 帧，不引入 WebFlux/Spring AI。
  - Function Calling：新增自定义注解 `@AiTool` / `@AiToolParam`（位于 `com.sky.ai.tool`）+ `ToolRegistry` 扫描 Spring Bean，生成 OpenAI `tools` JSON Schema；不使用任何 Agent 框架。
  - 向量存储：使用 **内存向量索引 + MySQL `knowledge_chunk.embedding` LONGBLOB 持久化**，对外抽象 `RetrievalService`（检索引擎）与 `VectorStore`（向量存储 SPI）。原因：项目现有 Redis 为普通 `spring-data-redis` 接入，不假设具备 RediSearch/Redis Vector 模块；MySQL 已在依赖内，零新增中间件。后续替换为 Redis Stack Vector / Milvus 只需新增 `VectorStore` 实现。
  - BM25 关键词召回：MySQL `LIKE` 候选召回 + Java 内存 BM25 打分（中文按连续汉字二元组切分、英文/数字按小写词切分），不引入 Lucene。
  - 新增 Maven 依赖：**0 个**（测试用 `spring-boot-starter-test` 基线已有）。

## 1. 参照 CRUD 模板（新增模块必须复刻的链路）

| 层 | 文件路径（基线导入后位于工作区根目录） | 上游仓库对应路径 | 必须复刻的约定 |
| --- | --- | --- | --- |
| Controller | `sky-server/src/main/java/com/sky/controller/admin/DishController.java` | `sky-take-out/sky-server/src/main/java/com/sky/controller/admin/DishController.java` | `@RestController` + `@RequestMapping("/admin/xxx")` + `@Api`/`@ApiOperation`；方法返回 `Result<T>`；分页返回 `Result<PageResult>`；`@Slf4j` 记录入参；写操作后清理/刷新缓存 |
| Service 接口 | `sky-server/src/main/java/com/sky/service/DishService.java` | `sky-take-out/sky-server/src/main/java/com/sky/service/DishService.java` | 接口方法用业务语义命名：`saveWithFlavor`、`pageQuery`、`deleteBatch`、`getByIdWithFlavor`、`updateWithFlavor`、`list`、`startOrStop` |
| Service 实现 | `sky-server/src/main/java/com/sky/service/impl/DishServiceImpl.java` | `sky-take-out/sky-server/src/main/java/com/sky/service/impl/DishServiceImpl.java` | `@Service`；`@Autowired` 字段注入；`@Transactional` 标注多表写操作；DTO→Entity 用 `BeanUtils.copyProperties` 或 `@Builder`；业务失败抛 `BaseException` 子类 |
| Mapper 接口 | `sky-server/src/main/java/com/sky/mapper/DishMapper.java` | 同路径 | `@Mapper`；分页方法返回 `Page<XxxVO>`；主表方法在接口中，关联表另有 `DishFlavorMapper`；写方法标注 `@AutoFill(OperationType.INSERT/UPDATE)` |
| Mapper XML | `sky-server/src/main/resources/mapper/DishMapper.xml`（关联表：`DishFlavorMapper.xml`） | 同路径 | `namespace` 指向 Mapper 全限定名；动态 SQL 用 `<set>/<if>/<where>/<foreach>`；`useGeneratedKeys="true" keyProperty="id"`；`resultType` 写全限定类名或别名 |
| 分页 | 由 `PageHelper.startPage(page, pageSize)` + `Page<XxxVO>`，控制器返回 `new PageResult(page.getTotal(), page.getResult())` | 同 | 不发明新分页结构 |
| 自动填充 | `sky-server/src/main/java/com/sky/annotation/AutoFill.java`、`sky-server/src/main/java/com/sky/aspect/AutoFillAspect.java`、`sky-common/src/main/java/com/sky/constant/AutoFillConstant.java` | 同路径 | `createTime/updateTime/createUser/updateUser` 由切面写入，新表沿用这些审计列 |
| 统一返回 | `sky-common/src/main/java/com/sky/result/Result.java`、`sky-common/src/main/java/com/sky/result/PageResult.java` | 同路径 | `Result.code`：1 成功、0 失败；`msg` 错误信息；`data` 载荷；**所有新增接口返回 `Result<T>`** |
| 异常体系 | `sky-common/src/main/java/com/sky/exception/BaseException.java`、`sky-server/src/main/java/com/sky/handler/GlobalExceptionHandler.java` | 同路径 | 新增异常一律继承 `BaseException`（如 `StockNotEnoughException`、`ChatSessionNotFoundException`），由 `GlobalExceptionHandler` 统一转换为 `Result.error(msg)` |
| POJO 风格 | `sky-pojo/src/main/java/com/sky/entity/Dish.java`、`dto/DishDTO.java`、`dto/DishPageQueryDTO.java`、`vo/DishVO.java` | 同路径 | Entity/DTO/VO 分离；Lombok `@Data`，Entity/VO 追加 `@Builder @NoArgsConstructor @AllArgsConstructor` 与 `Serializable`；字段保留中文行注释 |
| 配置风格 | `sky-server/src/main/resources/application.yml`、`application-dev.yml`、`sky-server/src/main/java/com/sky/config/WebMvcConfiguration.java` | 同路径 | 自定义配置统一前缀 `sky.*`；拦截器与 Swagger 分组在 `WebMvcConfiguration` 注册；新增管理端接口位于 `com.sky.controller.admin`，用户端位于 `com.sky.controller.user` 以进入对应 Knife4j 分组 |

**改造时的模板选择**：`ProductController` / `ProductService` / `ProductServiceImpl` / `ProductMapper` / `ProductMapper.xml` 完整复刻 `Dish*` 链路；`Combo*` 完整复刻 `Setmeal*` 链路；SKU 关联操作复刻 `DishFlavorMapper` / `SetmealDishMapper` 的“主表 + 关联表批量删插”模式；`ChatController` / `RetrievalController` 仍使用 `Result<T>` 与 `BaseException` 体系，仅 SSE 成功响应按 `text/event-stream` 输出。

## 2. 字段映射总表（外卖 → 商城）

### 2.1 Entity / 数据表字段映射

| 源对象.源字段 | 目标对象.目标字段 | 迁移规则 |
| --- | --- | --- |
| `AddressBook` 全部字段：`id,userId,consignee,phone,sex,provinceCode,provinceName,cityCode,cityName,districtCode,districtName,detail,label,isDefault` | `AddressBook` 同名字段 | 全部保留，收货地址语义不变 |
| `Category.type`（1 菜品分类 / 2 套餐分类） | `Category.type`（1 商品分类 / 2 套餐分类） | 字段名不变，枚举语义调整；1 用于普通商品 SPU，2 用于组合套餐 SPU |
| `Category` 其余字段：`id,name,sort,status,createTime,updateTime,createUser,updateUser` | `Category` 同名字段 | 全部保留；`updateTime` 实际由 `CategoryServiceImpl` 手动维护，改造时保持同一写法 |
| `Dish.id` | `Product.spuId`（列 `product.spu_id`） | 主键改名为 `spu_id`，值延续自增 |
| `Dish.name` | `Product.name` | 保留 |
| `Dish.categoryId` | `Product.categoryId` | 保留，指向 `category.id` 且为商品分类 |
| `Dish.price` | `Product.price` | 保留为 SPU 展示/起售价；每次 SKU 增删改后重算为该 SPU 上架 SKU 的最低价；下单以 SKU 价格为准 |
| `Dish.image` | `Product.image` | 保留 |
| `Dish.description` | `Product.description` | 保留，字段长度扩为 `VARCHAR(500)`，作为 RAG 商品知识源之一 |
| `Dish.status`（0 停售 1 起售） | `Product.status`（0 下架 1 上架） | 枚举值不变，语义改名；使用新常量 `ProductStatusConstant`，不复用 `StatusConstant` 的“起售”语义词 |
| `Dish.createTime/updateTime/createUser/updateUser` | `Product` 同名字段 | 保留，走 `@AutoFill` |
| （新增） | `Product.productType`（列 `product_type`） | 1 普通商品，2 组合套餐；组合套餐统一落在 `product` 表，以复用购物车/订单 SKU 链路 |
| （新增） | `Product.sellingPoint`（列 `selling_point`） | 卖点文案，RAG 商品知识文档必选片段 |
| `DishFlavor.id` | `ProductSku.skuId`（列 `product_sku.sku_id`） | 原口味选项行迁移为独立 SKU 行，主键重新自增 |
| `DishFlavor.dishId` | `ProductSku.spuId`（列 `spu_id`） | 外键指向 `product.spu_id` |
| `DishFlavor.name`（口味名称，如“辣度”） | `ProductSku.name`（列 `name`） | 原口味名并入 SKU 展示名，如 `Dish.name + " " + DishFlavor.name`；不再保留“口味”实体 |
| `DishFlavor.value`（JSON 数组，如 `["不辣","微辣"]`） | `ProductSku.specJson`（列 `spec_json`） | 数组逐个取值展开为多条 SKU；每条 SKU 的 `spec_json` 为 JSON 对象 `{"<口味名>":"<取值>"}`，如 `{"辣度":"微辣"}`；前端与订单只透传 `specJson` |
| （新增，因原 DishFlavor 无价格/库存） | `ProductSku.price`、`ProductSku.stock`、`ProductSku.image`、`ProductSku.status`、`ProductSku.createTime`、`ProductSku.updateTime` | `price` 新写入；历史数据迁移时取所属 `Dish.price`；`stock` 迁移默认 0，由管理端 SKU 管理补录；`image` 迁移取所属 `Dish.image`；`status` 迁移取所属 `Dish.status`；时间沿用批次迁移时间。**新建/编辑走管理端 `ProductSkuDTO`，不再从口味推导** |
| `Setmeal.id` | `Product.spuId`（`product.product_type = 2`） | 套餐并入商品表，作为组合套餐 SPU |
| `Setmeal.categoryId/name/price/status/description/image/createTime/updateTime/createUser/updateUser` | `Product` 同名字段 | 全部保留；`status` 语义改为 0 下架 / 1 上架；组合套餐另在 `product_sku` 维护一条默认 SKU 用于加购 |
| （新增，组合套餐默认 SKU） | `ProductSku`：`name = Product.name`、`specJson = {"套餐":"默认"}`、`price = Product.price`、`stock = ComboDTO.stock` | 每个组合套餐恰好一条默认 SKU；`ComboDTO.skuId` 回传该 SKU，购物车/订单按 `skuId` 购买组合套餐 |
| `SetmealDish.id` | `ComboItem.id`（表 `product_combo_item.id`） | 主键保留自增 |
| `SetmealDish.setmealId` | `ComboItem.comboSpuId`（列 `combo_spu_id`） | 指向 `product.spu_id`（`product_type = 2`） |
| `SetmealDish.dishId` | `ComboItem.skuId`（列 `sku_id`） | 由“套餐含菜品”改为“组合含 SKU” |
| `SetmealDish.name` | `ComboItem.name` | 保留为组合内 SKU 名称快照 |
| `SetmealDish.price` | `ComboItem.price` | 保留为组合内 SKU 单价快照 |
| `SetmealDish.copies` | `ComboItem.copies` | 保留为组合内 SKU 份数 |
| `ShoppingCart.id/name/image/userId/number/amount/createTime` | `ShoppingCart` 同名字段 | 保留 |
| `ShoppingCart.dishId` | `ShoppingCart.skuId`（列 `sku_id`） | 购物车唯一商品标识；普通商品与组合套餐都按 SKU 加购 |
| `ShoppingCart.setmealId` | `ShoppingCart.spuId`（列 `spu_id`） | 指向所属 SPU，便于展示与“再来一单”回填；组合套餐同样填其 `spu_id` |
| `ShoppingCart.dishFlavor` | `ShoppingCart.specJson`（列 `spec_json`） | 加购时从 `product_sku.spec_json` 复制快照，不再接收客户端口味参数 |
| `OrderDetail.id/orderId/number/amount/image` | `OrderDetail` 同名字段 | 保留；`amount` 为 `sku 单价 × number` 快照 |
| `OrderDetail.name` | `OrderDetail.productName`（列 `product_name`） | 重命名，返回体只出现 `productName`，不出现 `dishName` |
| `OrderDetail.dishId` | `OrderDetail.productId`（列 `product_id`） | 重命名为 SPU 标识 `spuId` |
| `OrderDetail.setmealId` | `OrderDetail.productId`（列 `product_id`） | 组合套餐已并入 `product`，与 `dishId` 合并为同一列；不再有 `setmealId` |
| `OrderDetail.dishFlavor` | `OrderDetail.specJson`（列 `spec_json`） | 重命名，存下单时 SKU 规格 JSON 快照 |
| （新增） | `OrderDetail.skuId`（列 `sku_id`） | 必填，指向 `product_sku.sku_id`；订单详情验收核心字段 |
| `Orders` 基础字段：`id,number,userId,addressBookId,orderTime,checkoutTime,payMethod,payStatus,amount,remark,userName,phone,address,consignee,cancelReason,cancelTime` | `Orders` 同名字段 | 保留；`payMethod` 语义改为 1 模拟微信支付 / 2 模拟支付宝（均不调真实渠道）；`amount` 改为服务端按 SKU 实时价 + 运费计算 |
| `Orders.status` 旧枚举（1 待付款 / 2 待接单 / 3 已接单 / 4 派送中 / 5 已完成 / 6 已取消 / 7 退款） | `Orders.status` 新枚举（1 待支付 / 2 待发货 / 3 已发货 / 4 已完成 / 5 已取消） | 新常量类 `OrderStatusConstant`；存量数据映射：1→1、2→2、3→2、4→3、5→4、6→5、7→5 且 `payStatus=2`。退款不再占订单状态，由 `payStatus=2` 表达 |
| `Orders.payStatus`（0 未支付 / 1 已支付 / 2 退款） | `Orders.payStatus`（0 未支付 / 1 已支付 / 2 已退款） | 枚举值不变，常量类 `PayStatusConstant` |
| `Orders.rejectionReason` | `Orders.merchantCancelReason`（列 `merchant_cancel_reason`） | 商家拒单/取消原因，语义从“拒单”调整为“商家取消并退款原因” |
| `Orders.estimatedDeliveryTime` | `Orders.estimatedDeliveryTime`（列 `estimated_delivery_time`） | 保留为预计送达时间 |
| `Orders.deliveryStatus`（1 立即送出 / 0 选择具体时间） | `Orders.shippingType`（列 `shipping_type`，1 立即发货 / 0 预约发货） | 重命名并调整枚举语义 |
| `Orders.deliveryTime`（送达时间） | `Orders.receiveTime`（列 `receive_time`，签收时间） | 重命名；订单完成时写入 |
| `Orders.packAmount`（打包费） | `Orders.shippingFee`（列 `shipping_fee`，运费） | 重命名；金额由服务端按 `sky.shop.shipping-fee` 配置计算，忽略客户端传入值 |
| `Orders.tablewareNumber`（餐具数量） | 删除（无商城对应字段） | 实体字段、DTO 字段、`orders` 列一并移除 |
| `Orders.tablewareStatus`（餐具数量状态） | 删除（无商城对应字段） | 实体字段、DTO 字段、`orders` 列一并移除 |
| （新增） | `Orders.shippingCompany`（列 `shipping_company`）、`Orders.trackingNo`（列 `tracking_no`）、`Orders.shippedTime`（列 `shipped_time`） | 商家发货时写入；`queryOrder` 工具返回的物流信息来自这三列与状态/签收时间 |
| `User.openid`（微信唯一标识） | `User.openid`（列 `openid`） | 字段名保留，语义改为“模拟登录标识”：`POST /user/user/login` 用 `code` 生成本地 `openid = "mock_" + code`，不再请求微信接口 |
| `User.name/phone/sex/idNumber/avatar/createTime` | `User` 同名字段 | 保留 |
| `Employee` 全部字段（`id,username,name,password,phone,sex,idNumber,status,createTime,updateTime,createUser,updateUser`） | `Employee` 同名字段 | 全部保留；权限仍由既有 JWT 管理端拦截器承担，不新增 RBAC 表 |

### 2.2 DTO 字段映射

| 源 DTO.源字段 | 目标 DTO.目标字段 | 迁移规则 |
| --- | --- | --- |
| `CategoryDTO.id,type,name,sort` | `CategoryDTO` 同名字段 | 保留，`type` 注释改为 1 商品分类 / 2 套餐分类 |
| `CategoryPageQueryDTO.page,pageSize,name,type` | 同名字段 | 保留，`type` 语义同上 |
| `DataOverViewQueryDTO.begin,end` | 同名字段 | 保留 |
| `EmployeeDTO.id,username,name,phone,sex,idNumber` | 同名字段 | 保留 |
| `EmployeeLoginDTO.username,password` | 同名字段 | 保留 |
| `EmployeePageQueryDTO.name,page,pageSize` | 同名字段 | 保留 |
| `GoodsSalesDTO.name,number` | 同名字段 | 保留，`name` 为商品名 |
| `OrdersCancelDTO.id,cancelReason` | 同名字段 | 保留，`cancelReason` 为取消/商家取消原因 |
| `OrdersConfirmDTO.id,status` | 删除（无对应 DTO） | 商城去掉“接单”环节，由 `POST /admin/order/ship/{id}` 直接发货；`OrdersConfirmDTO.java` 移除 |
| `OrdersDTO` 全部字段（`id,number,status,userId,addressBookId,orderTime,checkoutTime,payMethod,amount,remark,userName,phone,address,consignee,orderDetails`） | `OrdersDTO` 同名字段 | 保留；`orderDetails` 内元素改用新版 `OrderDetail`（`productName/productId/skuId/specJson`） |
| `OrdersPageQueryDTO.page,pageSize,number,phone,status,beginTime,endTime,userId` | 同名字段 | 保留，`status` 使用新枚举 |
| `OrdersPaymentDTO.orderNumber,payMethod` | 同名字段 | 保留，用于模拟支付 |
| `OrdersRejectionDTO.id,rejectionReason` | `OrdersRejectionDTO.id,merchantCancelReason` | 仅重命名原因字段 |
| `OrdersSubmitDTO.addressBookId,payMethod,remark,estimatedDeliveryTime,deliveryStatus,tablewareNumber,tablewareStatus,packAmount,amount` | `OrdersSubmitDTO.addressBookId,payMethod,remark,estimatedDeliveryTime,shippingType,tablewareNumber(删除),tablewareStatus(删除),shippingFee,amount` | `deliveryStatus`→`shippingType`；`packAmount`→`shippingFee`（服务端重算并覆盖）；`amount` 保留但服务端按实时 SKU 价重算；`tablewareNumber/tablewareStatus` 删除 |
| `PasswordEditDTO` 全部字段 | 同名字段 | 保留（`oldPassword,newPassword`） |
| `DishDTO.id,name,categoryId,price,image,description,status,flavors` | `ProductDTO.spuId,name,categoryId,price,image,description,status,skus` + 新增 `sellingPoint`、`productType`（固定 1） | `id`→`spuId`；`flavors`→`skus: List<ProductSkuDTO>`；新增卖点 `sellingPoint`。`ProductSkuDTO` 字段：`skuId,spuId,name,specJson,price,stock,image,status` |
| `DishPageQueryDTO.page,pageSize,name,categoryId,status` | `ProductPageQueryDTO.page,pageSize,name,categoryId,status,productType` | 前五项保留；`categoryId` 类型统一为 `Long`；新增 `productType` 过滤（普通商品固定 1） |
| `SetmealDTO.id,categoryId,name,price,status,description,image,setmealDishes` | `ComboDTO.spuId,categoryId,name,price,status,description,image,items` + 新增 `skuId`、`stock` | `id`→`spuId`；`setmealDishes`→`items: List<ComboItemDTO>`（`comboSpuId,skuId,name,price,copies`）；`stock` 写入组合默认 SKU；`ComboDTO.productType` 固定 2 |
| `SetmealPageQueryDTO.page,pageSize,name,categoryId,status` | `ComboPageQueryDTO.page,pageSize,name,categoryId,status` | 保留，`categoryId` 统一为 `Long` |
| `ShoppingCartDTO.dishId,setmealId,dishFlavor` | `ShoppingCartDTO.skuId` | `dishId`→`skuId`；`setmealId` 删除（组合套餐也用其默认 `skuId` 加购）；`dishFlavor` 删除（服务端从 SKU 读取规格快照） |
| `UserLoginDTO.code` | `UserLoginDTO.code` | 保留，语义改为模拟登录码：`openid = "mock_" + code` |
| （新增）`OrdersShipDTO.shippingCompany,trackingNo` | — | 管理端发货入参；`trackingNo` 为空时服务端生成 `MOCK` + 时间戳 |
| （新增）`ChatRequest.sessionId,message,retrievalEnabled` | — | `/user/chat/stream` 入参；`sessionId` 为空则新建会话；`retrievalEnabled=false` 用于验收“关闭检索” |
| （新增）`RetrievalRequest.query,topK,domain` | — | `/internal/retrieval/search` 入参；`domain` 仅允许 `product` / `rule`，`topK` 默认 5、上限 20 |

### 2.3 VO 字段映射

| 源 VO.源字段 | 目标 VO.目标字段 | 迁移规则 |
| --- | --- | --- |
| `DishVO.id,name,categoryId,price,image,description,status,updateTime,categoryName,flavors` | `ProductVO.spuId,name,categoryId,price,image,description,status,updateTime,categoryName,skus` + 新增 `sellingPoint,productType` | `id`→`spuId`；`flavors`→`skus: List<ProductSkuVO>`（`skuId,spuId,name,specJson,price,stock,image,status`） |
| `SetmealVO.id,categoryId,name,price,status,description,image,updateTime,categoryName,setmealDishes` | `ComboVO.spuId,categoryId,name,price,status,description,image,updateTime,categoryName,items` + 新增 `skuId,stock` | `id`→`spuId`；`setmealDishes`→`items: List<ComboItemVO>` |
| `DishItemVO.name,copies,image,description` | `ComboItemVO.productName,copies,image,description` + 新增 `skuId,specJson,price` | `name`→`productName`；新增字段来自组合内 SKU |
| `DishOverViewVO.sold,discontinued` | `ProductOverViewVO.onSale,offShelf` | 重命名，统计 `product_type=1` 的上架/下架数 |
| `SetmealOverViewVO.sold,discontinued` | `ComboOverViewVO.onSale,offShelf` | 重命名，统计 `product_type=2` 的上架/下架数 |
| `OrderVO.orderDishes,orderDetailList` | `OrderVO.orderItems,orderDetailList` | `orderDishes`→`orderItems`（商品摘要字符串，格式 `productName(specJson) x number`）；`orderDetailList` 元素使用新版 `OrderDetail`（含 `productName/productId/skuId/specJson`） |
| `OrderStatisticsVO.toBeConfirmed,confirmed,deliveryInProgress` | `OrderStatisticsVO.pendingShipment,shipped,completed` + 新增 `pendingPayment` | 待发货/已发货/已完成统计，状态值取 `OrderStatusConstant` |
| `OrderPaymentVO.nonceStr,paySign,timeStamp,signType,packageStr` | 删除全部 5 个微信预支付字段；`OrderPaymentVO` 改为 `orderNumber,payStatus,payMethod,payTime,tradeNo` | 模拟支付返回：`tradeNo = "MOCKPAY" + orderNumber`，`payStatus = 1`，`payTime = 当前时间` |
| `OrderSubmitVO.id,orderNumber,orderAmount,orderTime` | 同名字段 | 保留 |
| `OrderReportVO` 全部字段、`TurnoverReportVO` 全部字段、`SalesTop10ReportVO` 全部字段、`UserReportVO` 全部字段、`BusinessDataVO` 全部字段、`OrderOverViewVO` 全部字段 | 同名字段 | 保留；`SalesTop10ReportVO.nameList` 语义为商品名列表，`GoodsSalesDTO` 查询改从 `order_detail.product_name` 聚合 |
| `EmployeeLoginVO.id,userName,name,token`、`UserLoginVO.id,openid,token` | 同名字段 | 保留 |

### 2.4 新常量类（只新增，不改既有常量语义）

| 新常量类（`sky-common/src/main/java/com/sky/constant/`） | 常量 |
| --- | --- |
| `ProductStatusConstant` | `ON_SALE = 1`、`OFF_SHELF = 0` |
| `ProductTypeConstant` | `NORMAL = 1`、`COMBO = 2` |
| `OrderStatusConstant` | `PENDING_PAYMENT = 1`、`PENDING_SHIPMENT = 2`、`SHIPPED = 3`、`COMPLETED = 4`、`CANCELLED = 5` |
| `PayStatusConstant` | `UN_PAID = 0`、`PAID = 1`、`REFUNDED = 2` |
| `ChatConstant` | `SESSION_KEY_PREFIX = "chat:session:"`、`MAX_ROUNDS = 10`、`SESSION_TTL_HOURS = 24` |
| `RetrievalDomainConstant` | `PRODUCT = "product"`、`RULE = "rule"` |

## 3. Controller 改造清单

### 3.1 管理端 Controller

| 基线 Controller / 端点 | 改造后 Controller / 端点 | 处理方式 |
| --- | --- | --- |
| `admin/CategoryController`：POST `/admin/category`、GET `/page`、DELETE ``、PUT ``、POST `/status/{status}`、GET `/list` | 保留同名同路径 | 仅把 `type` 语义改为 1 商品分类 / 2 套餐分类；删除分类前校验 `product` 占用 |
| `admin/CommonController`：POST `/admin/common/upload` | 保留路径 | 删除阿里云 OSS 实现，改存本地 `sky.upload.dir`（默认 `./uploads/`），通过 `/uploads/**` 静态映射访问；仍返回 `Result<String>` 相对 URL |
| `admin/DishController`：POST `/admin/dish`、GET `/page`、DELETE ``、GET `/{id}`、PUT ``、GET `/list`、POST `/status/{status}` | `admin/ProductController`：POST `/admin/product`、GET `/page`、DELETE ``、GET `/{spuId}`、PUT ``、GET `/list`、POST `/status/{status}` | 菜品模块整体改为商品模块；`ids` 为 `spuId` 列表；`id` 参数改名 `spuId`；新增 SKU 管理端点：POST `/admin/product/sku`（新增 SKU）、PUT `/admin/product/sku`（改价/库存/规格）、DELETE `/admin/product/sku/{skuId}`、POST `/admin/product/sku/status/{status}?skuId=`；商品下架时联动下架包含其 SKU 的组合套餐，复刻原“停售菜品联动停售套餐” |
| `admin/SetmealController`：POST `/admin/setmeal`、GET `/page`、DELETE ``、GET `/{id}`、PUT ``、POST `/status/{status}` | `admin/ComboController`：POST `/admin/combo`、GET `/page`、DELETE ``、GET `/{spuId}`、PUT ``、POST `/status/{status}` | 套餐改为“组合套餐”；底层写 `product`（`product_type=2`）+ 默认 `product_sku` + `product_combo_item`；`ids` 为 `spuId` 列表；`id` 参数改名 `spuId`；删除前校验无订单引用 |
| `admin/EmployeeController`：login/logout/POST/page/status/{status}/GET `{id}`/PUT | 保留同名同路径 | 不改逻辑；密码仍 MD5（基线一致），不引入新加密体系 |
| `admin/OrderController`：GET `/conditionSearch`、GET `/statistics`、GET `/details/{id}`、PUT `/confirm`、PUT `/rejection`、PUT `/cancel`、PUT `/delivery/{id}`、PUT `/complete/{id}` | 保留 `/conditionSearch`、`/statistics`、`/details/{id}`、`/cancel`、`/complete/{id}`；`PUT /confirm` → `PUT /admin/order/ship/{id}`（发货，body `OrdersShipDTO`）；`PUT /rejection` → `PUT /admin/order/reject`（商家拒单/取消，body 改传 `merchantCancelReason`）；`PUT /delivery/{id}` 删除（派送动作合并进发货） | 状态机：发货 2→3 并写物流字段；完成 3→4 写 `receiveTime`；取消/拒单允许状态 1/2，回补库存，已支付则 `payStatus=2`；`complete/{id}` 修正为 `@PathVariable("id") Long id` |
| `admin/ReportController`：GET `/turnoverStatistics`、`/userStatistics`、`/ordersStatistics`、`/top10`、`/export` | 保留同名同路径 | 查询表沿用 `orders`/`order_detail`；`top10` 的 SQL 从 `order_detail` 按 `product_name` 聚合；Excel 导出表头改为“商品名称/销量” |
| `admin/ShopController`：PUT `/{status}`、GET `/status` | 保留同名同路径 | 语义改为“商城营业状态”（1 营业 / 0 维护），仍存 Redis `SHOP_STATUS` |
| `admin/WorkSpaceController`：GET `/businessData`、`/overviewOrders`、`/overviewDishes`、`/overviewSetmeals` | 保留 `/businessData`、`/overviewOrders`；`/overviewDishes` → `/overviewProducts`；`/overviewSetmeals` → `/overviewCombos` | 分别返回 `ProductOverViewVO` 与 `ComboOverViewVO`；其余统计复用新订单状态 |
| `notify/PayNotifyController`：`/notify/paySuccess` | 删除 | 模拟支付在 `/user/order/payment` 内同步完成，不再接收微信回调 |

### 3.2 用户端 Controller

| 基线 Controller / 端点 | 改造后 Controller / 端点 | 处理方式 |
| --- | --- | --- |
| `user/AddressBookController`：GET `/list`、POST ``、GET `/{id}`、PUT ``、PUT `/default`、DELETE ``、GET `/default` | 保留同名同路径 | 逻辑不变，仍按 `BaseContext.getCurrentId()` 隔离用户 |
| `user/CategoryController`：GET `/user/category/list` | 保留同名同路径 | `type` 语义改为 1 商品分类 / 2 套餐分类 |
| `user/DishController`：GET `/user/dish/list?categoryId` | `user/ProductController`：GET `/user/product/list?categoryId`、GET `/user/product/{spuId}`、GET `/user/product/search?keyword=` | 列表只返回上架商品及其上架 SKU；详情返回 `ProductVO` 含 `skus`；`/user/dish/**` 移除 |
| `user/SetmealController`：GET `/user/setmeal/list?categoryId`、GET `/user/setmeal/dish/{id}` | `user/ComboController`：GET `/user/combo/list?categoryId`、GET `/user/combo/items/{spuId}` | 返回上架组合套餐及其组合明细 `ComboItemVO`（含 `skuId/productName/specJson/copies`） |
| `user/ShoppingCartController`：POST `/add`、GET `/list`、DELETE `/clean`、POST `/sub` | 保留 `/user/shoppingCart` 及 4 个端点路径 | 请求体统一为 `{ "skuId": ... }`；`add` 校验 SPU 与 SKU 均上架后按 `skuId` 合并数量/新增；`sub` 数量减 1，减到 0 删除；列表返回含 `skuId/spuId/specJson` 的购物车项 |
| `user/OrderController`：POST `/submit`、PUT `/payment`、GET `/historyOrders`、GET `/orderDetail/{id}`、PUT `/cancel/{id}`、POST `/repetition/{id}`、GET `/reminder/{id}` | 保留 `/submit`、`/payment`、`/historyOrders`、`/orderDetail/{id}`、`/cancel/{id}`、`/repetition/{id}`；GET `/reminder/{id}` → GET `/user/order/remindShipment/{id}`（提醒发货） | `submit`：事务内按 SKU 实时价重算金额，执行 `UPDATE product_sku SET stock = stock - #{number} WHERE sku_id = #{skuId} AND status = 1 AND stock >= #{number}`，影响行数≠1 抛 `StockNotEnoughException` 回滚；优惠/运费只信服务端。`payment`：模拟支付，校验归属与状态 1，写 `payStatus=1`、`checkoutTime`、状态 2，返回新版 `OrderPaymentVO`。`cancel`：仅状态 1/2 可取消，回补库存，已支付置 `payStatus=2`。`repetition`：按订单明细的 `skuId` 重新加购（跳过已下架 SKU 并返回提示）。`remindShipment`：仅状态 2 可调用，经 WebSocket 通知管理端（事件类型 2 = 提醒发货） |
| `user/ShopController`：GET `/user/shop/status` | 保留同名同路径 | 返回商城营业状态 |
| `user/UserController`：POST `/user/user/login` | 保留同名同路径 | 移除微信 `jscode2session` 调用；`code` 非空即可登录，`openid = "mock_" + code`，用户不存在则自动注册；仍签发既有 `JwtProperties.userSecretKey` JWT |

### 3.3 新增 Controller

| Controller | 端点 | 说明 |
| --- | --- | --- |
| `admin/KnowledgeController` | POST `/admin/knowledge/import`（multipart：`file`、可选 `title`）、GET `/admin/knowledge/page`、DELETE `/admin/knowledge/{id}`、POST `/admin/knowledge/rebuild` | 导入 md/txt 规则文档并切分向量化；分页查询知识文档；删除文档同时删 chunk 与向量；重建全部商品知识库与规则向量索引。全部返回 `Result<T>` |
| `internal/RetrievalController` | POST `/internal/retrieval/search` | 入参 `RetrievalRequest(query, topK, domain)`；返回 `Result<List<RetrievedChunk>>`；请求头 `X-Internal-Token` 与 `sky.rag.internal-token` 一致，否则抛 `BaseException` 子类 `InternalAuthException` 返回 `Result.error` |
| `user/ChatController` | POST `/user/chat/stream`（produces `text/event-stream`）、GET `/user/chat/history?sessionId={id}` | SSE 导购/客服对话；历史消息按当前登录用户校验会话归属后返回 `Result<List<ChatMessageVO>>` |

## 4. 数据库表设计（新表 + 改造表）

### 4.1 改造后的既有表（最终结构）

| 表 | 操作 | 最终列（仅列关键列，审计列沿用基线风格） |
| --- | --- | --- |
| `category` | 保留 | `id, type(1商品分类/2套餐分类), name, sort, status, create_time, update_time, create_user, update_user` |
| `address_book` | 保留 | 基线全部列不变 |
| `employee` | 保留 | 基线全部列不变 |
| `user` | 保留 | 基线全部列不变；`openid` 写模拟登录标识 |
| `product`（替代 `dish`） | 新建 + 迁移 | `spu_id BIGINT PK AUTO_INCREMENT, name VARCHAR(128) NOT NULL, category_id BIGINT NOT NULL, price DECIMAL(10,2) NOT NULL, image VARCHAR(500), description VARCHAR(500), selling_point VARCHAR(255), product_type TINYINT NOT NULL DEFAULT 1, status INT NOT NULL DEFAULT 1, create_time, update_time, create_user, update_user`；索引 `idx_product_category(category_id)`、`idx_product_type_status(product_type,status)`、唯一键 `uk_product_name(name)` |
| `product_sku` | 新建 + 迁移 | `sku_id BIGINT PK AUTO_INCREMENT, spu_id BIGINT NOT NULL, name VARCHAR(128) NOT NULL, spec_json VARCHAR(1000) NOT NULL DEFAULT '{}', price DECIMAL(10,2) NOT NULL, stock INT NOT NULL DEFAULT 0, image VARCHAR(500), status INT NOT NULL DEFAULT 1, create_time, update_time`；索引 `idx_sku_spu(spu_id)`、`idx_sku_status(status)`；库存扣减条件更新走 `sku_id` 主键 |
| `product_combo_item`（替代 `setmeal_dish`） | 新建 + 迁移 | `id BIGINT PK AUTO_INCREMENT, combo_spu_id BIGINT NOT NULL, sku_id BIGINT NOT NULL, name VARCHAR(128), price DECIMAL(10,2), copies INT NOT NULL DEFAULT 1`；索引 `idx_combo_spu(combo_spu_id)`、`idx_combo_sku(sku_id)`；组合套餐本体在 `product(product_type=2)`，不再单独建 `setmeal` 表 |
| `shopping_cart` | 改造 | `id, name, image, user_id, spu_id, sku_id, spec_json, number, amount, create_time`；索引 `idx_cart_user_sku(user_id, sku_id)`；移除 `dish_id, setmeal_id, dish_flavor` |
| `orders` | 改造 | 保留基线通用列，新增 `shipping_fee DECIMAL(10,2) NOT NULL DEFAULT 0.00, shipping_type TINYINT NOT NULL DEFAULT 1, merchant_cancel_reason VARCHAR(255), receive_time DATETIME, shipping_company VARCHAR(64), tracking_no VARCHAR(64), shipped_time DATETIME`；移除 `pack_amount, tableware_number, tableware_status, delivery_status, rejection_reason, delivery_time`；索引 `idx_orders_user(user_id)`、`idx_orders_number(number)`、`idx_orders_status(status)` |
| `order_detail` | 改造 | `id, order_id, product_id, sku_id, product_name VARCHAR(128), spec_json VARCHAR(1000), image VARCHAR(500), number INT, amount DECIMAL(10,2)`；索引 `idx_detail_order(order_id)`、`idx_detail_sku(sku_id)`；移除 `name, dish_id, setmeal_id, dish_flavor` |

### 4.2 新增表

| 表 | 用途 | 列与约束 |
| --- | --- | --- |
| `knowledge_document` | 规则/商品知识文档主表 | `id BIGINT PK AUTO_INCREMENT, title VARCHAR(255) NOT NULL, domain VARCHAR(16) NOT NULL COMMENT 'product/rule', source_type VARCHAR(32) NOT NULL COMMENT 'rule_file/product_sku', source_id VARCHAR(64) DEFAULT NULL COMMENT '规则文档为空；商品文档为 skuId', content LONGTEXT NOT NULL, status TINYINT NOT NULL DEFAULT 1, create_time, update_time`；索引 `idx_kdoc_domain(domain,status)`、`idx_kdoc_source(domain,source_id)` |
| `knowledge_chunk` | 切分后的知识片段 + 向量持久化 | `id BIGINT PK AUTO_INCREMENT, document_id BIGINT NOT NULL, domain VARCHAR(16) NOT NULL, source_id VARCHAR(64) NOT NULL COMMENT '商品为 skuId；规则为 knowledge_document.id', doc_title VARCHAR(255) NOT NULL, chunk_index INT NOT NULL, content TEXT NOT NULL, token_count INT NOT NULL DEFAULT 0, embedding LONGBLOB DEFAULT NULL COMMENT 'float32 小端序向量', embedding_model VARCHAR(64), embedding_dim INT, create_time, update_time`；唯一键 `uk_kchunk_doc_idx(document_id, chunk_index)`、索引 `idx_kchunk_domain(domain)`、`idx_kchunk_source(domain, source_id)` |
| `chat_session` | 对话会话 | `id VARCHAR(64) PK COMMENT 'UUID sessionId', user_id BIGINT NOT NULL, title VARCHAR(255), create_time, update_time, last_message_time`；索引 `idx_chat_session_user(user_id, last_message_time)` |
| `chat_message` | 对话消息持久化 | `id BIGINT PK AUTO_INCREMENT, session_id VARCHAR(64) NOT NULL, role VARCHAR(16) NOT NULL COMMENT 'user/assistant/tool', content LONGTEXT, tool_name VARCHAR(64), tool_call_id VARCHAR(64), sources_json TEXT, create_time`；索引 `idx_chat_msg_session(session_id, id)`。Redis 仅缓存最近 N 轮上下文，MySQL 保存全量历史 |

### 4.3 初始化数据（`sql/` 下新建）

- `sql/mall_schema.sql`：上表全部 DDL（先清空旧 `dish/setmeal` 相关表，按新结构建表）。
- `sql/mall_data.sql`：管理员 `admin/123456`；分类（护肤、彩妆、零食、数码、人气组合等）；至少 6 个商品 SPU / 10 个 SKU，其中必须包含“敏感肌保湿面霜”（SKU 的 `description/selling_point/spec_json` 明确写出敏感肌、保湿、神经酰胺等词，支撑阶段 2 验收）；2 个组合套餐；3 篇规则文档（退换货政策、物流说明、优惠规则）对应 `knowledge_document` 与切分后的 `knowledge_chunk`（向量由启动重建任务生成）。
- 规则知识库另以 `sky-server/src/main/resources/knowledge/*.md` 提供原文；`KnowledgeBootstrap` 在 `knowledge_document` 中 `domain='rule'` 记录数为 0 时自动导入，并在 `sky.rag.bootstrap-enabled=true` 时重建商品知识库索引。

## 5. RAG 技术设计

### 5.1 配置项（`application.yml` 的 `sky.rag` / `sky.ai`，密钥用环境变量）

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `sky.ai.base-url` | `${AI_BASE_URL:https://api.openai.com/v1}` | OpenAI 兼容 API 根地址 |
| `sky.ai.api-key` | `${AI_API_KEY:}` | 为空时进入“离线演示模式”：本地哈希向量 + 模板化回答，不调用外部 LLM |
| `sky.ai.chat-model` | `${AI_CHAT_MODEL:gpt-4o-mini}` | 对话模型 |
| `sky.ai.embedding-model` | `${AI_EMBEDDING_MODEL:text-embedding-3-small}` | 向量模型；离线模式使用 `local-hash-256` |
| `sky.ai.chat-timeout-ms` / `embedding-timeout-ms` | `60000` / `15000` | HTTP 超时 |
| `sky.rag.internal-token` | `${RAG_INTERNAL_TOKEN:mall-rag-internal}` | `/internal/**` 请求头校验 |
| `sky.rag.top-k` | `5` | 默认召回数 |
| `sky.rag.candidate-multiplier` | `3` | dense/sparse 各路候选数 = `topK × 3` |
| `sky.rag.chunk-size` / `chunk-overlap` | `400` / `80`（字符） | 规则文档按 Markdown 标题优先切分，超长再按字符滑动窗口切分；商品每个 SKU 至少 1 个 chunk |
| `sky.rag.dense-weight` / `sparse-weight` | `0.6` / `0.4` | RRF 加权 |
| `sky.rag.rrf-k` | `60` | RRF 平滑常数 |
| `sky.rag.min-dense-score` | `0.20` | 稠密召回的余弦相似度阈值 |
| `sky.rag.min-fused-score` | `0.30` | 融合后归一化分数阈值 |
| `sky.rag.bootstrap-enabled` | `true` | 启动时自动导入规则并重建商品索引 |
| `sky.shop.shipping-fee` | `0.00` | MVP 默认包邮，服务端计算运费 |
| `sky.upload.dir` | `${UPLOAD_DIR:./uploads}` | 本地图片上传目录 |

### 5.2 知识库构建

- **商品知识库（`domain=product`）**：`ProductKnowledgeIndexer` 读取所有 `product.status=1` 且 `sku.status=1` 的记录，按 SKU 拼接文本：
  `商品名称：{product.name} {sku.name}` / `SKU编号：{skuId}` / `分类：{categoryName}` / `价格：{sku.price}` / `规格：{specJson}` / `卖点：{product.sellingPoint}` / `描述：{product.description}`。
  每个 SKU 生成一条 `knowledge_document`（`source_type='product_sku'`, `source_id=skuId`, `title=product.name`），切分后写入 `knowledge_chunk`（`source_id=skuId`, `doc_title=product.name`, `chunk_index` 从 0 递增），embedding 写 `embedding` BLOB。
- **规则知识库（`domain=rule`）**：`KnowledgeImportService` 接收 md/txt（UTF-8），解析标题（`# 一级标题` 或文件名），按标题 + 长度切分，每个 chunk 保存 `document_id`、`source_id=String.valueOf(documentId)`、`docTitle`、`chunkIndex`。预置规则：
  - `退换货政策.md`：七天无理由（签收次日起 7 日内、商品完好不影响二次销售）、拆封后不支持无理由退货的例外、质量问题退货运费商家承担、退款时效 1–3 个工作日原路退回。
  - `物流说明.md`：48 小时内发货、满 99 元包邮（默认包邮配置下文案以运营说明为准）、模拟物流单号规则、发货后状态查询。
  - `优惠规则.md`：组合套餐价与单品价关系、优惠不叠加、退款按实付金额计算。
- **索引更新**：管理端新增/修改/删除商品、SKU 或上下架后，调用 `KnowledgeIndexService.reindexProduct(spuId)` 重建该 SPU 下全部 SKU 文档与向量并刷新内存索引；规则文档导入/删除同步更新；`POST /admin/knowledge/rebuild` 全量重建。业务写事务与索引重建分离，索引异常记录日志不回滚商品操作，管理端可手动 rebuild 修复。
- **向量持久化格式**：`float[dim]` 按小端序 `ByteBuffer` 写入 `LONGBLOB`；启动时 `InMemoryVectorStore` 读取所有 `embedding_dim > 0` 且 `domain` 启用的 chunk 构建 `Map<Long, float[]>`（chunkId → vector），支持按 domain 过滤；`VectorStore` SPI 方法：`upsert(chunks)`, `deleteByDocumentIds(ids)`, `deleteBySource(domain, sourceId)`, `search(queryVector, domain, limit)`。

### 5.3 混合检索链路

`HybridRetrievalServiceImpl implements RetrievalService`，统一入口：

```text
List<RetrievedChunk> search(String query, int topK, String domain)
```

1. 校验 `query` 非空、`domain ∈ {product, rule}`、`topK` 归一化到 `[1, 20]`。
2. 若知识库为空 / 对应 domain 无 chunk：直接返回空列表。
3. **Dense 召回**：`EmbeddingClient.embed(query)` → `VectorStore.search(vector, domain, topK × 3)`，按余弦相似度降序，过滤 `similarity < min-dense-score`，得到 `D_dense`。
   - 在线模式调用 `POST /embeddings`（`model=sky.ai.embedding-model`）；离线模式 `HashingEmbeddingClient` 对查询/文档生成 256 维 L2 归一化哈希 n-gram 向量（中文 2-3 gram + 英文小写词），保证无外网密钥也可跑通。
4. **Sparse / BM25 召回**：`TextTokenizer` 切词（连续汉字取二元组、英文数字按 `[a-z0-9]+` 小写切分、去停用词）→ 取前 8 个词项 → `KnowledgeChunkMapper.searchByKeywords(domain, terms)` 用 `content LIKE '%term%' OR ...` 做 MySQL 候选召回 → 在 Java 中对候选集按 Okapi BM25（`k1=1.5, b=0.75`，IDF 与 avgdl 基于当前 domain 全量 chunk 统计缓存）打分，过滤 `score <= 0`，降序得到 `D_sparse`。
5. **RRF 融合**：对每个候选 chunk 计算
   `rrf = denseWeight/(rrfK + rankDense) + sparseWeight/(rrfK + rankSparse)`（未出现在某一路时该项为 0）；
   归一化 `score = rrf / ((denseWeight + sparseWeight) / (rrfK + 1))`，值域 `[0,1]`；过滤 `score < min-fused-score`；按 `score` 降序截取 `topK`。
6. 返回 `RetrievedChunk { content, sourceId, score, domain, docTitle, chunkIndex }`：商品 chunk 的 `sourceId=skuId`，规则 chunk 的 `sourceId=knowledge_document.id`；`docTitle`、`chunkIndex` 同时回传，满足可追溯要求。

### 5.4 检索接口契约

```http
POST /internal/retrieval/search
X-Internal-Token: <sky.rag.internal-token>
Content-Type: application/json

{ "query": "有没有适合敏感肌的保湿面霜", "topK": 3, "domain": "product" }
```

```json
{
  "code": 1,
  "msg": null,
  "data": [
    {
      "content": "商品名称：敏感肌修护保湿面霜 ...",
      "sourceId": "1001",
      "score": 0.91,
      "domain": "product",
      "docTitle": "敏感肌修护保湿面霜",
      "chunkIndex": 0
    }
  ]
}
```

### 5.5 对话存储与 SSE 协议

- Redis key：`chat:session:{sessionId}`，值为最近 `MAX_ROUNDS=10` 轮（20 条 user/assistant 消息）JSON 列表，TTL 24 小时；每次请求后裁剪为最近 10 轮。MySQL `chat_session` / `chat_message` 保存全量消息与来源。
- `POST /user/chat/stream` 请求体：`{ "sessionId": "可选", "message": "用户问题", "retrievalEnabled": true }`，请求头 `authentication: <用户JWT>`。响应 `text/event-stream`，事件：
  - `event: session` → `{"sessionId":"..."}`
  - `event: sources` → `{"retrieval":[{"domain":"product","sourceId":"1001","docTitle":"...","chunkIndex":0}],"tools":["queryOrder"]}`
  - `event: delta` → `{"content":"增量文本"}`（多次）
  - `event: done` → `{"sessionId":"...","finishReason":"stop"}`
  - `event: error` → `{"message":"..."}`（随后结束流）
- `GET /user/chat/history?sessionId={id}`：校验会话属于当前用户，按 `id ASC` 返回 `Result<List<ChatMessageVO>>`（含 `role/content/sources/toolName/createTime`）。

### 5.6 智能导购 / 客服 Agent

**工具注册（`com.sky.ai.tool`）**：自定义 `@AiTool(name, description)`、`@AiToolParam(description, required)`；`ToolRegistry` 在启动时扫描所有 Spring Bean 的 `@AiTool` 方法，反射生成 OpenAI `tools` JSON Schema，并由 `ToolInvoker` 统一执行（执行前把 `userId` 写入 `BaseContext`，保证工具内 `BaseContext.getCurrentId()` 与普通请求一致，流式异步线程也安全）。

| 工具名 | 方法 | 权限/约束 | 返回 |
| --- | --- | --- | --- |
| `queryOrder` | `OrderTools.queryOrder(String orderId)` | 只读；`orderId` 兼容订单号（如 `20250101001`）或订单主键；只允许查询当前用户自己的订单 | 订单号、状态文本、金额、支付状态、商品行（`productName/specJson/number/amount`）、收货信息、物流信息（`shippingCompany/trackingNo/shippedTime/receiveTime`） |
| `cancelOrder` | `OrderTools.cancelOrder(String orderId, String reason)` | 写操作；仅订单归属当前用户且状态 ∈ {待支付(1), 待发货(2)} 时允许；复用 `OrderService.userCancelById`，事务内回补库存、已支付置 `payStatus=2` | `{success, orderNumber, status, refunded, message}`；状态不允许时返回 `success=false` 与明确原因，不抛未处理异常 |
| `searchProductByKeyword` | `ProductTools.searchProductByKeyword(String keyword, Long categoryId)` | 只读；只查上架 SPU + 上架 SKU；`keyword` 匹配 `product.name / product.description / product.selling_point / product_sku.name`，`categoryId` 可空；最多返回 10 条 | `List<ProductSearchItem>`（`spuId, skuId, name, specJson, price, stock, categoryId`） |

**消息组装顺序（每次请求）**：

1. **System prompt**（固定约束原文）：
   > 你是商城的导购与客服助手。商品推荐只能基于下方检索到的商品片段，不得编造商品名、价格、功效。规则回答必须标注来源文档标题。涉及订单状态、物流、取消订单时必须调用工具，禁止在工具返回之前对订单状态做任何断言；工具结果与你的推测冲突时以工具结果为准。每条商品结论后用 `[来源: skuId=xxx]` 标注，每条规则结论后用 `[来源: docTitle=xxx]` 标注。若下方没有可用商品/规则片段，涉及商品或规则的部分必须回答“知识库中暂无相关信息”，不得自由发挥。
2. **RAG 上下文**：`retrievalEnabled=true` 时分别对 `domain=product`、`domain=rule` 调用 `RetrievalService.search(message, 4, domain)`，仅注入通过阈值的片段：`【商品片段 skuId=...】content` / `【规则片段 docTitle=... chunkIndex=...】content`；为空则注入“（对应知识库暂无命中片段）”。`retrievalEnabled=false` 时两路上下文都为空，并写入“知识库中暂无相关信息”。
3. **工具列表**：`ToolRegistry` 生成的 `tools` 数组（每轮请求动态传入，**不写入 system prompt**，避免与模型上下文混淆）。
4. **历史对话**：Redis `chat:session:{sessionId}` 最近 10 轮 + 本次 user 消息。

**执行流程（SSE 流式 + 工具安全）**：

1. 鉴权取 `userId`；校验/创建 session（归属校验失败抛 `ChatSessionNotFoundException`）；保存 user 消息到 MySQL 与 Redis。
2. 检索：按 5.4 获取两域片段（`retrievalEnabled=false` 时跳过，结果为空）。
3. 意图判定：`OrderIntentDetector` 基于订单号正则（`\d{11}`）、关键词（订单/物流/发货/取消/查单/order）判断是否存在订单/物流/取消意图；`cancel` 类意图要求明确“取消订单”。
4. **工具规划轮（非流式）**：把 system + 上下文 + 历史 + user 消息 + `tools` 发给 LLM（`stream=false`）。若返回 `tool_calls`，依次经 `ToolInvoker` 执行（最多 3 轮工具调用循环），把 `role=tool` 结果追加到消息；**该轮模型输出的普通 content 一律不向前端发送**，因此不存在“工具返回前断言订单状态”的窗口。
5. **强制工具兜底**：若第 4 步未产生任何 `tool_calls` 但第 3 步判定为订单意图，则走确定性路由：`cancel` 关键词 → `cancelOrder`（从句子提取订单号与原因），否则 → `queryOrder`；若提取不到订单号，直接流式回复“请提供订单号”，不猜订单状态。
6. **无工具且无检索结果硬门禁**：若未调用工具、且 `retrievalEnabled=false`（或两域检索结果均为空）、且不是纯问候（“你好/在吗”等白名单），不调用 LLM，直接输出固定文本 `知识库中暂无相关信息`。
7. **最终回答流式输出**：把工具结果（若有）与固定“回答要求”消息追加到最后，调用 LLM `stream=true`（此轮不再传 `tools`，避免重复调用），逐帧解析 `choices[0].delta.content`，通过 `SseEmitter` 发 `event: delta`。离线演示模式（未配置 `AI_API_KEY`）不发外部请求：用确定性模板把检索片段按序拼成“推荐/规则摘要 + 来源标注”，或把工具结果格式化为订单/取消结果，并在涉及商品/规则且无命中时输出固定拒绝文本。
8. **来源后校验**：流结束时服务端检查已输出文本：
   - 有检索片段但回答未出现 `[来源:`：追加来源尾注（商品 `[来源: skuId=...]`，规则 `[来源: docTitle=...]`）；
   - 调用了工具但未出现来源：追加 `[来源: tool=queryOrder]` / `[来源: tool=cancelOrder]`；
   - 对回答中出现的 `[来源: ...]` 解析校验，只保留本次真实检索/工具调用集合内的标识，非法标识不追加。
9. 保存 assistant 消息（含 `sources_json`）到 MySQL，更新 Redis 最近轮次，发 `event: done` 并 `emitter.complete()`；任何异常发 `event: error` 后 complete，记录日志。

**验收映射**：

| 验收问题 | 期望链路 | 关键保证 |
| --- | --- | --- |
| “帮我查一下订单 20250101001 的状态” | 订单意图 → `queryOrder` → 流式总结 | 工具返回前不流式输出任何模型 content；订单状态来自 `orders` 表 |
| “这款面霜敏感肌能用吗” | 商品检索 → 商品片段 → 回答带 `[来源: skuId=1001]` | 只引用命中 SKU 的 `description/selling_point/spec_json` |
| “拆封退货” | 规则检索 → 退换货条款 chunk → 回答带 `[来源: docTitle=退换货政策]` | 只引用命中规则片段，不编造条款 |
| 关闭检索 / 知识库为空时问商品问题 | 第 6 步硬门禁 | 固定回复 `知识库中暂无相关信息`，不调用 LLM 自由生成 |

## 6. 分阶段实施与验收

### 阶段 1：业务域迁移

1. 将上游基线后端（`pom.xml` + 三个模块 + `sql` 地基）导入工作区根目录；移除 `.idea`、课程资料、第三方真实密钥；新增 Maven Wrapper 或本地 Maven 执行构建。
2. 完成 `sql/mall_schema.sql`、`sql/mall_data.sql`；新增常量类与异常类（`StockNotEnoughException`、`ProductNotOnSaleException`、`InternalAuthException`、`ChatSessionNotFoundException` 等，均继承 `BaseException`）。
3. 按映射表改造 `sky-pojo`（Entity/DTO/VO），新增商品、SKU、组合套餐类；`sky-common` 只新增常量/异常/工具，不改既有常量语义。
4. 管理端：`ProductController/Service/Mapper/XML`（复刻 Dish 链路 + SKU 管理）、`ComboController/Service/Mapper/XML`（复刻 Setmeal 链路）、Order/WorkSpace/Report/Common 改造、移除 WeChat Pay / OSS / 百度地图依赖代码与配置。
5. 用户端：商品/组合浏览、SKU 购物车、订单提交（实时计价 + 原子扣库存）、模拟支付、取消/完成（回补库存）、再来一单、提醒发货、模拟登录。
6. 验收命令（Knife4j 或 curl）：`管理员登录 → 创建分类 → 创建商品（含 SKU）→ 用户模拟登录 → 加购（传 skuId）→ 下单 → 模拟支付 → 查询订单详情`；确认订单详情 JSON 中出现 `productName/productId/skuId/specJson`，不出现 `dishName/setmealId/dishFlavor`；库存扣减与取消回补用 SQL 断言。
7. `mvn test`（至少 `mvn compile`）通过，输出新增/修改文件清单。

### 阶段 2：RAG 基础设施

1. 建立 `knowledge_document` / `knowledge_chunk` 表与 Mapper/XML；实现切分器、`EmbeddingClient`（在线 + 本地哈希离线模式）、`InMemoryVectorStore`、`HybridRetrievalServiceImpl`、`TextTokenizer`/BM25、RRF 融合、`RetrievalController` 与内部 Token 拦截器、`KnowledgeController`、`KnowledgeBootstrap`。
2. 验收接口：`POST /internal/retrieval/search`（`domain=product`，query“有没有适合敏感肌的保湿面霜”，topK=3）返回 3 条 `domain=product` 且 `sourceId` 为真实 `skuId`；`domain=rule`，query“拆封后还能退吗”返回退换货政策 chunk 且 `docTitle=退换货政策`；关停/删除知识库后返回空数组。
3. 单元测试：切分、tokenizer、BM25、RRF 融合、向量编解码、空库行为；`mvn test` 通过并列出文件清单。

### 阶段 3：智能导购 / 客服 Agent

1. 实现 `ChatController`、`ChatSessionService`（Redis 最近 N 轮 + MySQL 全量）、`ChatAgentService`、`LlmClient`（OpenAI 兼容 HTTP：tools 规划 + stream 输出）、`ToolRegistry`/`ToolInvoker`/`@AiTool`、3 个业务工具、`OrderIntentDetector`、来源后校验、离线演示模式。
2. 验收四条对话（见 5.6 表）：真实/离线模式均满足工具先行、来源标注、无命中固定拒答；关闭检索（`retrievalEnabled=false`）问商品问题时返回 `知识库中暂无相关信息`。
3. 单元测试：工具注册 Schema、状态机取消校验、订单归属校验、无检索硬门禁、来源标注后校验、SSE 事件顺序（用 mock `LlmClient` 与 `SseEmitter` 捕获）；`mvn test` 通过并列出文件清单。

## 7. 待确认项（阶段 1 开始前）

1. 是否确认以 `shuhongfan/sky-take-out`（commit `267313f`）后端作为本工作区基线并在阶段 1 第一步导入（工作区当前为空）。
2. 是否确认 RAG 采用“内存向量 + MySQL LONGBLOB、OpenAI 兼容 REST + 自定义 `@AiTool`”方案（不引入 Spring AI、不升级 Boot 2.7.3）；真实 LLM 密钥由环境变量提供，未配置时启用离线演示模式。
3. 是否确认组合套餐统一按 `product(product_type=2)` + 默认 SKU + `product_combo_item` 建模，购物车/订单全部按 `skuId` 闭环。

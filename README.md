# 自营商城系统（Mall）

由《苍穹外卖》多模块工程迁移而来的**单商户自营商城**，并预留 RAG 智能导购/客服链路（阶段 2、3 实施）。

- 基线：`shuhongfan/sky-take-out`（commit `267313f`）
- 改造方案：[MIGRATION_PLAN.md](MIGRATION_PLAN.md)
- 当前进度：**阶段 1（业务域迁移）、阶段 2（RAG 知识库 + 混合检索）、阶段 3（智能导购/客服 Agent）均已完成**。

## 模块结构

| 模块 | 说明 |
| --- | --- |
| `sky-common` | 统一返回 `Result<T>`、异常、常量、JWT、上下文 |
| `sky-pojo` | Entity / DTO / VO（商品 SPU/SKU、组合套餐、订单、购物车等） |
| `sky-server` | Controller → Service → Mapper 三层 + MyBatis XML + 配置 |
| `mall-frontend` | Vue 3 + Vite + Element Plus 前端：用户端商城 H5 + 管理后台 + SSE 智能导购 |
| `sql/` | `mall_schema.sql`、`mall_data.sql` |
| `sky-server/src/main/resources/mapper/` | MyBatis XML |

保留原项目约定：`Result<T>` / `PageResult` 分页、自定义异常继承 `BaseException` 并由 `GlobalExceptionHandler` 处理、`@AutoFill` 审计字段、Lombok、PageHelper、Knife4j（`/doc.html`）。

## 环境要求

- JDK 17+（本地验证 JDK 21；Lombok 升级到 1.18.36 以兼容）
- MySQL 8.x
- Maven 3.9+（使用 `mvnw` / `mvnw.cmd`，或本机 Maven）
- Redis（项目保留 Redis 用于店铺状态/缓存/阶段 3 对话上下文；阶段 1 核心链路在 Redis 不可用时仍可工作，缓存清理会降级记录日志）

## 快速开始

### 1. 初始化数据库

```bash
mysql -h127.0.0.1 -P3306 -uroot -p < sql/mall_schema.sql
mysql -h127.0.0.1 -P3306 -uroot -p < sql/mall_data.sql
```

默认库名 `mall`。种子数据包含：

- 管理员 `admin / 123456`
- 演示用户：`code=demo`（`openid=mock_demo`，`id=1`）及默认收货地址 `addressBookId=1`
- 分类、9 个商品/组合 SPU、13 个 SKU（含“敏感肌修护保湿面霜”“敏感肌修护保湿套装”等）
- 演示订单：`20250101001`（待发货，已支付）、`20250101002`（待发货，可用于取消工具验收）

### 2. 配置（环境变量可覆盖）

`sky-server/src/main/resources/application-dev.yml` 默认连接本机 `localhost:3306/mall`，账号 `root/root`：

| 环境变量 | 默认值 |
| --- | --- |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` | `localhost` / `3306` / `mall` |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `root` / `root` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_DATABASE` | `localhost` / `6379` / `0` |
| `SKY_JWT_ADMIN_SECRET` / `SKY_JWT_USER_SECRET` | `mall-admin-secret` / `mall-user-secret` |
| `SKY_SHIPPING_FEE` | `0.00`（默认包邮） |
| `SKY_UPLOAD_DIR` | `./uploads` |
| `AI_BASE_URL` | `https://dashscope.aliyuncs.com/compatible-mode/v1`（阿里云百炼兼容模式；建议填工作空间专属地址） |
| `AI_API_KEY` | 空（为空时 RAG 自动使用本地哈希向量离线模式） |
| `AI_CHAT_MODEL` | `qwen3.8-flash` |
| `AI_EMBEDDING_MODEL` | `qwen3.7-text-embedding-flash`（1024 维） |
| `AI_CHAT_TIMEOUT_MS` / `AI_EMBEDDING_TIMEOUT_MS` | `60000` / `15000` |
| `RAG_INTERNAL_TOKEN` | `mall-rag-internal`（`/internal/retrieval/search` 的 `X-Internal-Token`） |
| `RAG_BOOTSTRAP_ENABLED` | `true` |

> 安全约定：API Key 只通过环境变量注入，不写入 `application.yml`、SQL 或文档；`api.txt` 已加入 `.gitignore`，请勿提交真实密钥。

### 3. 构建与测试

```bash
# Linux / macOS
./mvnw clean test
./mvnw clean package

# Windows cmd
mvnw.cmd clean test
mvnw.cmd clean package

java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

启动后：`http://localhost:8080/doc.html`（Knife4j 文档）。端口冲突可用 `--server.port=18080` 覆盖。

### 4. 启动前端（mall-frontend）

```bash
cd mall-frontend
npm install
npm run dev          # http://127.0.0.1:5173
# 生产构建与本地预览
npm run build
npm run preview      # http://127.0.0.1:4173
```

Vite 已配置代理：`/user`、`/admin`、`/internal`、`/uploads` → `http://127.0.0.1:18080`（可用环境变量 `VITE_BACKEND_URL` 覆盖）。前端使用 Hash 路由，页面入口：

- 用户端：`http://127.0.0.1:5173/#/login`（登录码 `demo`；首页 / 购物车 / 我的订单 / AI 导购）
- 管理后台：`http://127.0.0.1:5173/#/admin/login`（`admin / 123456`；数据看板 / 分类 / 商品与 SKU / 组合套餐 / 订单 / 知识库）

前端功能覆盖：SKU 选规格加购与组合套餐加购、地址管理与结算（模拟支付）、订单支付/取消/提醒发货/再来一单/详情、SSE 流式 AI 导购（会话历史、知识库检索开关、工具标签与来源展示）、后台商品与 SKU 编辑（含图片上传）、组合套餐配置、订单发货/拒单/取消/完成、规则文档上传与索引重建。

## 阶段 1 验收链路（curl）

```bash
BASE=http://127.0.0.1:8080

# 1) 管理员登录
ATOKEN=$(curl -s -X POST "$BASE/admin/employee/login" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"123456"}' | jq -r '.data.token')

# 2) 创建分类 → 创建商品 → 添加 SKU（商品创建返回 spuId）
CATID=$(curl -s "$BASE/admin/category/page?page=1&pageSize=10&name=护肤" -H "token: $ATOKEN" | jq -r '.data.records[0].id')
SPU=$(curl -s -X POST "$BASE/admin/product" -H "token: $ATOKEN" -H 'Content-Type: application/json' \
  -d "{\"name\":\"示例商品\",\"categoryId\":$CATID,\"price\":49.90,\"description\":\"示例描述\",\"sellingPoint\":\"示例卖点\",\"status\":1}" | jq -r '.data')
curl -s -X POST "$BASE/admin/product/sku" -H "token: $ATOKEN" -H 'Content-Type: application/json' \
  -d "{\"spuId\":$SPU,\"name\":\"示例商品 标准版\",\"specJson\":\"{\\\"规格\\\":\\\"标准版\\\"}\",\"price\":49.90,\"stock\":10,\"status\":1}"

# 3) 用户模拟登录（code 非空即可；demo 对应种子用户 id=1）
UTOKEN=$(curl -s -X POST "$BASE/user/user/login" -H 'Content-Type: application/json' \
  -d '{"code":"demo"}' | jq -r '.data.token')

# 4) 浏览上架商品（仅返回上架 SKU）
curl -s "$BASE/user/product/list?categoryId=1" -H "authentication: $UTOKEN" | jq

# 5) 按 SKU 加购
curl -s -X POST "$BASE/user/shoppingCart/add" -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"skuId":1001}'
curl -s "$BASE/user/shoppingCart/list" -H "authentication: $UTOKEN" | jq

# 6) 下单（金额由服务端按 SKU 实时价重算，忽略客户端 amount；库存原子扣减）
ORDER=$(curl -s -X POST "$BASE/user/order/submit" -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"addressBookId":1,"payMethod":1,"remark":"curl 验收","shippingType":1}')
echo "$ORDER" | jq
ONUM=$(echo "$ORDER" | jq -r '.data.orderNumber')
OID=$(echo "$ORDER" | jq -r '.data.id')

# 7) 模拟支付
curl -s -X PUT "$BASE/user/order/payment" -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d "{\"orderNumber\":\"$ONUM\",\"payMethod\":1}" | jq

# 8) 查询订单详情：返回 productName / productId / skuId / specJson，不再出现 dishName / setmealId
curl -s "$BASE/user/order/orderDetail/$OID" -H "authentication: $UTOKEN" | jq
```

验证库存：

```sql
SELECT sku_id, stock FROM product_sku WHERE sku_id = 1001;
SELECT status, pay_status, cancel_reason FROM orders WHERE id = <订单id>;
```

取消订单（状态 1/2 可取消）会回补库存，已支付订单置 `pay_status=2`（模拟退款）。

## 阶段 1 接口清单

### 管理端（`/admin/**`，除登录外需 `token` 头）

| 模块 | 端点 |
| --- | --- |
| 员工 | `POST /admin/employee/login`、`/logout`、`/page`、`/status/{status}`、`GET /{id}` 等（保留） |
| 分类 | `POST /admin/category`、`GET /page`、`DELETE`、`PUT`、`POST /status/{status}`、`GET /list`（`type`: 1 商品分类 2 组合套餐分类） |
| 商品 | `POST /admin/product`（返回 spuId）、`GET /page`、`GET /{spuId}`、`PUT`、`DELETE ?ids=`、`GET /list`、`POST /status/{status}?spuId=` |
| SKU | `POST /admin/product/sku`、`PUT /admin/product/sku`、`DELETE /admin/product/sku/{skuId}`、`POST /admin/product/sku/status/{status}?skuId=` |
| 组合套餐 | `POST /admin/combo`、`GET /page`、`GET /{spuId}`、`PUT`、`DELETE ?ids=`、`POST /status/{status}?spuId=`、`GET /list` |
| 订单 | `GET /admin/order/conditionSearch`、`/statistics`、`/details/{id}`；`PUT /ship/{id}`（发货）、`/reject`（拒单/退款）、`/cancel`、`/complete/{id}`（签收完成） |
| 工作台 | `GET /admin/workspace/businessData`、`/overviewOrders`、`/overviewProducts`、`/overviewCombos` |
| 报表 | `GET /admin/report/turnoverStatistics`、`/userStatistics`、`/ordersStatistics`、`/top10`、`/export` |
| 店铺/上传 | `PUT /admin/shop/{status}`、`GET /admin/shop/status`；`POST /admin/common/upload`（本地 `uploads/`，静态映射 `/uploads/**`） |

### 用户端（`/user/**`，除登录/店铺状态外需 `authentication` 头）

| 模块 | 端点 |
| --- | --- |
| 登录 | `POST /user/user/login`（模拟登录：`{"code":"demo"}` → `openid=mock_demo`） |
| 商品 | `GET /user/product/list?categoryId=`、`GET /user/product/{spuId}`、`GET /user/product/search?keyword=&categoryId=` |
| 组合套餐 | `GET /user/combo/list?categoryId=`、`GET /user/combo/items/{spuId}` |
| 分类/地址/店铺 | `GET /user/category/list`、`/user/addressBook/**`、`GET /user/shop/status`（保留） |
| 购物车 | `POST /user/shoppingCart/add`、`/sub`（body `{"skuId":...}`）、`GET /list`、`DELETE /clean` |
| 订单 | `POST /user/order/submit`、`PUT /payment`（模拟支付）、`GET /historyOrders`、`GET /orderDetail/{id}`、`PUT /cancel/{id}`、`POST /repetition/{id}`、`GET /remindShipment/{id}` |

## 核心设计

- **SPU/SKU**：`product`（`product_type` 1 普通商品 / 2 组合套餐）+ `product_sku`（`spec_json`、`price`、`stock`）；`product.price` 自动同步为上架 SKU 最低价。
- **组合套餐**：复用 `product(product_type=2)` + 一条默认 SKU（`{"套餐":"默认"}`）+ `product_combo_item`（combo_spu_id, sku_id, copies），购物车/订单统一按 `skuId` 闭环；下架普通商品会联动下架包含其 SKU 的组合套餐。
- **订单状态机**：`1 待支付 → 2 待发货 → 3 已发货 → 4 已完成`；`5 已取消`（仅 1/2 可取消）；支付状态 `0 未支付 / 1 已支付 / 2 已退款`。常量见 `sky-common` 新增的 `OrderStatusConstant`、`PayStatusConstant`、`ProductStatusConstant`、`ProductTypeConstant`。
- **库存**：下单事务内执行 `UPDATE product_sku SET stock = stock - #{n} WHERE sku_id = #{id} AND status = 1 AND stock >= #{n}`，影响行数不为 1 抛 `StockNotEnoughException` 回滚；取消/超时/拒单回补库存。
- **金额**：服务端按 SKU 实时价 × 数量 + 运费配置计算，不信任客户端传入 `amount`。
- **模拟支付与登录**：`/user/order/payment` 直接置已支付并返回 `MOCKPAY{orderNumber}`；`/user/user/login` 按 `code` 生成本地 `mock_{code}`，不调用微信/支付第三方。
- **移除的外卖能力**：微信登录/支付与回调、阿里云 OSS、百度地图配送范围、菜品口味、套餐起售/停售、餐具/打包费字段、催单（改为提醒发货）。

## 测试

阶段 1 共 41 个单元/接口测试：

- `ProductServiceImplTest`（商品保存/上下架联动/删除校验/SKU 最低价）
- `ComboServiceImplTest`（组合创建/上架校验/删除引用校验）
- `ShoppingCartServiceImplTest`（按 SKU 加购合并、下架拒绝、减少数量）
- `OrderServiceImplTest`（服务端计价、原子扣库存、库存不足回滚、模拟支付、取消/拒单退款回补、发货/完成、再来一单跳过下架、超时取消）
- `UserServiceImplTest`（模拟登录自动注册）
- `MallControllerTest`（`Result<T>` 包装、异常处理、订单详情字段名）

阶段 2 新增 32 个测试：`DocumentChunkerTest`、`TextTokenizerTest`、`Bm25ScorerTest`、`VectorCodecAndStoreTest`、`EmbeddingClientImplTest`、`HybridRetrievalServiceImplTest`、`KnowledgeIndexServiceImplTest`、`RetrievalControllerTest`。

阶段 3 新增 44 个测试：`ChatAgentServiceImplTest`（11 个 SSE/工具先行/无检索硬门禁/取消护栏/离线降级）、`OrderIntentDetectorTest`、`ChatSessionServiceImplTest`、`RedisChatMemoryServiceImplTest`、`ToolRegistryAndInvokerTest`、`OrderToolsTest`、`ProductToolsTest`、`ChatControllerTest`，并补充 `OrderServiceImplTest` 的订单号查询用例。当前共 **117 个测试全部通过**。

## 阶段 3：智能导购 / 客服 Agent（RAG + Function Calling + SSE）

### 对话接口

| 接口 | 说明 |
| --- | --- |
| `POST /user/chat/stream` | 请求头 `authentication`，请求体 `{ "sessionId": "可选", "message": "问题", "retrievalEnabled": true }`，返回 `text/event-stream` |
| `GET /user/chat/sessions` | 返回当前用户最近 20 个历史会话（`id/title/messageCount/lastMessageTime`），前端“历史”按钮据此展示会话列表 |
| `GET /user/chat/history?sessionId={id}` | 校验会话归属后返回 `Result<List<ChatMessageVO>>`（含 `sources` 来源列表） |

SSE 事件顺序：`session`（`{sessionId}`）→ `sources`（`{sources:[ChatSourceVO], tools:[工具名]}`）→ `delta`（`{content}` 多次）→ `done`（`{sessionId, finishReason}`）；异常时发送 `error`（`{message}`）。`sources` 中商品来源 `domain=product, sourceId=skuId`，规则来源 `domain=rule, sourceId=文档id, docTitle=标题`，工具来源 `domain=tool, toolName=工具名`。

### Function Calling 工具（真实业务接口）

| 工具 | 类型 | 约束 |
| --- | --- | --- |
| `queryOrder(orderId)` | 只读 | `orderId` 兼容订单号或主键；仅可查当前登录用户订单；返回状态、金额、商品明细、物流公司与运单号、物流说明 |
| `cancelOrder(orderId, reason)` | 写操作 | 仅用户明确要求取消时才可执行（模型误调用会被服务端拦截）；仅状态 `1待支付/2待发货` 可取消；复用 `OrderService.userCancelById` 回补库存、已支付置退款（`pay_status=2`） |
| `searchProductByKeyword(keyword, categoryId)` | 只读 | 仅返回上架商品与上架 SKU 的真实价格/库存/规格；作为 RAG 的结构化补充 |

- 工具通过自定义 `@AiTool` / `@AiToolParam` + `ToolRegistry` 扫描生成 OpenAI `tools` Schema，`ToolInvoker` 统一绑定 `BaseContext` 用户上下文与参数转换。
- **工具先行约束**：每轮请求先做一次非流式规划轮（`stream=false`，其 `content` 不向前端输出）；若存在订单意图但模型未调用订单工具，服务端按订单号确定性兜底调用 `queryOrder`/`cancelOrder`；因此工具返回前不存在任何订单状态断言。
- **无检索硬门禁**：`retrievalEnabled=false` 或商品/规则检索均无命中时，非订单问题不调用模型，直接流式输出 `知识库中暂无相关信息`；关闭检索时模型工具列表中也会剔除 `searchProductByKeyword`。
- **来源校验**：Prompt 要求商品答案标注 `[来源: skuId=xxx]`、规则答案标注 `[来源: docTitle=标题]`、工具答案标注 `[来源: tool=工具名]`；流结束后校验引用，若缺失或全部非法则追加来自真实检索/工具集合的来源尾注。
- **会话记忆**：Redis key `chat:session:{sessionId}` 保存最近 10 轮（20 条）user/assistant JSON 消息，TTL 24 小时；Redis 不可用时降级进程内缓存；MySQL `chat_session` / `chat_message` 保存全量历史与来源。
- **离线演示模式**：未配置 `AI_API_KEY` 时，不调用远程模型，使用确定性模板基于真实检索片段/工具结果作答（同样带来源、无命中同样固定拒答），便于离线验收约束。

### 对话验收示例

```bash
UTOKEN=$(curl -s -X POST http://127.0.0.1:8080/user/user/login -H 'Content-Type: application/json' \
  -d '{"code":"demo"}' | jq -r '.data.token')

# 查订单（工具 queryOrder）
curl -s -N -X POST http://127.0.0.1:8080/user/chat/stream \
  -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"message":"帮我查一下订单 20250101001 的状态"}'

# 商品咨询（商品 RAG）
curl -s -N -X POST http://127.0.0.1:8080/user/chat/stream \
  -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"message":"这款面霜敏感肌能用吗"}'

# 规则问答（规则 RAG）
curl -s -N -X POST http://127.0.0.1:8080/user/chat/stream \
  -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"message":"拆封后还能退吗"}'

# 关闭检索（应直接返回“知识库中暂无相关信息”）
curl -s -N -X POST http://127.0.0.1:8080/user/chat/stream \
  -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"message":"有没有适合敏感肌的保湿面霜","retrievalEnabled":false}'

# 取消订单（工具 cancelOrder，仅待支付/待发货）
curl -s -N -X POST http://127.0.0.1:8080/user/chat/stream \
  -H "authentication: $UTOKEN" -H 'Content-Type: application/json' \
  -d '{"message":"帮我取消订单 20250101002，我不想要了"}'
```

## 阶段 2：RAG 知识库 + 混合检索

### 能力与链路

- **知识库构建**
  - 商品知识库：启动时扫描全部上架普通商品与组合套餐 SKU，按 `商品名称/SKU编号/分类/价格/规格/卖点/描述` 拼接为文档，切分后调用 Embedding 写入 `knowledge_document` / `knowledge_chunk`（`source_id = skuId`，`embedding` 为 float32 小端序 1024 维 LONGBLOB，`embedding_model = qwen3.7-text-embedding-flash`）。
  - 规则知识库：`classpath:knowledge/*.md` 预置 `退换货政策.md`、`物流说明.md`、`优惠规则.md`；启动时若 `domain=rule` 为空自动导入，按 Markdown 标题分节 + 滑动窗口切分（400 字 / 重叠 80），metadata 保存 `docTitle`、`chunkIndex`。
  - 管理端 `POST /admin/knowledge/import` 支持上传 `.md` / `.txt` 规则文档，`DELETE /admin/knowledge/{id}` 删除并同步清理向量，`POST /admin/knowledge/rebuild` 全量重建；`GET /admin/knowledge/page` 查看文档与片段数。
  - 商品/组合套餐新增、修改、SKU 变更、上下架、删除后自动刷新对应 SPU 的知识文档与向量（失败仅告警，可用 rebuild 修复）。
- **混合检索**（`HybridRetrievalServiceImpl`）
  - Dense：`qwen3.7-text-embedding-flash` 查询向量 + 内存向量索引余弦相似度；阈值 `sky.rag.min-dense-score=0.20`。
  - Sparse：中文二元组/英文词 Tokenizer → MySQL `LIKE` 候选召回 → Java BM25（k1=1.5，b=0.75，df/avgdl 在域内全量片段统计）。
  - 融合：加权 RRF（dense 0.6 / sparse 0.4，k=60），归一化到 `[0,1]`，低于 `sky.rag.min-fused-score=0.30` 过滤，返回 topK（上限 20）。
  - 向量存储抽象为 `RetrievalService` + `VectorStore` SPI，当前为内存索引 + MySQL BLOB；后续可替换为 Redis Stack Vector / Milvus。
  - 未配置 `AI_API_KEY` 时 `EmbeddingClient` 自动降级为确定性本地哈希向量（256 维），接口与检索链路仍可离线演示。

### 检索接口

```bash
curl -s -X POST http://127.0.0.1:8080/internal/retrieval/search \
  -H "X-Internal-Token: mall-rag-internal" -H "Content-Type: application/json" \
  -d '{"query":"有没有适合敏感肌的保湿面霜","topK":3,"domain":"product"}' | jq

curl -s -X POST http://127.0.0.1:8080/internal/retrieval/search \
  -H "X-Internal-Token: mall-rag-internal" -H "Content-Type: application/json" \
  -d '{"query":"拆封后还能退吗","topK":3,"domain":"rule"}' | jq
```

返回 `Result<List<RetrievedChunk>>`，每个片段包含 `content`、`sourceId`（商品为 `skuId`，规则为 `knowledge_document.id`）、`score`、`domain`、`docTitle`、`chunkIndex`。Token 错误返回 `{"code":0,"msg":"内部接口鉴权失败"}`；`domain` 非 `product/rule` 返回 `{"code":0,"msg":"domain 仅支持 product 或 rule"}`。

### 真实百炼验证方式（示例）

```bash
export AI_BASE_URL='https://<workspace>.cn-beijing.maas.aliyuncs.com/compatible-mode/v1'
export AI_API_KEY="$(tr -d '\r\n' < api.txt)"
export AI_CHAT_MODEL=qwen3.8-flash
export AI_EMBEDDING_MODEL=qwen3.7-text-embedding-flash
java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

首次启动日志出现 `知识库初始化完成：ruleDocs=3, productDocs=13, ...` 后即可检索。

## 验收对照（阶段 3）

| 验收问题 | 实测结果 |
| --- | --- |
| “帮我查一下订单 20250101001 的状态” | SSE `tools=["queryOrder"]`，回答状态为“待发货、已支付”，带 `[来源: tool=queryOrder]`，内容来自数据库真实订单 |
| “这款面霜敏感肌能用吗” | 商品 RAG 召回 `skuId=1002/1001`，回答引用面霜描述并标注 `[来源: skuId=1002]`、`[来源: skuId=1001]` |
| “拆封后还能退吗” | 规则 RAG 命中 `退换货政策` 第 2 个片段，回答区分“非质量问题不支持无理由退货”与质量问题例外，标注 `[来源: docTitle=退换货政策]` |
| 关闭检索问保湿面霜 | 仅 1 个 `delta`，内容严格为 `知识库中暂无相关信息`，`sources=[]`、`tools=[]`，未调用模型 |
| “帮我取消订单 20250101002，我不想要了” | `tools=["cancelOrder"]`，数据库订单 `status=5`、`pay_status=2`、`cancel_reason=用户不想要了`，SKU 1005 库存 `200→201`；重复取消返回失败原因，不重复退款 |
| 历史与多轮 | `GET /user/chat/history` 返回 user/assistant 消息与来源；Redis `chat:session:{sessionId}` 存在且 TTL 约 24h；同一会话追问“那它有50ml的吗？多少钱？”正确结合上下文回答 50ml/129.00 元 |

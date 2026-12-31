# 云选商城（Mall）

> 基于《苍穹外卖》多模块工程改造的 **单商户自营商城 + RAG 智能导购/客服** 全栈项目。

项目保留原工程的 `Controller → Service → Mapper` 三层架构与 `Result<T>` / `PageResult` / `BaseException` 约定，将“菜品、套餐、口味”迁移为“商品 SPU/SKU、组合套餐”，并叠加一条可追溯的 RAG 问答与 Function Calling 业务工具链路。

| 维度 | 说明 |
| --- | --- |
| 后端 | Spring Boot **2.7.3**、MyBatis、PageHelper、MySQL 8、Redis、Knife4j |
| 前端 | Vue 3、Vite、Vue Router（Hash）、Element Plus、Axios |
| AI | 阿里云百炼 OpenAI 兼容接口：`qwen3.8-flash` + `qwen3.7-text-embedding-flash`（1024 维） |
| 核心能力 | 商城交易闭环、SKU 级库存事务、RAG 混合检索、SSE 流式对话、Function Calling 工具 |
| 质量 | 后端 **117** 个单元/接口测试全部通过；前端生产构建通过；真实百炼接口验收通过 |
| 基线 | `shuhongfan/sky-take-out`（commit `267313f`），迁移方案见 [MIGRATION_PLAN.md](MIGRATION_PLAN.md) |

## 目录

- [功能亮点](#功能亮点)
- [系统架构](#系统架构)
- [项目结构](#项目结构)
- [快速开始](#快速开始)
- [核心业务设计](#核心业务设计)
- [RAG 与 AI 导购](#rag-与-ai-导购)
- [接口速览](#接口速览)
- [验收示例](#验收示例)
- [测试](#测试)
- [说明与边界](#说明与边界)

## 功能亮点

**用户端（H5）**
- 模拟登录（`code=demo` 已预置地址与演示订单）、分类/关键词浏览、SPU 详情与 SKU 选规格、组合套餐加购
- 购物车增减/清空、新增收货地址、服务端实时计价下单、模拟支付、订单列表/详情、取消、提醒发货、再来一单
- **AI 智能导购**：SSE 流式对话、历史会话列表与加载、知识库检索开关、工具调用标签、来源 Chip 展示

**管理后台**
- 数据看板（今日经营数据、订单状态分布、近 30 天热销 Top10）
- 分类管理、商品与 SKU 管理（含图片上传、上下架、级联下架组合套餐）
- 组合套餐管理（组合明细、默认 SKU、套餐库存）
- 订单管理（发货、拒单退款、取消、签收完成、详情）
- 知识库管理（文档分页、上传 `.md`/`.txt` 规则、删除、全量重建向量索引）

**RAG 与 Agent**
- 商品知识库：按上架 SKU 自动构建文档，商品/SKU 变化后自动刷新索引，下架即移除
- 规则知识库：Markdown 标题分节 + 滑动窗口切分，metadata 保留 `docTitle` / `chunkIndex`
- 混合检索：Dense 余弦 + MySQL `LIKE` 候选 + BM25，加权 RRF 融合并做阈值过滤
- 严格约束：检索片段注入 Prompt、回答来源校验、无检索/无命中固定拒答、订单问题工具先行、取消订单安全护栏

## 系统架构

```text
┌────────────────────────────── 浏览器 ──────────────────────────────┐
│  用户端 H5（Vue 3）                      管理后台（Vue 3 + Element Plus） │
│  商城 / 购物车 / 订单 / AI 导购          看板 / 商品 / 组合 / 订单 / 知识库 │
└───────────────────────────────┬────────────────────────────────────┘
                                │ Vite 代理 /user /admin /internal /uploads
┌───────────────────────────────▼────────────────────────────────────┐
│                      sky-server（Spring Boot 2.7.3）                │
│  Controller → Service → Mapper(MyBatis XML) → MySQL 8               │
│  JWT 拦截器（管理端 token / 用户端 authentication）+ Redis          │
│                                                                      │
│  RAG 子链路                                                          │
│  KnowledgeBootstrap → DocumentChunker → EmbeddingClient →            │
│  knowledge_document / knowledge_chunk(embedding LONGBLOB)            │
│  → InMemoryVectorStore（内存余弦）+ BM25（LIKE 候选）→ HybridRetrieval  │
│                                                                      │
│  Agent 子链路                                                        │
│  /user/chat/stream → ChatAgentService → RAG 注入 → 工具规划(Function   │
│  Calling) → ToolInvoker(queryOrder/cancelOrder/searchProductByKeyword)│
│  → qwen3.8-flash 流式回答 → 来源校验 → SSE                           │
└───────────────┬──────────────────────────────┬─────────────────────┘
                │ OpenAI 兼容协议               │ 对话上下文
        ┌───────▼────────┐              ┌──────▼──────┐
        │ 阿里云百炼      │              │ Redis       │
        │ qwen3.8-flash  │              │ chat:session│
        │ text-embedding │              │ {sessionId} │
        └────────────────┘              └─────────────┘
```

## 项目结构

```text
.
├── sky-common/                      # Result、PageResult、异常、常量、JWT、配置属性
├── sky-pojo/                        # Entity / DTO / VO
├── sky-server/
│   ├── src/main/java/com/sky/
│   │   ├── controller/admin|user|internal
│   │   ├── service / impl
│   │   ├── mapper                     # MyBatis Mapper 接口
│   │   ├── ai/                        # llm / tool / chat / memory（Agent 链路）
│   │   └── rag/                       # bootstrap / chunk / embedding / vector / retrieval
│   └── src/main/resources/
│       ├── mapper/*.xml               # MyBatis XML
│       └── knowledge/*.md             # 预置规则知识库
├── mall-frontend/                    # Vue 3 + Vite + Element Plus
│   └── src/{views,layouts,api,stores,router,styles}
├── sql/
│   ├── mall_schema.sql               # 业务表 + 知识库表 + 对话表
│   └── mall_data.sql                 # 演示数据（商品/SKU/组合/地址/订单）
├── MIGRATION_PLAN.md                 # 阶段 0 迁移方案与字段映射
└── README.md
```

## 快速开始

### 环境要求

- **JDK 17+**（推荐 17/21；本项目在 JDK 21 验证，Lombok 1.18.36）
- **Maven 3.9+**（可使用仓库自带 `mvnw` / `mvnw.cmd`，或本机 `mvn`）
- **MySQL 8.x**
- **Redis**（用于店铺状态/缓存/对话上下文；Redis 不可用时阶段 1 核心链路与对话缓存会降级）
- **Node.js 18+**（前端构建与开发服务器）

### 1. 初始化数据库

```bash
mysql -h127.0.0.1 -P3306 -uroot -p < sql/mall_schema.sql
mysql -h127.0.0.1 -P3306 -uroot -p < sql/mall_data.sql
```

默认库名 `mall`。种子数据包含：

| 数据 | 说明 |
| --- | --- |
| 管理员 | `admin / 123456` |
| 演示用户 | 登录码 `demo`（`openid=mock_demo`，`id=1`），默认地址 `addressBookId=1` |
| 商品 | 7 个普通商品 + 2 个组合套餐，共 13 个 SKU（含“敏感肌修护保湿面霜”“敏感肌修护保湿套装”） |
| 演示订单 | `20250101001`（待发货/已支付）、`20250101002`（待发货，可用于取消工具验收） |

### 2. 配置

后端配置位于 `sky-server/src/main/resources/application.yml` 与 `application-dev.yml`，默认连接本机 MySQL `root/root`、Redis `localhost:6379`。所有敏感项均可用环境变量覆盖：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` | `localhost` / `3306` / `mall` | 数据库连接 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `root` / `root` | 数据库账号 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_DATABASE` | `localhost` / `6379` / `0` | Redis |
| `SKY_JWT_ADMIN_SECRET` / `SKY_JWT_USER_SECRET` | `mall-admin-secret` / `mall-user-secret` | JWT 密钥 |
| `SKY_SHIPPING_FEE` | `0.00` | 运费（默认包邮） |
| `SKY_UPLOAD_DIR` | `./uploads` | 本地上传目录 |
| `AI_BASE_URL` | `https://dashscope.aliyuncs.com/compatible-mode/v1` | 百炼兼容接口地址（建议填工作空间专属地址） |
| `AI_API_KEY` | 空 | 百炼 API Key；为空时自动进入离线演示模式 |
| `AI_CHAT_MODEL` | `qwen3.8-flash` | 对话模型 |
| `AI_EMBEDDING_MODEL` | `qwen3.7-text-embedding-flash` | 向量模型（1024 维） |
| `AI_CHAT_TIMEOUT_MS` / `AI_EMBEDDING_TIMEOUT_MS` | `60000` / `15000` | AI 接口超时 |
| `RAG_INTERNAL_TOKEN` | `mall-rag-internal` | `/internal/retrieval/search` 的 `X-Internal-Token` |
| `RAG_BOOTSTRAP_ENABLED` | `true` | 启动时自动导入规则并构建商品知识库 |

> **安全约定**：API Key 只通过环境变量注入，禁止写入 `application.yml`、SQL、文档或提交到仓库。仓库已将 `api.txt`、`.env` 加入 `.gitignore`。

### 3. 启动后端

```bash
# 构建并运行（Linux / macOS 用 ./mvnw；Windows 用 mvnw.cmd 或 mvn）
mvn clean package -DskipTests
java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

默认端口 `8080`；如端口被占用可指定 `--server.port=18080`。

启用真实百炼模型（推荐）：

```bash
export AI_BASE_URL='https://<workspace>.cn-beijing.maas.aliyuncs.com/compatible-mode/v1'
export AI_API_KEY="$(tr -d '\r\n' < api.txt)"
export AI_CHAT_MODEL=qwen3.8-flash
export AI_EMBEDDING_MODEL=qwen3.7-text-embedding-flash
java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

首次启动会看到日志：

```text
规则文档导入成功：id=1, title=退换货政策, chunks=4
商品知识库重建：products=9, skuDocs=13
知识库初始化完成：ruleDocs=3, productDocs=13, vectorSize(rule)=12, vectorSize(product)=13
```

不配置 `AI_API_KEY` 也可运行：RAG 使用本地哈希向量（256 维），对话使用确定性模板回答（同样带来源、工具先行、无命中固定拒答）。

### 4. 启动前端

```bash
cd mall-frontend
npm install
npm run dev          # http://127.0.0.1:5173
```

Vite 默认把 `/user`、`/admin`、`/internal`、`/uploads` 代理到 `http://127.0.0.1:8080`。如果后端使用其他端口，启动前端时指定：

```bash
VITE_BACKEND_URL=http://127.0.0.1:18080 npm run dev
```

生产构建与预览：

```bash
npm run build
npm run preview      # http://127.0.0.1:4173（同样支持 VITE_BACKEND_URL）
```

### 5. 访问地址与账号

| 入口 | 地址 | 账号 |
| --- | --- | --- |
| 用户端商城 H5 | `http://127.0.0.1:5173/#/login` | 登录码 `demo`（任意非空 code 自动注册） |
| 管理后台 | `http://127.0.0.1:5173/#/admin/login` | `admin / 123456` |
| 后端接口文档 | `http://127.0.0.1:8080/doc.html` | 管理端接口需 `token` 请求头，用户端需 `authentication` 请求头 |
| 根路径 | `http://127.0.0.1:8080/` | 自动 302 跳转到 `/doc.html` |

## 核心业务设计

### 商品 SPU / SKU 与组合套餐

- `product`（SPU）：`spu_id, name, category_id, price, image, description, selling_point, product_type, status`
  - `product_type`：`1` 普通商品 / `2` 组合套餐
  - `price` 为展示/起售价，SKU 变更后自动同步为“上架 SKU 最低价”
- `product_sku`：`sku_id, spu_id, name, spec_json, price, stock, image, status`
- 组合套餐复用 `product(product_type=2)` + 一条默认 SKU（`spec_json={"套餐":"默认"}`）+ `product_combo_item(combo_spu_id, sku_id, name, price, copies)`
- 下架普通商品时，联动下架包含其 SKU 的组合套餐；购物车、订单统一按 `skuId` 闭环

### 订单状态机

```text
1 待支付 ──支付──▶ 2 待发货 ──发货──▶ 3 已发货 ──签收──▶ 4 已完成
   │                  │
   └────取消/超时─────┴──取消/拒单──▶ 5 已取消（已支付订单 pay_status=2 已退款）
```

- 取消仅允许 `1 待支付 / 2 待发货`，取消/拒单/支付超时均回补库存
- 支付状态：`0 未支付 / 1 已支付 / 2 已退款`；支付为模拟支付，返回 `MOCKPAY{orderNumber}`
- 定时任务：超过 15 分钟未支付自动取消并回补库存；已发货超过 60 分钟自动完成

### 库存与金额

- 下单事务内原子扣减库存：

```sql
UPDATE product_sku
SET stock = stock - #{number}
WHERE sku_id = #{skuId} AND status = 1 AND stock >= #{number}
```

- 影响行数不为 1 时抛出 `StockNotEnoughException` 回滚整个下单事务
- 订单金额由服务端按 SKU 实时价 × 数量 + 运费配置计算，不信任客户端传入的 `amount`

### 模拟与清理项

- 模拟登录：`code` 生成本地 `openid=mock_{code}`，不调用微信接口
- 模拟支付：不接微信/支付宝，不接收支付回调
- 移除的外卖专属能力：微信登录/支付、阿里云 OSS（改本地 `uploads/`）、百度地图配送范围、菜品口味、套餐起售停售、餐具/打包费字段、催单（改为提醒发货）

## RAG 与 AI 导购

### 1. 知识库构建

| 知识域 | 数据来源 | 切分与元数据 | 更新时机 |
| --- | --- | --- | --- |
| `product` | 上架商品/组合的每个 SKU（名称、编号、分类、价格、规格、卖点、描述） | 按字符窗口切分；`source_id=skuId`，`doc_title=商品名`，`chunk_index` | 启动时为空则全量构建；商品新增/修改/SKU 变更/上下架/删除自动刷新单个 SPU |
| `rule` | `resources/knowledge/*.md` 与后台上传的 `.md`/`.txt` | 按 Markdown 标题分节，超长按 400 字/重叠 80 字窗口切分；`source_id=文档id`，`doc_title=标题`，`chunk_index` | 启动时为空自动导入；后台上传/删除即时生效；可手动全量重建 |

- 存储：`knowledge_document` 保存原文，`knowledge_chunk` 保存片段与 `embedding`（float32 小端序 1024 维 `LONGBLOB`）
- 向量索引：`InMemoryVectorStore` 启动时从 MySQL 加载有效向量，按 `domain` 过滤做余弦召回；`VectorStore` 接口已抽象，可替换为 Redis Stack Vector / Milvus
- 离线模式：未配置 `AI_API_KEY` 时 `EmbeddingClient` 切换为 256 维本地哈希向量
- 后台管理：`/admin/knowledge/page`、`/admin/knowledge/import`、`/admin/knowledge/{id}`、`/admin/knowledge/rebuild`

### 2. 混合检索

`HybridRetrievalServiceImpl.search(query, topK, domain)`：

1. **Dense 召回**：`qwen3.7-text-embedding-flash` 生成查询向量，内存索引按余弦相似度召回，阈值 `sky.rag.min-dense-score=0.20`
2. **Sparse 召回**：`TextTokenizer`（中文二元组 + 英文/数字词）提取词项，MySQL `LIKE` 做候选召回，`Bm25Scorer`（k1=1.5，b=0.75）打分
3. **加权 RRF 融合**：

```text
rrf = 0.6/(60+rank_dense) + 0.4/(60+rank_sparse)
score = rrf / ((0.6+0.4)/(60+1))        // 归一化到 0~1
```

4. 融合分数低于 `sky.rag.min-fused-score=0.30` 过滤，按分数降序返回 TopK（上限 20）
5. 向量调用失败时自动降级为仅 BM25 召回，不中断检索

返回 `Result<List<RetrievedChunk>>`，片段字段：`content`、`sourceId`、`score`、`domain`、`docTitle`、`chunkIndex`。

### 3. 对话 Agent 执行流程

入口：`ChatAgentServiceImpl.process()`（`POST /user/chat/stream`，SSE）。

```text
会话校验/新建 → 读取 Redis 最近 10 轮 → 保存用户消息
      │
      ├─ 纯问候 → 直接流式回复（不检索、不调模型）
      ├─ 订单意图但无订单号 → 直接要求补充订单号
      │
      ▼
RAG 检索（商品域 + 规则域各 Top4；retrievalEnabled=false 可关闭）
      │
      ├─ 非订单问题且两域均无命中 → 固定回复“知识库中暂无相关信息”，流结束
      │
      ▼
工具规划轮（stream=false，规划文本不向前端输出）
      ├─ 模型返回 tool_calls → ToolInvoker 执行真实业务方法
      └─ 未调用订单工具但存在订单意图 → 服务端按订单号强制兜底调用 queryOrder/cancelOrder
      │
      ▼
组装最终消息（system + RAG 上下文 + 历史 + user + 工具结果 + 最终回答要求）
      │
      ▼
qwen3.8-flash stream=true → delta 增量转发 → 来源校验/补齐尾注
      │
      ▼
保存 assistant 消息与来源 → 更新 Redis → 发送 done
```

**SSE 事件**：`session`（`{sessionId}`）→ `sources`（`{sources, tools}`）→ `delta`（`{content}` 多次）→ `done`（`{sessionId, finishReason}`）；异常发送 `error`（`{message}`）。

**Function Calling 工具**

| 工具 | 类型 | 行为与约束 |
| --- | --- | --- |
| `queryOrder(orderId)` | 只读 | `orderId` 兼容订单号/主键；仅可查询当前用户订单；返回状态、支付状态、金额、商品明细、物流公司/单号/发货签收时间与物流说明 |
| `cancelOrder(orderId, reason)` | 写操作 | 仅用户明确要求取消时可执行（模型误调用会被服务端拦截）；仅状态 `1待支付/2待发货` 可取消；事务内回补库存、已支付置 `pay_status=2` |
| `searchProductByKeyword(keyword, categoryId)` | 只读 | 返回上架商品与上架 SKU 的真实 `skuId/specJson/price/stock/卖点`，作为 RAG 的结构化补充；检索关闭时从工具列表中剔除 |

**关键约束**

- **工具先行**：规划轮只做规划，其 `content` 不流式输出；订单状态断言只能发生在工具结果返回之后
- **无检索硬门禁**：`retrievalEnabled=false` 或两域均无命中时，非订单问题不调用模型，固定输出 `知识库中暂无相关信息`
- **来源校验**：Prompt 要求 `[来源: skuId=xxx]` / `[来源: docTitle=标题]` / `[来源: tool=工具名]`；流结束后若缺少有效引用，按真实检索/工具集合追加来源尾注
- **会话记忆**：Redis `chat:session:{sessionId}` 保存最近 10 轮（20 条），TTL 24 小时，Redis 异常时降级内存缓存；MySQL `chat_session` / `chat_message` 保存全量历史与来源
- **离线演示**：未配置 `AI_API_KEY` 时跳过远程模型，使用确定性模板基于真实检索/工具结果回答

### 4. 已验收场景（真实百炼 `qwen3.8-flash`）

| 用户问题 | 实际链路 | 结果 |
| --- | --- | --- |
| 帮我查一下订单 20250101001 的状态 | `tools=["queryOrder"]` → 真实订单表 | 待发货、已支付、商品与物流情况，带 `[来源: tool=queryOrder]` |
| 这款面霜敏感肌能用吗 | 商品 RAG（SKU 1002/1001） | 引用面霜敏感肌可用、神经酰胺等描述，标注 `[来源: skuId=1002]`、`[来源: skuId=1001]` |
| 拆封后还能退吗 | 规则 RAG 命中 `退换货政策` chunkIndex=1 | 区分非质量问题与质量问题例外，标注 `[来源: docTitle=退换货政策]` |
| 关闭检索问保湿面霜 | 无检索、非订单 | 仅 1 个 delta：`知识库中暂无相关信息`，`sources=[]`、`tools=[]`，未调用模型 |
| 帮我取消订单 20250101002，我不想要了 | `tools=["cancelOrder"]` | 订单 `status=5`、`pay_status=2`、`cancel_reason=用户不想要了`，SKU 1005 库存 `200→201`；重复取消返回失败原因，不重复退款 |
| 请用商品搜索工具查咖啡价格和库存 | `tools=["searchProductByKeyword"]` | 返回 SKU 1008 真实价格 59.00、库存 180，标注 `[来源: skuId=1008]` |
| 同一会话追问“那它有 50ml 的吗？多少钱？” | Redis 多轮上下文 + 商品 RAG | 结合上文回答 50ml/129.00 元，带 `[来源: skuId=1001]` |

### 5. 内部检索接口

```bash
curl -s -X POST "${BASE:-http://127.0.0.1:8080}/internal/retrieval/search" \
  -H "X-Internal-Token: mall-rag-internal" \
  -H "Content-Type: application/json" \
  -d '{"query":"有没有适合敏感肌的保湿面霜","topK":3,"domain":"product"}'

curl -s -X POST "${BASE:-http://127.0.0.1:8080}/internal/retrieval/search" \
  -H "X-Internal-Token: mall-rag-internal" \
  -H "Content-Type: application/json" \
  -d '{"query":"拆封后还能退吗","topK":3,"domain":"rule"}'
```

Token 错误返回 `{"code":0,"msg":"内部接口鉴权失败"}`；`domain` 非 `product/rule` 返回 `{"code":0,"msg":"domain 仅支持 product 或 rule"}`。

## 接口速览

> 除登录与 SSE 外，所有 JSON 接口统一返回 `Result<T>`（`code=1` 成功、`code=0` 失败）。管理端请求头 `token`，用户端请求头 `authentication`。

### 用户端

| 模块 | 端点 |
| --- | --- |
| 登录 | `POST /user/user/login`（`{"code":"demo"}`） |
| 商品 | `GET /user/product/list?categoryId=`、`GET /user/product/{spuId}`、`GET /user/product/search?keyword=&categoryId=` |
| 组合套餐 | `GET /user/combo/list?categoryId=`、`GET /user/combo/items/{spuId}` |
| 分类 / 地址 / 店铺 | `GET /user/category/list?type=`、`/user/addressBook/**`、`GET /user/shop/status` |
| 购物车 | `POST /user/shoppingCart/add`、`POST /user/shoppingCart/sub`（body `{"skuId":1001}`）、`GET /user/shoppingCart/list`、`DELETE /user/shoppingCart/clean` |
| 订单 | `POST /user/order/submit`、`PUT /user/order/payment`、`GET /user/order/historyOrders`、`GET /user/order/orderDetail/{id}`、`PUT /user/order/cancel/{id}`、`POST /user/order/repetition/{id}`、`GET /user/order/remindShipment/{id}` |
| AI 对话 | `POST /user/chat/stream`、`GET /user/chat/sessions`、`GET /user/chat/history?sessionId=` |

### 管理端

| 模块 | 端点 |
| --- | --- |
| 员工 | `POST /admin/employee/login` 等（保留） |
| 分类 | `POST /admin/category`、`GET /page`、`PUT`、`DELETE?id=`、`POST /status/{status}?id=`、`GET /list?type=` |
| 商品 | `POST /admin/product`、`GET /page`、`GET /{spuId}`、`PUT`、`DELETE?ids=`、`GET /list`、`POST /status/{status}?spuId=` |
| SKU | `POST /admin/product/sku`、`PUT /admin/product/sku`、`DELETE /admin/product/sku/{skuId}`、`POST /admin/product/sku/status/{status}?skuId=` |
| 组合套餐 | `POST /admin/combo`、`GET /page`、`GET /{spuId}`、`PUT`、`DELETE?ids=`、`POST /status/{status}?spuId=`、`GET /list` |
| 订单 | `GET /admin/order/conditionSearch`、`/statistics`、`/details/{id}`；`PUT /ship/{id}`、`/reject`、`/cancel`、`/complete/{id}` |
| 工作台 / 报表 | `GET /admin/workspace/businessData`、`/overviewOrders`、`/overviewProducts`、`/overviewCombos`；`GET /admin/report/*` |
| 店铺 / 上传 | `PUT /admin/shop/{status}`、`GET /admin/shop/status`；`POST /admin/common/upload`（本地 `uploads/`，静态 `/uploads/**`） |
| 知识库 | `POST /admin/knowledge/import`（multipart：`file`、可选 `title`）、`GET /admin/knowledge/page`、`DELETE /admin/knowledge/{id}`、`POST /admin/knowledge/rebuild` |
| 内部检索 | `POST /internal/retrieval/search`（请求头 `X-Internal-Token`） |

## 验收示例

以下命令使用 `BASE` 变量，按后端端口调整（默认 `8080`）：

```bash
BASE=${BASE:-http://127.0.0.1:8080}

# 1. 管理员登录
ATOKEN=$(curl -s -X POST "$BASE/admin/employee/login" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"123456"}' | jq -r '.data.token')

# 2. 用户模拟登录（demo 已预置收货地址 id=1 与演示订单）
UTOKEN=$(curl -s -X POST "$BASE/user/user/login" -H 'Content-Type: application/json' \
  -d '{"code":"demo"}' | jq -r '.data.token')

# 3. 浏览商品（仅上架商品与上架 SKU）
curl -s "$BASE/user/product/list?categoryId=1" -H "authentication: $UTOKEN" | jq

# 4. 按 SKU 加购
curl -s -X POST "$BASE/user/shoppingCart/add" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' -d '{"skuId":1001}'

# 5. 下单（金额由服务端按 SKU 实时价重算，忽略客户端 amount）
ORDER=$(curl -s -X POST "$BASE/user/order/submit" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"addressBookId":1,"payMethod":1,"remark":"curl 验收","shippingType":1}')
ONUM=$(echo "$ORDER" | jq -r '.data.orderNumber')
OID=$(echo "$ORDER" | jq -r '.data.id')

# 6. 模拟支付
curl -s -X PUT "$BASE/user/order/payment" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"orderNumber\":\"$ONUM\",\"payMethod\":1}" | jq

# 7. 查询订单详情：返回 productName / productId / skuId / specJson，不再出现 dishName / setmealId
curl -s "$BASE/user/order/orderDetail/$OID" -H "authentication: $UTOKEN" | jq

# 8. AI 导购（SSE）
curl -s -N -X POST "$BASE/user/chat/stream" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' -d '{"message":"拆封后还能退吗"}'
```

取消订单（状态 1/2 可取消）会回补库存，已支付订单 `pay_status` 置为 `2`。可用 SQL 验证：

```sql
SELECT sku_id, stock FROM product_sku WHERE sku_id = 1001;
SELECT number, status, pay_status, cancel_reason FROM orders ORDER BY id DESC LIMIT 5;
```

## 测试

```bash
mvn clean test        # 后端 117 个测试
cd mall-frontend && npm run build
```

| 测试分组 | 数量 | 覆盖内容 |
| --- | --- | --- |
| 商城业务与接口 | 45 | 商品/SKU、组合套餐、购物车、订单计价/扣库存/取消回补/超时、模拟登录、`Result` 与异常处理 |
| RAG 基础设施 | 32 | 切分、分词、BM25、向量编解码与内存索引、Embedding 客户端、混合检索、知识索引、内部检索接口 |
| 智能导购 Agent | 40 | 意图识别、工具注册与调用、订单/商品工具、会话持久化、Redis 上下文、SSE 事件顺序、工具先行、无检索硬门禁、来源校验、离线降级 |

## 说明与边界

- **范围**：单商户自营商城；不做真实微信/支付宝支付、不做多商户、不做复杂推荐引擎、不做微服务拆分
- **AI 依赖**：使用阿里云百炼 OpenAI 兼容协议，未引入 Spring AI（其 1.x/2.x 依赖 Spring Boot 3/4）；Function Calling 通过自定义 `@AiTool`/`@AiToolParam` + `ToolRegistry` 实现
- **向量存储**：当前为演示规模的内存索引 + MySQL `LONGBLOB` 持久化，检索接口已抽象为 `RetrievalService`/`VectorStore`，可替换为 Redis Stack Vector 或 Milvus
- **前端**：使用 Hash 路由以兼容 Vite 代理与静态部署；默认代理后端 `8080`，可用 `VITE_BACKEND_URL` 覆盖
- **数据说明**：`sql/mall_data.sql` 中商品图片使用外网占位图，离线时前端自动显示首字母渐变占位；真实模型输出依赖所用百炼模型与工作空间
- **安全**：`api.txt`、`.env`、上传目录、构建产物与依赖目录均已 `.gitignore`；请勿把真实 API Key 提交到仓库

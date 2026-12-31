<div align="center">

# 🛍️ 云选商城 · Mall

**一个可运行、可追踪、可验收的 Java 单商户自营商城 + RAG 智能导购/客服系统**

SPU/SKU 双层商品 · 组合套餐 · 库存原子扣减 · 混合检索 Dense + BM25 + RRF · Function Calling · SSE 流式对话

![Java](https://img.shields.io/badge/Java-17%2B-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7.3-6DB33F)
![MyBatis](https://img.shields.io/badge/MyBatis-2.2.0-2F6FEB)
![MySQL](https://img.shields.io/badge/MySQL-8.x-4479A1)
![Redis](https://img.shields.io/badge/Redis-%E5%AF%B9%E8%AF%9D%E4%B8%8A%E4%B8%8B%E6%96%87-DC382D)
![Vue](https://img.shields.io/badge/Vue-3.5%20%2B%20Vite%20%2B%20Element%20Plus-42B883)
![AI](https://img.shields.io/badge/AI-qwen3.8--flash-7C3AED)
![Tests](https://img.shields.io/badge/tests-117%2F117%20passed-brightgreen)

</div>

---

## 界面预览

> 视觉方向「暖白 · 珊瑚橙 · 墨蓝」：用户端 H5 强调轻盈购物感，管理后台采用深色侧边栏 + 数据卡片；AI 导购页单独设计对话气泡、工具标签与来源 Chip。

| 用户登录 | 商城首页 |
| :---: | :---: |
| [![用户登录](docs/screenshots/login.png)](docs/screenshots/login.png) | [![商城首页](docs/screenshots/home.png)](docs/screenshots/home.png) |
| **AI 智能导购 · 流式回答与来源** | **AI 智能导购 · 历史会话** |
| [![AI 导购](docs/screenshots/chat.png)](docs/screenshots/chat.png) | [![历史会话](docs/screenshots/chat-history.png)](docs/screenshots/chat-history.png) |
| **管理后台 · 数据看板** | **管理后台 · 订单管理** |
| [![管理后台看板](docs/screenshots/admin-dashboard.png)](docs/screenshots/admin-dashboard.png) | [![订单管理](docs/screenshots/admin-orders.png)](docs/screenshots/admin-orders.png) |

---

## 目录

- [功能特性](#功能特性)
- [系统架构](#系统架构)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [核心设计](#核心设计)
- [RAG 与智能导购](#rag-与智能导购)
- [接口速览](#接口速览)
- [测试与验收](#测试与验收)
- [项目结构](#项目结构)
- [已知边界](#已知边界)
- [设计参考](#设计参考)

---

## 功能特性

| 模块 | 能做什么 |
| --- | --- |
| **商城业务域** | 由《苍穹外卖》“菜品/套餐/口味”迁移为“商品 SPU / SKU / 组合套餐”；`product` + `product_sku` + `product_combo_item` 三表建模，保留原项目的三层架构与 `Result<T>` / `BaseException` 约定 |
| **组合套餐** | 组合套餐复用 `product(product_type=2)` + 一条默认 SKU + `product_combo_item` 明细；购物车与订单统一按 `skuId` 闭环；下架普通商品会联动下架包含其 SKU 的组合套餐 |
| **用户端购物闭环** | 模拟登录 → 分类/搜索浏览 → SPU 详情选 SKU / 组合套餐加购 → 购物车 → 新增地址 → 下单 → 模拟支付 → 订单详情 / 取消 / 提醒发货 / 再来一单 |
| **库存与计价** | 下单事务内 `UPDATE product_sku SET stock=stock-#{n} WHERE sku_id=? AND status=1 AND stock>=#{n}` 原子扣减；金额由服务端按 SKU 实时价 + 运费计算，不信任客户端 `amount`；取消/拒单/超时回补库存 |
| **订单状态机** | `1 待支付 → 2 待发货 → 3 已发货 → 4 已完成`；仅 1/2 可取消 → `5 已取消`；已支付订单取消置 `pay_status=2` 模拟退款；15 分钟支付超时自动取消、60 分钟发货自动完成 |
| **管理后台** | 数据看板、分类管理、商品与 SKU 管理（图片上传 / 上下架 / 删除）、组合套餐配置、订单发货 / 拒单 / 取消 / 完成、规则文档导入与向量索引重建 |
| **RAG 知识库** | 商品知识库：每个上架 SKU 自动生成文档并随商品变更自动刷新；规则知识库：Markdown/TXT 上传，按标题分节 + 400 字滑动窗口切分；`source_id` / `docTitle` / `chunkIndex` 全链路可追溯 |
| **混合检索** | Dense 余弦召回（qwen3.7-text-embedding-flash，1024 维）+ MySQL `LIKE` 候选 + BM25 关键词打分，加权 RRF 融合并做双重阈值过滤；向量服务异常时自动降级为纯 BM25 |
| **Function Calling** | `@AiTool` + `ToolRegistry` 自动生成 OpenAI `tools` Schema；真实业务工具 `queryOrder` / `cancelOrder` / `searchProductByKeyword`，工具内部绑定当前登录用户并校验数据归属 |
| **智能客服 Agent** | `POST /user/chat/stream` SSE 流式对话；Redis 保存最近 10 轮上下文、MySQL 保存全量消息与来源；历史会话列表；工具先行、无检索硬门禁、取消护栏、来源校验、离线模板降级 |
| **工程质量** | 后端 117 个单元/接口测试全部通过；前端 `npm run build` 通过；已用真实阿里云百炼 `qwen3.8-flash` + `qwen3.7-text-embedding-flash` 完成端到端验收 |

---

## 系统架构

```text
┌──────────────────────────── 浏览器（Vue 3 + Element Plus）────────────────────────────┐
│  用户端 H5：商城首页 / 购物车 / 我的订单 / AI 智能导购                                   │
│  管理后台：数据看板 / 分类 / 商品与 SKU / 组合套餐 / 订单管理 / 知识库管理                 │
└───────────────────────────────────────┬──────────────────────────────────────────────┘
                                        │ Vite 代理 /user /admin /internal /uploads
┌───────────────────────────────────────▼──────────────────────────────────────────────┐
│                         sky-server（Spring Boot 2.7.3）                               │
│  JWT 拦截器（管理端 token / 用户端 authentication）                                    │
│                                                                                        │
│  Controller ──▶ Service ──▶ Mapper（MyBatis XML）──▶ MySQL 8                            │
│       │             │                                                                  │
│       │             ├─▶ Redis：店铺状态 / 缓存 / chat:session:{sessionId}               │
│       │             │                                                                  │
│       ▼             ▼                                                                  │
│  ┌────────────── RAG 检索链路 ──────────────┐   ┌────────────── Agent 链路 ─────────┐  │
│  │ KnowledgeBootstrap → DocumentChunker     │   │ ChatAgentService                    │  │
│  │   ├─ 商品 SKU 文档（source_id=skuId）     │   │  1. 会话 / Redis 最近 10 轮          │  │
│  │   ├─ 规则文档（docTitle/chunkIndex）      │   │  2. 校验 retrievalEnabled / 意图     │  │
│  │   └─ EmbeddingClient → knowledge_chunk   │   │  3. 调用 HybridRetrieval（两域 Top4） │  │
│  │        └─ embedding LONGBLOB             │   │  4. 注入上下文 → 工具规划（非流式）   │  │
│  │ InMemoryVectorStore（余弦）+ BM25（LIKE） │   │  5. ToolInvoker 执行真实业务工具      │  │
│  │        └─ 加权 RRF → 阈值过滤 → TopK     │   │  6. qwen3.8-flash stream=true        │  │
│  └──────────────────┬───────────────────────┘   │  7. 来源校验 → SSE delta/done         │  │
│                     │                           └──────────────────┬──────────────────┘  │
└─────────────────────┼──────────────────────────────────────────────┼─────────────────────┘
                      │ OpenAI 兼容 /embeddings                      │ /chat/completions
                      ▼                                              ▼
              ┌─────────────────────────────────────────────────────────────┐
              │            阿里云百炼（OpenAI 兼容模式）                       │
              │   qwen3.7-text-embedding-flash  ·  qwen3.8-flash             │
              └─────────────────────────────────────────────────────────────┘
```

---

## 快速开始

### 1. 环境要求

- **JDK 17+**（推荐 17/21；本项目在 JDK 21 验证，Lombok 1.18.36）
- **Maven 3.9+**（可用仓库自带 `mvnw` / `mvnw.cmd`，或本机 `mvn`）
- **MySQL 8.x**
- **Redis**（店铺状态 / 缓存 / 对话上下文；Redis 不可用时核心交易与对话缓存会降级）
- **Node.js 18+**（前端）

### 2. 初始化数据库

```bash
mysql -h127.0.0.1 -P3306 -uroot -p < sql/mall_schema.sql
mysql -h127.0.0.1 -P3306 -uroot -p < sql/mall_data.sql
```

默认库名 `mall`。种子数据包含管理员 `admin / 123456`、演示用户 `demo`（默认地址 `addressBookId=1`）、7 个普通商品 + 2 个组合套餐（共 13 个 SKU），以及演示订单 `20250101001`（待发货/已支付）、`20250101002`（待发货，可用于取消工具验收）。

### 3. 启动后端

```bash
mvn clean package -DskipTests
java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

默认端口 `8080`，接口文档：`http://127.0.0.1:8080/doc.html`，根路径 `/` 自动跳转文档。

启用真实百炼模型：

```bash
export AI_BASE_URL='https://<workspace>.cn-beijing.maas.aliyuncs.com/compatible-mode/v1'
export AI_API_KEY="$(tr -d '\r\n' < api.txt)"
export AI_CHAT_MODEL=qwen3.8-flash
export AI_EMBEDDING_MODEL=qwen3.7-text-embedding-flash
java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

首次启动日志会出现 `知识库初始化完成：ruleDocs=3, productDocs=13, vectorSize(rule)=12, vectorSize(product)=13`。若 `8080` 被占用，可在命令末尾加 `--server.port=18080`。

> 不配置 `AI_API_KEY` 也能运行：Embedding 自动切换为本地 256 维哈希向量，对话使用确定性模板回答，同样满足工具先行、来源标注与无命中固定拒答。

### 4. 启动前端

```bash
cd mall-frontend
npm install
npm run dev          # http://127.0.0.1:5173
```

Vite 默认代理后端 `http://127.0.0.1:8080`；如果后端使用 `18080`：

```bash
VITE_BACKEND_URL=http://127.0.0.1:18080 npm run dev
```

生产构建与本地预览：

```bash
npm run build
npm run preview      # http://127.0.0.1:4173（同样支持 VITE_BACKEND_URL）
```

### 5. 演示账号与访问地址

| 入口 | 地址 | 账号 |
| --- | --- | --- |
| 用户端商城 H5 | `http://127.0.0.1:5173/#/login` | 登录码 `demo`（任意非空登录码自动注册） |
| 管理后台 | `http://127.0.0.1:5173/#/admin/login` | `admin / 123456` |
| 接口文档（Knife4j） | `http://127.0.0.1:8080/doc.html` | 管理端请求头 `token`，用户端 `authentication` |

### 6. 体验路径

1. **用户购物**：`demo` 登录 → 首页选择“敏感肌修护保湿面霜” → 选 50ml 规格加入购物车 → 购物车选择默认地址提交订单 → 立即模拟支付 → 我的订单查看详情 / 发货后提醒发货。
2. **AI 导购**：`AI 导购` 页面依次提问：
   - `帮我查一下订单 20250101001 的状态`（调用 `queryOrder`）
   - `这款面霜敏感肌能用吗`（商品 RAG，引用 `skuId`）
   - `拆封后还能退吗`（规则 RAG，引用 `docTitle=退换货政策`）
   - `帮我取消订单 20250101002，我不想要了`（调用 `cancelOrder`）
   - 打开左侧“知识库检索”开关后关闭，再问商品问题 → `知识库中暂无相关信息`
3. **管理后台**：`admin / 123456` 登录 → 数据看板 / 商品与 SKU 编辑 / 组合套餐配置 / 订单发货与拒单 / 知识库上传文档与“重建全部索引”。

### 停止服务

本机运行时按以下顺序停止即可：停止 `npm run dev` 进程 → 停止 `java -jar` 进程（Ctrl+C 或按端口结束）→ 如需关闭 MySQL/Redis，再停止对应服务。数据库数据保留在 MySQL 数据目录中。

---

## 配置说明

后端配置位于 `sky-server/src/main/resources/application.yml` 与 `application-dev.yml`，所有敏感项均可通过环境变量覆盖：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` | `localhost` / `3306` / `mall` | 数据库连接 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `root` / `root` | 数据库账号 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_DATABASE` | `localhost` / `6379` / `0` | Redis |
| `SKY_JWT_ADMIN_SECRET` / `SKY_JWT_USER_SECRET` | `mall-admin-secret` / `mall-user-secret` | JWT 签名密钥 |
| `SKY_SHIPPING_FEE` | `0.00` | 运费（默认包邮） |
| `SKY_UPLOAD_DIR` | `./uploads` | 本地图片上传目录，静态映射 `/uploads/**` |
| `AI_BASE_URL` | DashScope 兼容地址 | 百炼兼容接口地址（建议填工作空间专属地址） |
| `AI_API_KEY` | 空 | 百炼 API Key；为空进入离线演示模式 |
| `AI_CHAT_MODEL` | `qwen3.8-flash` | 对话 / Function Calling 模型 |
| `AI_EMBEDDING_MODEL` | `qwen3.7-text-embedding-flash` | Embedding 模型（1024 维） |
| `AI_CHAT_TIMEOUT_MS` / `AI_EMBEDDING_TIMEOUT_MS` | `60000` / `15000` | AI 接口超时 |
| `RAG_INTERNAL_TOKEN` | `mall-rag-internal` | `/internal/retrieval/search` 的 `X-Internal-Token` |
| `RAG_BOOTSTRAP_ENABLED` | `true` | 启动时自动导入规则并构建商品知识库 |
| `VITE_BACKEND_URL`（前端） | `http://127.0.0.1:8080` | 前端 Vite 代理的后端地址 |

> **安全约定**：API Key 只通过环境变量注入，禁止写入 `application.yml`、SQL、README 或提交到仓库。`.gitignore` 已忽略 `api.txt`、`.env`、上传目录、构建产物与依赖目录。

---

## 核心设计

### 1. 商品 SPU / SKU 与组合套餐

```text
product（SPU）
 ├─ spu_id, name, category_id, price, image, description, selling_point
 ├─ product_type：1 普通商品 / 2 组合套餐
 └─ status：0 下架 / 1 上架；price 自动同步为上架 SKU 最低价

product_sku（SKU）
 └─ sku_id, spu_id, name, spec_json, price, stock, image, status

product_combo_item（组合明细）
 └─ combo_spu_id → 组合套餐 SPU；sku_id → 组合内 SKU；copies 份数
```

- 组合套餐同样是一条 `product(product_type=2)` 记录 + 一条默认 SKU（`spec_json={"套餐":"默认"}`），因此购物车、订单、库存全部复用 SKU 链路。
- 下架普通商品时联动下架包含其 SKU 的组合套餐；商品/SKU 变化会自动触发 `KnowledgeIndexService.reindexProduct(spuId)` 刷新 RAG 知识文档。

### 2. 订单状态机

```text
1 待支付 ──模拟支付──▶ 2 待发货 ──商家发货──▶ 3 已发货 ──签收──▶ 4 已完成
   │                      │
   └── 用户取消 / 超时 ────┴── 取消 / 拒单 ──▶ 5 已取消
```

- 取消操作仅允许 `1 待支付 / 2 待发货`；已支付订单取消/拒单会置 `pay_status=2`（模拟退款）并回补库存
- 支付状态：`0 未支付 / 1 已支付 / 2 已退款`；模拟支付返回 `MOCKPAY{orderNumber}`
- 定时任务（`OrderTask`）：每分钟处理超过 15 分钟的待支付订单；每日处理超过 60 分钟的已发货订单

### 3. 库存与金额

```sql
UPDATE product_sku
SET stock = stock - #{number}
WHERE sku_id = #{skuId}
  AND status = 1
  AND stock >= #{number}
```

- 下单事务内逐项扣减，影响行数不为 1 抛 `StockNotEnoughException` 回滚整个事务
- 取消 / 拒单 / 支付超时回补对应 SKU 库存
- 订单金额 = `Σ(SKU 实时价 × 数量) + 运费配置`，完全由服务端重算

### 4. 外卖 → 商城迁移摘要

| 外卖语义 | 商城语义 |
| --- | --- |
| `dish` / `dish_flavor` | `product`（SPU）+ `product_sku`（`spec_json` 规格） |
| `setmeal` / `setmeal_dish` | `product(product_type=2)` + 默认 SKU + `product_combo_item` |
| 购物车 `dish_id/setmeal_id/dish_flavor` | `sku_id / spu_id / spec_json` |
| 订单明细 `name/dish_id/setmeal_id/dish_flavor` | `product_name/product_id/sku_id/spec_json` |
| 订单打包费 / 餐具 / 派送字段 | `shipping_fee` / 移除餐具字段 / `shipping_type/receive_time` |
| 微信登录 / 支付 / 回调 | 本地模拟登录 `mock_{code}` + 模拟支付 |
| 阿里云 OSS / 百度地图 | 本地 `uploads/` / 移除配送范围校验 |

完整字段映射与端点改造清单见 [MIGRATION_PLAN.md](MIGRATION_PLAN.md)。

---

## RAG 与智能导购

### 1. 知识库构建

| 知识域 | 数据来源 | 切分与元数据 | 更新时机 |
| --- | --- | --- | --- |
| `product` | 上架商品/组合的每个 SKU：名称、SKU 编号、分类、价格、规格、卖点、描述 | 按字符窗口切分；`source_id=skuId`、`doc_title=商品名`、`chunk_index` | 启动时为空全量构建；商品新增/修改/SKU 变更/上下架/删除自动刷新对应 SPU；下架即从知识库移除 |
| `rule` | `resources/knowledge/*.md` 与后台上传的 `.md`/`.txt` | 按 Markdown 标题分节，超长按 400 字 / 重叠 80 字切分；`source_id=文档id`、`doc_title=标题`、`chunk_index` | 启动时为空自动导入；后台上传/删除即时生效；`POST /admin/knowledge/rebuild` 全量重建 |

- 存储：`knowledge_document` 保存原文，`knowledge_chunk` 保存片段与 `embedding`（float32 小端序 1024 维 `LONGBLOB`）
- 向量索引：`InMemoryVectorStore` 启动时从 MySQL 加载有效向量，按 `domain` 过滤做余弦召回；`VectorStore` / `RetrievalService` 已抽象，可替换 Redis Stack Vector 或 Milvus
- 离线模式：未配置 `AI_API_KEY` 时 `EmbeddingClient` 使用 256 维本地哈希向量

### 2. 混合检索

`HybridRetrievalServiceImpl.search(query, topK, domain)`：

1. **Dense 召回**：`qwen3.7-text-embedding-flash` 生成查询向量 → 内存索引余弦相似度排序 → 丢弃低于 `sky.rag.min-dense-score=0.20` 的片段
2. **Sparse 召回**：`TextTokenizer`（中文二元组 + 英文/数字小写词）提取词项 → MySQL `LIKE` 候选召回 → `Bm25Scorer`（k1=1.5，b=0.75）打分
3. **加权 RRF 融合**：

```text
rrf   = 0.6/(60 + rank_dense) + 0.4/(60 + rank_sparse)
score = rrf / ((0.6 + 0.4)/(60 + 1))        // 归一化到 0~1
```

4. 融合分数低于 `sky.rag.min-fused-score=0.30` 过滤，按分数降序返回 TopK（上限 20）
5. 查询 Embedding 失败时自动降级为仅 BM25 召回，不中断接口

返回 `Result<List<RetrievedChunk>>`，字段：`content`、`sourceId`、`score`、`domain`、`docTitle`、`chunkIndex`。

### 3. 对话 Agent 执行流程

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
保存 assistant 消息与来源 → 更新 Redis 最近轮次 → 发送 done
```

- **SSE 事件**：`session`（`{sessionId}`）→ `sources`（`{sources, tools}`）→ `delta`（`{content}` 多次）→ `done`（`{sessionId, finishReason}`）；异常发送 `error`（`{message}`）
- **会话历史**：`GET /user/chat/sessions`（最近 20 个会话）+ `GET /user/chat/history?sessionId=`（完整消息与来源）；Redis 保存最近 10 轮，TTL 24 小时

### 4. Function Calling 工具与约束

| 工具 | 类型 | 行为与约束 |
| --- | --- | --- |
| `queryOrder(orderId)` | 只读 | `orderId` 兼容订单号（如 `20250101001`）或主键；仅可查询当前登录用户订单；返回状态、支付状态、金额、商品明细、物流公司/单号/发货签收时间与物流说明 |
| `cancelOrder(orderId, reason)` | 写操作 | 仅用户明确要求取消时可执行（模型误调用会被服务端拦截）；仅状态 `1 待支付 / 2 待发货` 可取消；事务内回补库存、已支付置 `pay_status=2` |
| `searchProductByKeyword(keyword, categoryId)` | 只读 | 返回上架商品与上架 SKU 的真实 `skuId/specJson/price/stock/卖点`，作为 RAG 的结构化补充；检索关闭时从工具列表中剔除 |

- **工具先行**：规划轮只做规划，其 `content` 不流式输出；订单状态断言只能发生在工具结果返回之后
- **无检索硬门禁**：`retrievalEnabled=false` 或两域均无命中时，非订单问题不调用模型，固定输出 `知识库中暂无相关信息`
- **来源校验**：Prompt 要求 `[来源: skuId=xxx]` / `[来源: docTitle=标题]` / `[来源: tool=工具名]`；流结束后若缺少有效引用，按真实检索/工具集合追加来源尾注
- **离线演示**：未配置 `AI_API_KEY` 时跳过远程模型，使用确定性模板基于真实检索/工具结果作答

### 5. 真实百炼验收记录

| 用户问题 | 实际链路 | 实测结果 |
| --- | --- | --- |
| 帮我查一下订单 20250101001 的状态 | `tools=["queryOrder"]` → 真实订单表 | 待发货、已支付、商品与物流情况，带 `[来源: tool=queryOrder]` |
| 这款面霜敏感肌能用吗 | 商品 RAG（SKU 1002/1001） | 引用敏感肌可用、神经酰胺等描述，标注 `[来源: skuId=1002]`、`[来源: skuId=1001]` |
| 拆封后还能退吗 | 规则 RAG 命中 `退换货政策` chunkIndex=1 | 区分非质量问题与质量问题例外，标注 `[来源: docTitle=退换货政策]` |
| 关闭检索问保湿面霜 | 无检索、非订单 | 仅 1 个 delta：`知识库中暂无相关信息`，`sources=[]`、`tools=[]`，未调用模型 |
| 帮我取消订单 20250101002，我不想要了 | `tools=["cancelOrder"]` | 订单 `status=5`、`pay_status=2`、`cancel_reason=用户不想要了`，SKU 1005 库存 `200→201`；重复取消返回失败原因，不重复退款 |
| 请用商品搜索工具查咖啡价格和库存 | `tools=["searchProductByKeyword"]` | 返回 SKU 1008 真实价格 59.00、库存 180，标注 `[来源: skuId=1008]` |
| 同一会话追问“那它有 50ml 的吗？多少钱？” | Redis 多轮上下文 + 商品 RAG | 结合上文回答 50ml / 129.00 元，带 `[来源: skuId=1001]` |

---

## 接口速览

> 除登录与 SSE 外，所有 JSON 接口统一返回 `Result<T>`（`code=1` 成功、`code=0` 失败）。管理端请求头 `token`，用户端请求头 `authentication`。

**用户端**

| 模块 | 端点 |
| --- | --- |
| 登录 | `POST /user/user/login`（`{"code":"demo"}`） |
| 商品 / 组合 | `GET /user/product/list?categoryId=`、`GET /user/product/{spuId}`、`GET /user/product/search?keyword=&categoryId=`、`GET /user/combo/list?categoryId=`、`GET /user/combo/items/{spuId}` |
| 分类 / 地址 / 店铺 | `GET /user/category/list?type=`、`/user/addressBook/**`、`GET /user/shop/status` |
| 购物车 | `POST /user/shoppingCart/add`、`POST /user/shoppingCart/sub`（body `{"skuId":1001}`）、`GET /user/shoppingCart/list`、`DELETE /user/shoppingCart/clean` |
| 订单 | `POST /user/order/submit`、`PUT /user/order/payment`、`GET /user/order/historyOrders`、`GET /user/order/orderDetail/{id}`、`PUT /user/order/cancel/{id}`、`POST /user/order/repetition/{id}`、`GET /user/order/remindShipment/{id}` |
| AI 对话 | `POST /user/chat/stream`（SSE）、`GET /user/chat/sessions`、`GET /user/chat/history?sessionId=` |

**管理端**

| 模块 | 端点 |
| --- | --- |
| 员工 / 店铺 / 上传 | `POST /admin/employee/login` 等；`PUT /admin/shop/{status}`、`GET /admin/shop/status`；`POST /admin/common/upload` |
| 分类 | `POST /admin/category`、`GET /page`、`PUT`、`DELETE?id=`、`POST /status/{status}?id=`、`GET /list?type=` |
| 商品与 SKU | `POST /admin/product`、`GET /page`、`GET /{spuId}`、`PUT`、`DELETE?ids=`、`GET /list`、`POST /status/{status}?spuId=`；`POST/PUT /admin/product/sku`、`DELETE /admin/product/sku/{skuId}`、`POST /admin/product/sku/status/{status}?skuId=` |
| 组合套餐 | `POST /admin/combo`、`GET /page`、`GET /{spuId}`、`PUT`、`DELETE?ids=`、`POST /status/{status}?spuId=`、`GET /list` |
| 订单 | `GET /admin/order/conditionSearch`、`/statistics`、`/details/{id}`；`PUT /ship/{id}`、`/reject`、`/cancel`、`/complete/{id}` |
| 工作台 / 报表 | `GET /admin/workspace/businessData`、`/overviewOrders`、`/overviewProducts`、`/overviewCombos`；`GET /admin/report/*` |
| 知识库 | `POST /admin/knowledge/import`（multipart：`file`、可选 `title`）、`GET /admin/knowledge/page`、`DELETE /admin/knowledge/{id}`、`POST /admin/knowledge/rebuild` |

**内部接口**

| 端点 | 说明 |
| --- | --- |
| `POST /internal/retrieval/search` | 混合检索，请求头 `X-Internal-Token`，body：`{query, topK, domain}`（`domain` 为 `product` / `rule`） |

---

## 测试与验收

### 1. 自动化测试

```bash
mvn clean test                      # 后端：117 个测试全部通过
cd mall-frontend && npm run build   # 前端：生产构建通过
```

| 测试分组 | 数量 | 覆盖内容 |
| --- | ---: | --- |
| 商城业务与接口 | 45 | 商品/SKU、组合套餐、购物车、订单计价/原子扣库存/取消回补/超时、模拟登录与支付、`Result` 与异常处理 |
| RAG 基础设施 | 32 | 文档切分、分词、BM25、向量编解码与内存索引、Embedding 客户端、混合检索与 RRF、知识索引、内部检索接口 |
| 智能导购 Agent | 40 | 意图识别、工具注册与调用、订单/商品工具、会话与 Redis 记忆、SSE 事件顺序、工具先行、无检索硬门禁、来源校验、离线降级 |

### 2. 核心验收命令

```bash
BASE=${BASE:-http://127.0.0.1:8080}

# 管理员 / 用户登录
ATOKEN=$(curl -s -X POST "$BASE/admin/employee/login" -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"123456"}' | jq -r '.data.token')
UTOKEN=$(curl -s -X POST "$BASE/user/user/login" -H 'Content-Type: application/json' \
  -d '{"code":"demo"}' | jq -r '.data.token')

# 浏览商品 → 按 SKU 加购 → 下单 → 模拟支付
curl -s "$BASE/user/product/list?categoryId=1" -H "authentication: $UTOKEN" | jq
curl -s -X POST "$BASE/user/shoppingCart/add" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' -d '{"skuId":1001}'
ORDER=$(curl -s -X POST "$BASE/user/order/submit" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"addressBookId":1,"payMethod":1,"remark":"curl 验收","shippingType":1}')
ONUM=$(echo "$ORDER" | jq -r '.data.orderNumber')
OID=$(echo "$ORDER" | jq -r '.data.id')
curl -s -X PUT "$BASE/user/order/payment" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' -d "{\"orderNumber\":\"$ONUM\",\"payMethod\":1}" | jq

# 订单详情：返回 productName / productId / skuId / specJson，不再出现 dishName / setmealId
curl -s "$BASE/user/order/orderDetail/$OID" -H "authentication: $UTOKEN" | jq

# 混合检索
curl -s -X POST "$BASE/internal/retrieval/search" \
  -H "X-Internal-Token: mall-rag-internal" -H "Content-Type: application/json" \
  -d '{"query":"有没有适合敏感肌的保湿面霜","topK":3,"domain":"product"}' | jq
curl -s -X POST "$BASE/internal/retrieval/search" \
  -H "X-Internal-Token: mall-rag-internal" -H "Content-Type: application/json" \
  -d '{"query":"拆封后还能退吗","topK":3,"domain":"rule"}' | jq

# AI 导购（SSE）
curl -s -N -X POST "$BASE/user/chat/stream" -H "authentication: $UTOKEN" \
  -H 'Content-Type: application/json' -d '{"message":"拆封后还能退吗"}'
```

检索验收：`domain=product` 的 Top3 为 `skuId=1002 / 1001 / 2001`；`domain=rule` 的 Top1 为 `docTitle=退换货政策, chunkIndex=1`。内部 Token 错误返回 `{"code":0,"msg":"内部接口鉴权失败"}`；非法 `domain` 返回 `{"code":0,"msg":"domain 仅支持 product 或 rule"}`。

---

## 项目结构

```text
.
├── sky-common/                      # Result、PageResult、BaseException 体系、常量、JWT、Properties
├── sky-pojo/                        # Entity / DTO / VO（商城业务 + Knowledge + Chat）
├── sky-server/
│   ├── src/main/java/com/sky/
│   │   ├── controller/admin|user|internal
│   │   ├── service / impl           # 商品、组合、订单、购物车、知识索引等
│   │   ├── mapper/                  # MyBatis Mapper 接口
│   │   ├── ai/
│   │   │   ├── chat/                # ChatController 依赖：ChatAgentService、ChatSessionService、OrderIntentDetector
│   │   │   ├── llm/                 # OpenAI 兼容 Chat 客户端（工具规划 + stream）
│   │   │   ├── memory/              # Redis chat:session:{id} 最近 10 轮
│   │   │   └── tool/                # @AiTool、ToolRegistry、ToolInvoker、OrderTools、ProductTools
│   │   └── rag/
│   │       ├── bootstrap/           # KnowledgeBootstrap 启动初始化
│   │       ├── chunk/               # DocumentChunker
│   │       ├── embedding/           # EmbeddingClientImpl、VectorCodec
│   │       ├── vector/              # VectorStore、InMemoryVectorStore
│   │       └── retrieval/           # HybridRetrievalServiceImpl、TextTokenizer、Bm25Scorer
│   └── src/main/resources/
│       ├── mapper/*.xml             # MyBatis XML
│       └── knowledge/*.md           # 预置规则知识库（退换货政策/物流说明/优惠规则）
├── sky-server/src/test/             # 117 个单元/接口测试
├── mall-frontend/                   # Vue 3 + Vite + Element Plus
│   ├── src/views/user/              # UserLogin、MallHome、CartView、OrdersView、ChatView
│   ├── src/views/admin/             # AdminLogin、Dashboard、Categories、Products、Combos、Orders、Knowledge
│   ├── src/layouts/                 # UserLayout、AdminLayout
│   └── src/{api,stores,router,utils,styles}
├── sql/
│   ├── mall_schema.sql              # 业务表 + knowledge_* + chat_*
│   └── mall_data.sql                # 演示数据
├── docs/screenshots/                # README 界面截图
├── MIGRATION_PLAN.md                # 阶段 0 迁移方案与字段映射
└── README.md
```

---

## 已知边界

- **范围边界**：单商户自营商城；不做真实微信/支付宝支付、不做多商户、不做复杂推荐引擎、不做微服务拆分
- **模拟能力**：登录（任意非空 `code` 生成本地用户）与支付（`MOCKPAY` 流水）均为演示实现，不接第三方
- **AI 依赖**：使用阿里云百炼 OpenAI 兼容协议，未引入 Spring AI（其 1.x/2.x 依赖 Spring Boot 3/4）；Function Calling 通过自定义 `@AiTool`/`@AiToolParam` + `ToolRegistry` 实现
- **向量存储**：当前为演示规模的内存索引 + MySQL `LONGBLOB`；`RetrievalService` / `VectorStore` 已抽象，可替换为 Redis Stack Vector / Milvus；重启后从 MySQL 恢复
- **知识文档**：商品文档随上架 SKU 自动生成；手动删除商品文档后需通过“重建全部索引”恢复；规则文档切分按纯文本窗口，不解析复杂表格/附件
- **前端**：使用 Hash 路由以兼容 Vite 代理与静态部署；默认代理后端 `8080`，可用 `VITE_BACKEND_URL` 覆盖；`sql/mall_data.sql` 中商品图使用外网占位图，离线时显示首字母渐变占位
- **模型输出**：真实回答依赖所选百炼模型与工作空间；离线模式仅做确定性模板拼接，不代表真实大模型效果

---

## 设计参考

| 来源 | 借鉴内容 |
| --- | --- |
| 黑马程序员《苍穹外卖》 / [shuhongfan/sky-take-out](https://github.com/shuhongfan/sky-take-out) | Maven 多模块基线、`Controller → Service → Mapper` 三层、`Result<T>` / `PageResult` / `BaseException` / `GlobalExceptionHandler`、`@AutoFill`、MyBatis XML 风格 |
| [MIGRATION_PLAN.md](MIGRATION_PLAN.md) | 外卖 → 商城的字段映射、端点改造与阶段规划（阶段 1 业务域迁移 → 阶段 2 RAG → 阶段 3 Agent） |
| 阿里云百炼 OpenAI 兼容接口 | `qwen3.8-flash` 对话 / Function Calling、`qwen3.7-text-embedding-flash` 1024 维 Embedding |
| Cormack et al., *Reciprocal Rank Fusion outperforms Condorcet and individual Rank Learning Methods* (2009) | 加权 RRF 融合 Dense 与 BM25 排名 |
| Okapi BM25 | 关键词召回打分（k1=1.5，b=0.75） |
| Spring Boot / MyBatis / PageHelper / Knife4j / Vue 3 / Element Plus 官方文档 | 后端与前端基础框架 |

**本项目的取舍**：保持 Spring Boot 2.7.3 不升级，AI 能力用现有 `RestTemplate` + 自定义 `@AiTool` 实现；向量存储选“内存索引 + MySQL BLOB”，避免引入 Redis Stack / Milvus 中间件；订单/库存/物流等实时数据强制走工具调用，不交给 RAG 生成；无检索或知识库无命中时固定拒答，保证回答可追溯、不编造。

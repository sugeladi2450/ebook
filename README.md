# 电子书店（Ebook Bookstore）

一个基于 React 和 Spring Boot 开发的前后端分离网上书店项目。系统覆盖图书浏览与检索、用户注册登录、购物车、收货地址、订单结算、个人资料、消费统计，以及面向管理员的图书、用户、订单和销售统计管理功能。

## 功能概览

### 普通用户

- 注册，并使用用户名、邮箱或手机号登录
- 浏览图书、按描述和价格语义搜索、查看好友购书推荐
- 在详情页评分、发表书评和回复，已购用户发评时显示购买标记
- 将图书加入购物车、调整购买数量和移除商品
- 从购物车结算或直接购买图书
- 查看历史订单
- 管理个人资料和收货地址
- 修改登录密码
- 查看个人消费及购书统计
- 使用智能助手查询实时库存和模拟竞争对手价格
- 使用 ReAct 导购 Agent 获取图书推荐并通过 RAG 查询退换货与会员政策

### 管理员

- 查看、启用和禁用用户
- 新增、编辑、删除和查询图书
- 查看全站订单
- 按图书或用户查看销售统计

## 在 Windows 本地运行

准备 Docker Desktop（Linux 容器）、PowerShell 7、JDK 21 或 25、Node.js 22.18+。在仓库根目录执行。首次启动会拉取镜像并安装依赖。

~~~powershell
npm run dev
npm run verify
~~~

打开 [书城](http://localhost:5173)，演示用户 `coursework` 和管理员 `admin` 的本地初始密码均为 `admin123`。请仅用于本机开发。`npm run verify` 通过网关只读检查库存、评论、登录、购物车、推荐和语义检索，需要下述模型和示例书目。

- **语义检索**使用 Xenova/bge-small-zh-v1.5 的 ONNX 模型。在启动前把 `model.onnx`、`tokenizer.json` 和配置文件放到 `.models/bge-small-zh-v1.5/`，也可以设置 `EMBEDDING_MODEL_DIR` 为绝对路径。权重不随代码提交。缺少模型时其余功能可启动，语义检索返回 503。DeepSeek 对话另需 API Key。
- **运行管理**。服务在后台运行，日志位于 `.coursework-runtime/`。重复执行启动命令会复用本项目进程。修改配置或 Java 源码后先执行 `npm run coursework:stop`，再执行 `npm run dev`。停止容器可用 `pwsh -File scripts/stop-coursework.ps1 -StopInfrastructure`，数据卷保留。
- **开发入口**。`npm run coursework:start` 仅启动基础设施和后端。`npm run frontend:dev` 单独启动 Vite。根目录 `docker compose up -d` 仅用于[库存服务容器演示](docs/coursework/evidence/作业12.md)，使用独立端口 18081。
- **测试**。`npm run backend:test` 执行 JUnit，数据库上下文使用 H2。模型相关测试在缺少权重时跳过。`npm run frontend:build` 构建前端。`npm run coursework:check-links` 校验[演示指南](docs/coursework/README.md)中的本地链接。

## 架构与一致性

React → Spring Cloud Gateway（8088）→ 书城服务（8080）→ 库存服务（8081）。前端默认请求 `http://localhost:8088`，可用 `VITE_API_BASE_URL` 覆盖。Java 进程使用本地开发配置，主服务启用 `coursework`。MySQL 3307 实例保留订单和库存两个独立逻辑库，Seata AT 协调跨库写入。

| 场景 | 实现与验证 |
| --- | --- |
| 库存 | `ebook_inventory.inventory` 为准，列表按每批最多 100 本查询。Redis 详情缓存命中后仍取实时库存。网关仅对数字 ID 详情 GET 限流。 |
| 下单 | Kafka 消费异步任务，SSE 或状态接口返回结果。`simulateFailure=true` 仅供本地演示回滚。 |
| 书评 | MongoDB 存储书评和嵌套回复。GET `/api/reviews/{bookId}` 返回分页与统计，登录后可 POST 书评或向 `/{reviewId}/replies` 追加回复。 |
| 好友推荐 | Neo4j 保留示例好友关系。启动时首次补录历史订单，后续按已完成订单写入 PURCHASED，已购图书会从推荐中消失。 |
| 语义搜书 | Milvus 按 book_id 保存 512 维向量、价格和分类。启动时分页补缺，图书新增、修改、删除后增量同步。可用 [Attu](http://localhost:8011) 连接 `milvus:19530`。 |

[MySQL 变更表](deploy/coursework/sync.sql)在源表写入时记录待处理项。[后台任务](bookstore-backend/src/main/java/com/example/bookstore/semantic/CatalogProjection.java)默认每 3 秒轮询，检测到未结束的 AT 分支时延后同步。同步成功后按版本确认，失败保留待重试。图谱与向量库为最终一致，高负载、服务断连或长期未清的 undo_log 会增加延迟。单实例开发环境运行，未实现多实例任务协调。

## 主要页面

| 路径 | 页面 |
| --- | --- |
| `/` | 图书列表与搜索 |
| `/books/:bookId` | 图书详情 |
| `/login` | 用户登录 |
| `/register` | 用户注册 |
| `/cart` | 购物车 |
| `/orders` | 用户订单 |
| `/statistics` | 用户消费统计 |
| `/assistant` | AI 智能助手与 Function Calling 执行轨迹 |
| `/shopping-agent` | ReAct 导购 Agent、图书推荐、RAG 政策问答与执行日志 |
| `/profile` | 个人资料与收货地址 |
| `/admin/users` | 用户管理 |
| `/admin/books` | 图书管理 |
| `/admin/orders` | 全站订单管理 |
| `/admin/statistics` | 管理统计 |

## 主要后端接口

| 模块 | 基础路径 | 说明 |
| --- | --- | --- |
| 认证 | `/api/auth` | 登录、注册 |
| 用户 | `/api/users` | 资料和密码修改 |
| 密码安全 | `/api/security` | 获取密码传输加密公钥 |
| 图书 | `/api/books` | 图书列表、详情、增删改 |
| 购物车 | `/api/cart` | 购物车查询、添加和删除 |
| 地址 | `/api/users/{userId}/addresses` | 收货地址管理 |
| 订单 | `/api/orders` | 订单查询及结算 |
| 用户统计 | `/api/statistics` | 个人消费统计 |
| 智能助手 | `/api/assistant/chat` | 调用模型查询库存和模拟竞品价格 |
| 导购 Agent | `/api/shopping-agent` | 书目检索、政策 RAG 和 ReAct 执行轨迹 |

## AI 智能助手配置

智能助手使用 DeepSeek Responses API 的 Function Calling。API Key 只配置在后端环境变量中，
不要写入前端代码或提交到版本库。

PowerShell 示例：

```powershell
$env:DEEPSEEK_API_KEY = "你的 DeepSeek API Key"
$env:DEEPSEEK_MODEL = "deepseek-flash"
npm run dev
```

可选环境变量：

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `DEEPSEEK_API_KEY` | 无 | DeepSeek API Key，使用智能助手时必须设置 |
| `DEEPSEEK_MODEL` | `deepseek-flash` | Responses API 使用的模型 |
| `DEEPSEEK_BASE_URL` | `https://api.deepseek.com` | DeepSeek API 基础地址 |
| `DEEPSEEK_TIMEOUT_SECONDS` | `30` | 模型请求超时时间 |
| `COMPETITOR_TIMEOUT_MS` | `800` | 模拟竞争对手价格接口超时时间 |

启动后访问 `http://localhost:5173/assistant`。推荐演示问题：

```text
帮我查一下 ISBN 为 9787208194601 的书还有多少本，顺便看看别家卖多少钱
```

页面会展示模型触发的 `check_inventory` 和 `get_competitor_price`、函数参数、
本地执行结果以及模型最终生成的自然语言回答。后端控制台也会打印每次 Tool Call。

异常处理演示：

- 输入字母或位数错误的 ISBN，Tool 会返回 `INVALID_ISBN`，模型应请用户更正；
- 使用 ISBN `00000` 查询竞争对手价格，会稳定触发模拟超时，模型应说明暂时无法查询并建议重试。

## ReAct 导购 Agent 与政策 RAG

启动项目后访问 `http://localhost:5173/shopping-agent`。推荐演示问题：

```text
我想要一本关于 Java 编程的书，另外如果买了不喜欢，拆了塑封还能退吗？
```

Agent 会先调用 `search_book_catalog` 查询数据库中的真实书目，再调用
`query_store_policy` 检索已切分并向量化的政策文档，最后结合两个 Observation
生成回答。页面会展示完整的 Thought → Action → Observation 执行日志。

作业 3 的架构、评分点对应关系、运行方法和测试说明详见
[`docs/作业3-实现说明.md`](docs/作业3-实现说明.md)。

## License

本项目暂未声明开源许可证。如需公开发布或用于商业用途，请先补充许可证并确认相关图片、图书封面和演示数据的使用授权。

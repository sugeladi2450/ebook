# 电子书店项目 Bug 全量清单

> 排查日期：2026-10-23
> 排查对象：`D:\项目\ebook`（bookstore-backend / bookstore-frontend）
> 排查方式：静态通读 + 真实编译 + 真实启动 + 真实 HTTP 请求验证 + 单元测试 + 数据库核对
> 本文档只列问题与方案，**未改动任何业务代码**

---

## 0. 先说结论

| 检查项 | 结果 |
|---|---|
| 后端编译（`mvnw clean test-compile`，JDK 25） | 通过（上一轮的 `request.getStock()` 编译错误已修好） |
| 前端构建（`npm run build`） | 通过，产物 1.38 MB 单包（仅体积告警） |
| 后端启动 | 通过，`/api/books` 200，知识库 `READY` / 9 个分块 / 512 维 |
| 单元测试（`mvnw test`） | **失败 8 个用例**（拦截器 4、Catalog 1、Agent 2、Assistant 1 中的 2 个 Agent 用例） |
| 数据库（MySQL 8.0.42） | 11 本书、5 个用户、3 笔订单；含 2 条调试残留脏数据 |
| 安全实测 | **未登录 / 普通顾客都能拿到管理员数据**，实测成功 |

**共 41 项问题**：P0 5 项、P1 11 项、P2 13 项、P3 12 项。
其中 **9 项已用真实请求复现**（下表格中标「已验证」），不是推测。

### 最关键的一句话

这个项目现在**不是「有 bug」，而是「谁都能当管理员」**：源码里写死的 JWT 密钥可以用 10 行 Python 伪造出 `role=ADMIN` 的 token，我用它成功读取了全部用户列表；同时所有「我的购物车 / 我的订单 / 我的地址 / 我的统计 / 管理端」接口都信任 URL 里的 `userId`、`adminId`，改成 1（管理员）就能读管理员的数据。这两条不修，其它功能做得再好都没有意义。

---

## 1. 优先级总表（按修复顺序）

| 编号 | 问题一句话 | 类型 | 严重度 | 置信度 | 修复推荐度 | 工作量 |
|---|---|---|---|---|---|---|
| **P0** | | | | | | |
| B01 | JWT 默认密钥硬编码，可伪造管理员 token（已验证） | 安全-认证绕过 | 致命 | 已验证 | 必须立刻修 | 0.5h |
| B02 | 管理端接口信任客户端 `adminId`，顾客可直接调管理接口（已验证） | 安全-垂直越权 | 致命 | 已验证 | 必须立刻修 | 2h |
| B03 | 修改资料接口不校验归属，可改任意用户资料（已验证） | 安全-水平越权 | 致命 | 已验证 | 必须立刻修 | 0.5h |
| B04 | 购物车/订单/地址/统计全部用 URL 里的 `userId`（已验证） | 安全-水平越权 | 致命 | 已验证 | 必须立刻修 | 3h |
| B05 | 模型目录不存在或从别的目录启动 → 后端起不来 | 可用性 | 高 | 高 | 必须修 | 2h |
| **P1** | | | | | | |
| B06 | 注册接口接受客户端 `balance`，余额可自填（已验证） | 业务-数据可信 | 高 | 已验证 | 强烈建议 | 0.5h |
| B07 | 余额完全不参与交易，扣款异常类从未使用 | 业务-逻辑缺失 | 中 | 高 | 强烈建议 | 决策后 4h |
| B08 | 加购不校验库存，可加 999 本（已验证） | 业务-校验缺失 | 高 | 已验证 | 强烈建议 | 1h |
| B09 | 下单「读-改-写」无锁，并发必然超卖 | 并发-数据一致性 | 高 | 高 | 强烈建议 | 2h |
| B10 | 金额单位三套规则，低于 ¥10 放大 100 倍 | 数据-单位不一致 | 高 | 高 | 强烈建议 | 1.5h |
| B11 | 401 无全局处理，token 过期后「像登录、数据全空」 | 前端-错误处理 | 高 | 高 | 强烈建议 | 1h |
| B12 | 管理端图书列表无需登录即可访问（已验证） | 安全-信息泄露 | 中高 | 已验证 | 强烈建议 | 0.5h |
| B13 | DeepSeek 用的是 `/responses` + `deepseek-flash`，大概率不存在 | 集成-接口错配 | 高 | 中 | 强烈建议 | 4h |
| B14 | AI 两个接口完全公开且无限流，可被刷爆额度 | 安全-成本滥用 | 中高 | 高 | 强烈建议 | 2h |
| B15 | 禁用账号后旧 token 仍可用最长 24h，「封号不生效」 | 安全-会话失效 | 中高 | 高 | 强烈建议 | 2h |
| B16 | 修改密码后旧 token 仍有效，无法踢出攻击者 | 安全-会话失效 | 中 | 高 | 建议 | 2h |
| **P2** | | | | | | |
| B17 | 订单状态写死 `done`，没有支付/取消/发货流程 | 业务-状态机缺失 | 中 | 高 | 建议 | 1-2 天 |
| B18 | 更新图书不带 `stock` 会把库存清零 | 业务-默认值错误 | 中 | 高 | 建议 | 0.2h |
| B19 | 邮箱不唯一，同邮箱登录可能直接 500 | 数据-约束缺失 | 中高 | 中高 | 建议 | 1h |
| B20 | 购物车表无 `(user,book)` 唯一约束，并发加购产生重复行/500 | 并发-约束缺失 | 中 | 中高 | 建议 | 1h |
| B21 | 畸形 JSON / 参数类型错误返回 Spring 默认错误体，没有 `message`（已验证） | 后端-异常处理 | 中低 | 已验证 | 建议 | 1h |
| B22 | ISBN 无唯一约束，已有重复数据，AI 查库存可能查错书 | 数据-约束缺失 | 中 | 高 | 建议 | 0.5h |
| B23 | RSA 密钥对每次重启重新生成，页面缓存的公钥失效 | 安全-配置 | 中低 | 高 | 建议 | 1.5h |
| B24 | 搜索每次按键都请求全量书目，且只覆盖前 100 本 | 前端-性能/正确性 | 中 | 高 | 建议 | 2h |
| B25 | 统计把全表订单读进内存聚合，无 SQL 聚合、无分页 | 性能 | 中 | 高 | 建议 | 4h |
| B26 | 单元测试 8 个失败，`npm run backend:test` 必红（已验证） | 质量-测试失效 | 中 | 已验证 | 建议 | 2h |
| B27 | `/api/users/register`、`/api/users/login` 是打不通的死接口 | 后端-冗余代码 | 中低 | 高 | 建议 | 0.3h |
| B28 | 登录/注册密码明文过网，只有改密码用了 RSA | 安全-传输 | 中 | 高 | 建议 | 部署层 0.5h |
| B29 | `init.sql` 需手工跑且会 `DROP DATABASE`；新库空表无法登录 | 部署-可复现性 | 中 | 高 | 建议 | 2h |
| **P3** | | | | | | |
| B30 | `getCurrentUser` 的 `JSON.parse` 无 try/catch，脏数据白屏 | 前端-健壮性 | 低 | 高 | 可选 | 0.2h |
| B31 | 详情页优先用路由 state 里的旧库存/旧价格 | 前端-数据新鲜度 | 低 | 高 | 可选 | 0.5h |
| B32 | 购物车不能改数量，只能删了重加 | 功能缺失 | 低 | 高 | 可选 | 4h |
| B33 | 结算弹窗点「管理地址」后返回，已勾选商品全丢 | 前端-交互 | 低 | 高 | 可选 | 1h |
| B34 | 选「今天/近7天」后下拉框自动变回「自定义」 | 前端-交互 | 低 | 高 | 可选 | 0.5h |
| B35 | 订单无明细时书名显示空白而不是「未知书籍」 | 前端-边界 | 低 | 高 | 可选 | 0.1h |
| B36 | 轮播图定时器每次都重建；`banners` 为空会算出 NaN | 前端-边界 | 低 | 高 | 可选 | 0.3h |
| B37 | `API_BASE_URL` 写死 localhost:8080，Vite 代理成摆设 | 部署-配置 | 中低 | 高 | 可选 | 0.5h |
| B38 | 未登录也能看到「购物车/订单/我的」导航，点了才跳登录 | 前端-体验 | 低 | 高 | 可选 | 0.2h |
| B39 | 注册接口已返回 token，前端却丢掉、要求再登录一次 | 前端-体验 | 低 | 高 | 可选 | 0.3h |
| B40 | 调试残留：接口里 `sleep(300)`、大量死代码、commonPool 跑阻塞任务 | 代码卫生 | 低 | 高 | 可选 | 1h |
| B41 | 数据库有调试脏数据（id 13/14 书名乱码、重复 ISBN） | 运维-数据 | 低 | 已验证 | 可选 | 0.2h |

---

## 2. P0 详细说明

### B01 JWT 默认密钥硬编码，任何人可伪造管理员身份

- **类型**：安全漏洞 / 认证绕过 / 硬编码凭据（CWE-798 + CWE-347）
- **通俗解释**：发门禁卡的密钥直接写在了代码里，还带默认值。任何拿到源码的人（同学、助教、GitHub 访客）都能自己做一张「管理员卡」，服务器验签会通过。
- **触发场景**：拿到源码后，用默认串 `bookstore-jwt-secret-key-for-demo-2026-please-change-in-production` 自签一个 `{"role":"ADMIN","userId":1}` 的 HS512 token，直接请求任何管理接口。不需要知道 admin 密码。
- **置信度**：**已验证**。我用 Python 标准库自签 token，请求 `GET /api/admin/users?adminId=1` 返回 `200`，并拿到 admin 的邮箱、余额。
- **涉及范围**：`JwtTokenProvider.java:20-27` 的 `@Value` 默认值；`application.yml` 里根本没有 `jwt.*` 配置，所以线上一定走默认值。全部 `/api/**` 鉴权路径。
- **严重程度**：致命（等于没有鉴权）
- **修复推荐度**：必须立刻修，优先级高于一切功能
- **建议修复方案**：
  1. `application.yml` 增加 `jwt.secret: ${JWT_SECRET:}`，删掉代码里的默认串；
  2. 启动时校验：长度为 0 或等于示例串 → `throw new IllegalStateException("必须配置 JWT_SECRET（>=64 字节随机值）")`，宁可起不来也不要静默用弱密钥；
  3. 生成方式：`openssl rand -base64 64`；
  4. 已泄露的默认密钥视为作废，上线前轮换一次。
- **不修的影响**：任何看过源码的人都能读全部用户手机号/邮箱、禁用任意账号、改任意图书价格与库存。这是答辩时最容易被问穿的一点。

### B02 管理端接口信任客户端传的 `adminId`，顾客可直接调用

- **类型**：安全漏洞 / 垂直越权（IDOR + 信任客户端身份）
- **通俗解释**：管理接口不看你 token 里是谁，只看你 URL 里说「我是谁」。顾客把 `adminId=1`（管理员 ID）填进去，服务层就认为「哦，1 号是 ADMIN，放行」。
- **触发场景**：任意已登录顾客请求 `GET /api/admin/users?adminId=1&page=0&size=10`，或 `GET /api/admin/orders?adminId=1`，或 `PUT /api/admin/users/3/disable?adminId=1`。
- **置信度**：**已验证**。新注册的普通顾客 token 请求用户列表 → `200`，返回含 admin 在内的全部用户（邮箱、余额、状态）；请求管理端订单 → `200`，返回全部订单。写接口走同一个 `ensureAdmin(adminId)`，逻辑上同样可禁用他人账号。
- **涉及范围**：
  - `AdminUserController.java:31,35,40,43,47,51`
  - `AdminOrderController.java:32,37`
  - `AdminStatisticsController.java:33,37,42,46`
  - 服务层 `AdminUserServiceImpl.ensureAdmin`、`OrderServiceImpl.getAdminOrders`、`StatisticsServiceImpl.ensureAdmin` 全部以参数 `adminId` 为判断依据
- **严重程度**：致命（可禁用全站用户、看全站订单）
- **修复推荐度**：必须立刻修
- **建议修复方案**：
  1. 控制器删除 `adminId` 请求参数，从 `HttpServletRequest.getAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR)` 取 `JwtUser`；
  2. 在 `JwtAuthenticationInterceptor` 里统一加规则：`path.startsWith("/api/admin/")` 且 `!"ADMIN".equals(user.role())` → 403（现在只校验了图书写操作，见 `:55`）；
  3. 服务层签名改成 `getUsers(int page, int size)`，不再收 `adminId`；如需二次校验，查库用 token 里的 userId；
  4. 同步改前端 `adminUserService.js`、`orderApiService.js`、`statisticsApiService.js`，去掉 `adminId` 查询参数。
- **不修的影响**：管理后台对顾客完全敞开；配合 B01 则等于后台无门。

### B03 修改资料接口不校验归属，可改任意用户资料

- **类型**：安全漏洞 / 水平越权（IDOR）
- **通俗解释**：`PUT /api/users/{id}` 里的 `{id}` 想填谁就填谁，服务层只按 id 查库然后覆盖，不检查「你是不是这个 id」。
- **触发场景**：顾客 A 登录后，把 id 换成顾客 B 的 id，提交新的昵称/手机号/邮箱。若把 B 的邮箱改成自己的邮箱，再配合「邮箱登录」，就可能接管 B 的账号。
- **置信度**：**已验证**。顾客 A 的 token 修改顾客 B（id=9）的 `nickname`/`email`，返回 `200`，B 的资料被改成 `HACKED / hacked@e.com`。
- **涉及范围**：`UserController.java:41-47`（`@PutMapping("/{id}")`）、`UserServiceImpl.updateProfile:82-105`；改密码接口 `:49-56` 同样是任意 id（因需原密码，危害略低）。
- **严重程度**：致命（账号接管链）
- **修复推荐度**：必须立刻修
- **建议修复方案**：路由改为 `PUT /api/users/me`，userId 从 token 取；或保留路径但在控制器里 `if (!id.equals(currentUser.userId())) throw new ForbiddenOperationException(...)`。改密码同理。
- **不修的影响**：任意登录用户可篡改他人联系方式，制造「邮箱登录串号」；被改的人还收不到任何通知。

### B04 购物车 / 订单 / 地址 / 统计全部信 URL 里的 `userId`

- **类型**：安全漏洞 / 水平越权（IDOR），系统性
- **通俗解释**：所有「我的 XX」接口都用「你告诉我的用户 id」去查数据，而不是「你 token 里的用户 id」。把 URL 里的数字一改，就能看别人的购物车、订单、收货地址、消费统计。
- **触发场景**：登录后把 `/api/cart?userId=8` 改成 `?userId=1`；或 `/api/orders?userId=1`；或 `/api/users/1/addresses`；或 `/api/statistics/me?userId=1`。地址接口还支持 PUT/DELETE，能删别人地址。下单接口 body 里的 `userId` 同理，可以替别人下单。
- **置信度**：**已验证**。新顾客 token 读 userId=1 的地址（拿到「12 / 13211232211 / 北京市海淀区」）、订单（3 笔）、统计（消费明细）全部 `200`。
- **涉及范围**：
  - `CartController.java:36,46`
  - `OrderController.java:38`（`@RequestParam userId`）、`CheckoutRequest.userId`、`DirectCheckoutRequest.userId`
  - `StatisticsController.java:31`
  - `ShippingAddressController.java:33,38,45,53`（路径里的 `{userId}`）
  - 服务层 `CartServiceImpl`、`OrderServiceImpl`、`ShippingAddressServiceImpl` 全部只按传入 id 查
  - 前端 `cartApiService.js`、`orderApiService.js`、`addressApiService.js`、`statisticsApiService.js` 都在传 `localStorage` 里的 id
- **严重程度**：致命（隐私 + 可写）
- **修复推荐度**：必须立刻修
- **建议修复方案**：
  1. 写一个 `CurrentUser` 解析工具（或直接在 Controller 方法加 `HttpServletRequest`），从 `CURRENT_JWT_USER` 取 userId；
  2. 删除所有 `userId` 请求参数与 `userId` 请求体字段；服务层签名同步去掉；
  3. 地址改为 `/api/users/me/addresses`；
  4. 用 `SecureBookController` 里已有的写法（`request.getAttribute(CURRENT_USER_ATTR)`）作为模板，全项目统一。
  5. 兼容期可保留参数但强制覆盖为 token 里的 id（忽略客户端值）。
- **不修的影响**：任意顾客可遍历 1..N 拿到全部用户的姓名、手机号、详细住址、消费金额、订单内容；可删改他人地址；可替他人下单刷库存。属于「个人信息泄露」级别的事故。

### B05 模型目录缺失 / 从错误目录启动 → 后端直接起不来

- **类型**：可用性 / 启动期强依赖
- **通俗解释**：`TextEmbeddingService` 在启动时就要加载 182MB 的本地向量模型，路径写死成「当前目录的上一级 `.models/bge-small-zh-v1.5`」，加载失败直接抛异常终止整个 Spring 启动。也就是说，书店的图书浏览功能会因为一个 AI 检索模型没找到而全站不可用。
- **触发场景**：
  1. 新机器 `git clone`（`.gitignore` 排除了 `.models`）；
  2. 用 `java -jar` 或在项目根目录启动（相对路径变成 `<root>/../.models`）；
  3. 打包给老师/助教，只给 jar 不给模型；
  4. 模型文件损坏或 ONNX Runtime 平台不匹配。
- **置信度**：高。代码路径确定（`TextEmbeddingService.java:32-33, 53`）；本项目日常通过 `npm run dev` / `scripts/dev.mjs` 从 `bookstore-backend` 目录启动，恰好能命中正确路径，所以问题被掩盖。
- **涉及范围**：`TextEmbeddingService.java`、`PolicyRagService.java`（构造依赖它）、整个 Spring 上下文；`README.md` 的启动说明。
- **严重程度**：高（换个目录 100% 起不来）
- **修复推荐度**：必须修
- **建议修复方案**：
  1. 路径改为可配置：`@Value("${app.embedding.model-dir:../.models/bge-small-zh-v1.5}")`，支持绝对路径与环境变量；
  2. 加载失败只 `logger.error` 并降级：`embed()` 返回零向量、`PolicyRagService.status()` 返回 `NOT_READY`，让图书/订单功能照常可用；
  3. 或者把模型放进对象存储/首次启动自动下载，避免 182MB 进仓库；
  4. README 明确「必须从 `bookstore-backend` 目录启动，或设置 `EMBEDDING_MODEL_DIR`」。
- **不修的影响**：交付/演示环境一旦路径不同，后端启动即失败，看起来像「整个项目坏了」。

---

## 3. P1 详细说明

### B06 注册接口接受客户端 `balance`，余额可自填

- **类型**：业务逻辑 / 不可信输入
- **通俗解释**：注册时可以把「账户余额」一起提交，服务端原样存库。等于开户时自己往存折上写数字。
- **触发场景**：`POST /api/auth/register`，body 里加 `"balance": 999999999`。
- **置信度**：**已验证**。注册返回的用户对象 `balance: 999999999`，管理端「用户管理」页会显示「¥ 9999999.99」。
- **涉及范围**：`RegisterUserRequest.java:28`（`Long balance` 无任何校验）、`UserServiceImpl.java:59`。
- **严重程度**：高（一旦接入支付/扣款就是资金漏洞）
- **修复推荐度**：强烈建议
- **建议修复方案**：删除该字段，服务端固定 `0L`；如确需预充值，单独做管理端接口 + `@Min(0)` + 审计日志。
- **不修的影响**：余额数据完全不可信；管理端排名/风控被污染；后续做「余额支付」时直接可白嫖。

### B07 余额字段完全不参与交易，扣款异常类是死代码

- **类型**：业务逻辑缺失 / 死代码
- **通俗解释**：数据库有 `balance`、页面上显示「余额」，但整个下单流程一分钱都不扣。项目里甚至写了一个 `InsufficientBalanceException`，但没有任何地方抛出它。
- **触发场景**：任意下单；或查看「我的/用户管理」里的余额展示。
- **置信度**：高。全局搜索 `getBalance/setBalance` 只有 DTO 映射与注册赋值；`InsufficientBalanceException` 零引用；`GlobalExceptionHandler` 也没给它注册 handler。
- **涉及范围**：`OrderServiceImpl.checkout/directCheckout`、`User.balance`、`UserResponse.balance`、`AdminUserResponse.balance`、`InsufficientBalanceException`。
- **严重程度**：中（功能语义错误，非崩溃）
- **修复推荐度**：强烈建议（先做产品决策）
- **建议修复方案**（二选一）：
  - **方案 A（推荐，改动小）**：明确「本项目不做支付」，删掉 `balance` 字段的展示与 DTO 输出，删除死异常类；
  - **方案 B（要做就做对）**：下单时 `update users set balance = balance - :amount where id = :id and balance >= :amount`，受影响行数为 0 抛 `InsufficientBalanceException`，并在 `GlobalExceptionHandler` 注册 400/402 响应；同时补一条「余额流水」表。
- **不修的影响**：答辩时被问「余额扣在哪」无法回答；用户看到余额却永远扣不掉，属于明显的功能不自洽。

### B08 加购不校验库存，可以加 999 本

- **类型**：业务校验缺失
- **通俗解释**：库存只有 10 本，购物车却允许你加 999 本，等到点「提交订单」才告诉你库存不足。
- **触发场景**：库存 10 的书，`POST /api/cart/items` 传 `number: 999`。
- **置信度**：**已验证**。返回 `201`，购物车条目数量 999；到结算才 403「库存不足」。
- **涉及范围**：`CartServiceImpl.addCartItem:48-66`（只查书、不查库存，累加也不封顶）。
- **严重程度**：高（体验 + 可制造无效数据）
- **修复推荐度**：强烈建议
- **建议修复方案**：加购时校验 `book.stock >= 现有数量 + number`，超出返回 400「库存不足，仅剩 N 本」；累加上限与 `stock` 对齐；同时在 `CartItemRepository` 加 `(user_id, book_id)` 唯一约束（见 B20）。
- **不修的影响**：用户填完地址才发现买不了；高并发下大量「注定失败」的结算请求。

### B09 下单「读-检查-写」无锁，并发必然超卖

- **类型**：并发 / 数据一致性
- **通俗解释**：两个人同时买最后一本书，两个请求都读到「还剩 1 本」，都判断「够」，都扣 1 本，最后库存变成 -1，卖出 2 本。
- **触发场景**：同一本书库存 1，两个账号（或双击）同时提交结算 / 立即购买。
- **置信度**：高（代码路径确定：`getStock()` → 比较 → `setStock(current - n)`，无 `@Version`、无 `@Lock`、无原子 UPDATE）。
- **涉及范围**：`OrderServiceImpl.java:108-112`（购物车结算）、`:137-142`（立即购买）；`Book` 实体无版本字段。
- **严重程度**：高（数据错乱，库存可为负）
- **修复推荐度**：强烈建议
- **建议修复方案**（任选其一，推荐第一种）：
  ```java
  @Modifying
  @Query("update Book b set b.stock = b.stock - :n where b.id = :id and b.stock >= :n")
  int deductStock(@Param("id") Long id, @Param("n") int n);
  ```
  受影响行数为 0 → 抛「库存不足」；或给 `Book.stock` 加 `@Version` 做乐观锁 + 重试；或 `@Lock(PESSIMISTIC_WRITE)` 行锁。
- **不修的影响**：超卖、库存负数、订单金额与库存对不上；统计报表失真。

### B10 金额单位三套规则，低于 ¥10 的金额会被放大 100 倍

- **类型**：数据一致性 / 单位换算
- **通俗解释**：后端价格单位是「分」（2800 = ¥28.00），前端却靠「大于等于 1000 就除以 100，否则认为已经是元」来猜单位。一本 ¥5.80 的书（580 分）小于 1000，会被当成 580 元显示。而统计页是「无条件除以 100」，同一个金额在两个页面显示相差 100 倍。
- **触发场景**：
  1. 管理员新增/修改一本书，价格填 580（分）；
  2. 或产生一笔 800 分（¥8.00）的订单；
  3. 图书列表/详情/购物车/订单页显示放大 100 倍，统计页显示正确。
- **置信度**：高（逻辑确定；当前 11 本书价格都 ≥ 4980 分，所以暂时没暴露——属于「一加低价书就中招」的定时炸弹）。
- **涉及范围**：
  - `bookDataService.js:3-11` `normalizeApiPrice`
  - `orderDataService.js:4-12` `normalizeApiAmount`
  - `statisticsApiService.js:13-19` `normalizeCentAmount`（无条件 /100，规则不同）
  - 后端 `BookResponse.price`、`OrderResponse.amount`、`CartItemResponse.subtotal` 均为「分」但字段名没体现
- **严重程度**：高（金额错误）
- **修复推荐度**：强烈建议
- **建议修复方案**：删掉阈值判断，三处统一 `Number(x) / 100`；后端字段改名为 `priceCents` / `amountCents` / `subtotalCents`（或加 `@Schema(description="单位：分")`），从命名上消灭歧义；补一条单测：`580 分 → "¥ 5.80"`。
- **不修的影响**：只要上架一本 10 元以下的书，商品页价格就是错的；订单金额与统计金额对不上，属于「演示时一算就露」的问题。

### B11 401 没有全局处理，token 过期后「界面像已登录、数据永远空」

- **类型**：前端错误处理 / 会话失效
- **通俗解释**：token 过期后，后端返回 401，前端既不清理登录状态也不跳登录页；各个页面的 loader 又把异常吞掉返回空数组。用户看到的是「我明明登录着，购物车和订单却永远是空的」。
- **触发场景**：登录满 24 小时后打开购物车 / 订单 / 我的 / 统计页；或手动改坏 `localStorage` 里的 token。
- **置信度**：高（`apiClient.js:22-38` 无 401 分支；`accountLoaders.js:37-48,52-72,74-91` 全部 `catch → 返回空数组`；`requireCurrentUser` 只看 `localStorage` 有没有 user）。
- **涉及范围**：`apiClient.js`、`accountLoaders.js` 全部 loader、`AppLayout`（导航仍显示已登录）。
- **严重程度**：高（用户会认为数据丢了）
- **修复推荐度**：强烈建议
- **建议修复方案**：
  ```js
  if (response.status === 401) {
    window.localStorage.removeItem("bookstore.token");
    window.localStorage.removeItem("bookstore.currentUser");
    window.location.assign("/login?expired=1");
  }
  ```
  loader 里区分 401 与网络错误：401 让全局处理接管，其它错误返回 `errorMessage` 给页面用 Alert 展示（统计页已有这个模式，可复用）。
- **不修的影响**：过期后所有「我的」功能静默失效，用户只能靠清缓存自救。

### B12 管理端图书列表无需登录即可访问（顺带：CORS/白名单写法无效）

- **类型**：安全 / 信息泄露 + 配置错误
- **通俗解释**：`GET /api/books/admin` 会返回全部图书（含库存），但拦截器的「GET /api/books 开头就放行」规则把它也放行了，所以不登录也能看。另外 `WebConfig` 里写的 `"GET /api/books"` 根本不是合法的路径匹配模式，这段排除配置从来没生效过，只是被拦截器内部判断兜住了。
- **触发场景**：不带 token 请求 `GET /api/books/admin`。
- **置信度**：**已验证**。返回 `200` + 完整书目。
- **涉及范围**：`WebConfig.java:43-51`（`"GET /api/books"`、`"GET /api/books/*"` 无效写法）、`JwtAuthenticationInterceptor.java:80`（`"GET".equals(method) && path.startsWith("/api/books")` 过宽）。
- **严重程度**：中高（管理端库存信息泄露；配置误导后续维护）
- **修复推荐度**：强烈建议
- **建议修复方案**：管理端图书接口迁到 `/api/admin/books`（与其它管理接口统一），拦截器对 `/api/admin/**` 统一要求 ADMIN；`isPublicEndpoint` 只放行精确的 `GET /api/books` 与 `GET /api/books/{id}`（用正则或 `AntPathMatcher`）；删除无效的 `excludePathPatterns`。
- **不修的影响**：库存、上下架信息对匿名用户可见；后续有人照抄这段「无效白名单」会写出真正的越权。

### B13 DeepSeek 用的是 `/responses` + `deepseek-flash`，大概率根本不通

- **类型**：第三方集成 / 接口错配
- **通俗解释**：代码按 OpenAI 新版 Responses API 的格式在调 `https://api.deepseek.com/responses`，模型名写 `deepseek-flash`。DeepSeek 官方公开的是 `/chat/completions`（模型 `deepseek-chat` / `deepseek-reasoner`），并不保证有 `/responses` 这个路径和这个模型名。
- **触发场景**：配置了真实 `DEEPSEEK_API_KEY` 后问助手/导购 Agent。
- **置信度**：中。当前无 key，服务端在发请求前就抛「未配置 KEY」（503），我无法在无 key 状态下区分 404 与 401；但端点与模型名都不是 DeepSeek 文档里的标准值。
- **涉及范围**：`DeepSeekResponsesClient.java:36`（拼 `/responses`）、`application.yml:23`（`deepseek.model: deepseek-flash`）、`AssistantService` / `ShoppingAgentService` 的请求体（`input`、`instructions`、`max_output_tokens`、`function_call_output` 全是 Responses API 的形状）。
- **严重程度**：高（AI 功能整体不可用）
- **修复推荐度**：强烈建议
- **建议修复方案**：
  1. 先用真实 key `curl https://api.deepseek.com/models` 确认模型清单；
  2. 若没有 `/responses`：改为 `/chat/completions`，请求体换成 `messages` + `tools`（`type:function` 的 `function` 嵌套），工具结果用 `role:"tool"` 回传，解析 `choices[0].message.tool_calls`；
  3. 模型名改成 `deepseek-chat`（或从环境变量注入），启动时调 `/models` 校验一次并打日志；
  4. 把「HTTP 404 / 400」的错误信息原样透出（现在只透 `error.message`，404 时是空）。
- **不修的影响**：即使配好 key，智能助手和导购 Agent 仍然全部报错；这是项目最想展示的亮点功能。

### B14 AI 两个接口完全公开且无限流，可被刷爆额度

- **类型**：安全 / 成本滥用
- **通俗解释**：`/api/assistant/chat` 和 `/api/shopping-agent/chat` 不登录就能调，每调一次就消耗一次大模型 token，且一次请求内部最多跑 4~6 轮模型调用。
- **触发场景**：脚本循环 POST 这两个接口；或把演示链接发出去后被爬。
- **置信度**：高（`WebConfig:49-50` 与 `JwtAuthenticationInterceptor:76` 明确放行 `/api/assistant/**`、`/api/shopping-agent/**`）。
- **涉及范围**：两个 AI Controller、`DeepSeekResponsesClient` 的计费调用。
- **严重程度**：中高（真金白银）
- **修复推荐度**：强烈建议
- **建议修复方案**：最少加「按 IP + 时间窗」的限流（如 Bucket4j，10 次/分钟）；更稳妥是要求登录 + 每用户每日配额；再加请求体长度上限（现在 1000 字符已有）与单次总超时（现在是每轮 30s × 6 轮 = 最长 180s）。
- **不修的影响**：API 额度被刷空；同时长请求占满虚拟线程/连接，正常用户被拖慢。

### B15 禁用账号后旧 token 仍可用最长 24 小时（封号不生效）

- **类型**：安全 / 会话失效
- **通俗解释**：管理员「禁用」只是在登录时拦一下，已经发出去的 token 依然能用到过期，因为拦截器只验签名，从不查库看这个人是不是被禁了。
- **触发场景**：用户 A 已登录 → 管理员禁用 A → A 继续用原 token 访问购物车/下单，一切正常。
- **置信度**：高（`JwtAuthenticationInterceptor.preHandle` 仅 `validateToken` + `parseToken`，无任何 DB 校验；`UserServiceImpl.login` 才检查 `DISABLED`）。
- **涉及范围**：`JwtAuthenticationInterceptor`、`User.status`。
- **严重程度**：中高（管理动作失效）
- **修复推荐度**：强烈建议
- **建议修复方案**：给 `users` 加 `token_version`（改密/禁用时 +1），JWT 里带 `ver`，拦截器比对；或拦截器查一次用户状态（配 Caffeine 缓存 30s）；或把 token 有效期降到 15~30 分钟 + refresh token。
- **不修的影响**：「禁用违规用户」在 24 小时内是假的。

### B16 修改密码后旧 token 仍有效，无法踢出攻击者

- **类型**：安全 / 会话失效
- **通俗解释**：用户发现密码泄露后改密码，但攻击者手上的旧 token 还能继续用一整天。
- **触发场景**：改密成功后，用改密前抓到的 token 继续请求 `/api/cart`。
- **置信度**：高（`changePassword` 只更新 `password` 字段；前端只是自己删了 `localStorage`）。
- **涉及范围**：`UserServiceImpl.changePassword`、`JwtTokenProvider`。
- **严重程度**：中
- **修复推荐度**：建议
- **建议修复方案**：与 B15 共用 `token_version` 方案；改密成功后 `token_version++`，旧 token 立即失效。
- **不修的影响**：改密码的「止损」作用为零。

---

## 4. P2 详细说明

### B17 订单状态写死 `done`，没有支付/取消/发货流程

- **类型**：业务逻辑 / 状态机缺失
- **通俗解释**：一下单就「已完成」，没有「待支付 / 已支付 / 已发货 / 已取消 / 已退款」。统计里把「未支付」的订单也算成销售额。
- **触发场景**：任意下单。
- **置信度**：高（`OrderServiceImpl.java:102,148` 直接 `setStatus("done")`；`OrderResponse:26` 只有「已完成/待支付」两种文案，且「待支付」永远不会出现）。
- **涉及范围**：`Order`、`OrderServiceImpl`、`OrderResponse`、`StatisticsServiceImpl`（聚合不过滤状态）。
- **严重程度**：中
- **修复推荐度**：建议
- **建议修复方案**：定义枚举状态并在下单时置 `PENDING_PAYMENT`，支付回调置 `PAID`，后台可 `CANCELLED`；统计只聚合 `PAID/COMPLETED`；`statusText` 用映射表而不是三元表达式。
- **不修的影响**：没有退款/取消能力；销售统计虚高。

### B18 更新图书不带 `stock` 会把库存清零

- **类型**：业务逻辑 / 默认值错误
- **通俗解释**：`applyRequest` 对 `stock == null` 的处理是「置 0」。只要有一个调用方没传 `stock`，库存就归零，书直接变「售罄」。
- **触发场景**：用 Swagger / 脚本 `PUT /api/books/{id}` 只改价格不传库存（当前前端表单提交时总会带上，所以没暴露）。
- **置信度**：高（`AdminBookServiceImpl.java:84`）。
- **涉及范围**：`AdminBookServiceImpl.applyRequest`；`AdminBookRequest.stock` 不是必填。
- **严重程度**：中
- **修复推荐度**：建议
- **建议修复方案**：`book.setStock(request.stock() == null ? (book.getId() == null ? 100 : book.getStock()) : request.stock())`；或给更新单独定义 `UpdateBookRequest`（不允许改库存，改库存走 `/stock` 接口）。
- **不修的影响**：一次「只改价格」的编辑就可能让商品下架。

### B19 邮箱不唯一，同邮箱登录可能直接 500

- **类型**：数据约束缺失 / 潜在运行时异常
- **通俗解释**：注册只校验用户名重复，不校验邮箱；但登录支持「用户名/邮箱/手机号」三种，底层查询期望只返回 1 条。两个账号用同一邮箱时，这个查询会返回多条，Spring Data 抛 `IncorrectResultSizeDataAccessException`，接口 500。
- **触发场景**：用不同用户名、相同邮箱注册两次，然后用该邮箱登录。
- **置信度**：中高（逻辑必然；未实测，因为会污染你的库）。
- **涉及范围**：`UserServiceImpl.register:47`（只查 username）、`UserRepository.findByUsernameOrEmailOrPhone:21`、`users` 表无 email 唯一索引。
- **严重程度**：中高（特定账号直接无法登录）
- **修复推荐度**：建议
- **建议修复方案**：注册时校验 email 唯一（`existsByEmail`）并加唯一索引（注意 MySQL 唯一索引允许多个 NULL）；登录改为 `findFirstBy...` 或拆成三条查询按优先级取。
- **不修的影响**：出现「密码没错但登录 500」的诡异故障，排查成本很高。

### B20 购物车表无 `(user_id, book_id)` 唯一约束，并发加购产生重复行

- **类型**：并发 / 约束缺失
- **通俗解释**：加购逻辑是「先查有没有，没有就插」。两个请求同时进来时都查到「没有」，于是插了两行同一本书。之后 `findByUserIdAndBookId` 期望单条结果，拿到两条就抛异常，购物车 500。
- **触发场景**：详情页快速双击「加入购物车」；或两个标签页同时加同一本书。
- **置信度**：中高（代码确定，需并发触发）。
- **涉及范围**：`CartItem` 实体、`init.sql` 的 `cart_item` 表、`CartServiceImpl.addCartItem:55-66`、`CartItemRepository.findByUserIdAndBookId`。
- **严重程度**：中
- **修复推荐度**：建议
- **建议修复方案**：加 `unique key uk_cart_user_book (user_id, book_id)`；插入捕获 `DataIntegrityViolationException` 后改为累加；或直接用 `INSERT ... ON DUPLICATE KEY UPDATE number = number + ?`。
- **不修的影响**：偶发 500、同一本书在购物车出现两行。

### B21 畸形 JSON / 参数类型错误返回 Spring 默认错误体，没有 `message`

- **类型**：后端异常处理缺口
- **通俗解释**：`GlobalExceptionHandler` 只覆盖了业务异常，漏了「请求体不是合法 JSON」「`page=abc` 这种类型不匹配」「缺必填查询参数」「数据库约束冲突」「其它未预期异常」。这些会走 Spring 默认错误响应，字段是 `{timestamp,status,error,path}`，没有 `message`，前端只能显示英文的「Request failed with status 400」。
- **触发场景**：`POST /api/auth/login` body 传 `{bad`；或 `GET /api/books?page=abc`。
- **置信度**：**已验证**。两者都返回 `400 {"timestamp":...,"status":400,"error":"Bad Request","path":...}`。
- **涉及范围**：`GlobalExceptionHandler.java`（缺 5 类 handler）、`apiClient.js:29-30`（读 `errorBody.message` 拿不到值）。
- **严重程度**：中低
- **修复推荐度**：建议
- **建议修复方案**：补 `HttpMessageNotReadableException`、`MethodArgumentTypeMismatchException`、`MissingServletRequestParameterException`、`DataIntegrityViolationException`、`Exception` 兜底（返回统一 `{success:false,error,message}`，日志打全栈，响应不带内部细节）。
- **不修的影响**：用户看到英文报错；线上 500 无统一格式，前端无法做差异化提示。

### B22 ISBN 无唯一约束，已有重复数据，AI 查库存可能查错书

- **类型**：数据约束缺失
- **通俗解释**：`isbn` 列没加唯一索引，库里已经有两本书用同一个 ISBN（id 13、14），而 AI 助手查库存用的是 `findFirstByIsbn`，取到哪本看数据库心情。
- **触发场景**：问助手「ISBN 9787111000000 还有货吗」。
- **置信度**：高（数据库实测：id 13、14 的 isbn 都是 `9787111000000`；`BookstoreSkillService:43` 用 `findFirstByIsbn`）。
- **涉及范围**：`Book.isbn`、`BookRepository.findFirstByIsbn`、`BookstoreSkillService.check_inventory`。
- **严重程度**：中
- **修复推荐度**：建议
- **建议修复方案**：`isbn` 加唯一索引（MySQL 允许多个 NULL，正好适配现在的空 ISBN）；`findFirstByIsbn` 改为 `findByIsbn` 返回列表并在结果里说明「存在多条同 ISBN 记录」。
- **不修的影响**：库存答复不准确，属于 AI 功能里最尴尬的错误。

### B23 RSA 密钥对每次重启重新生成，页面缓存的公钥失效

- **类型**：配置 / 密钥生命周期
- **通俗解释**：改密码用的 RSA 公钥是启动时随机生成的，前端拿到后会在内存里缓存。后端一重启，公钥就换了，但页面没刷新，继续用旧公钥加密 → 后端解不开 → 报「密码参数错误」。多实例部署则必然一半请求失败。
- **触发场景**：打开「我的」页面 → 后端重启（或热部署）→ 点「修改密码」。
- **置信度**：高（`RsaPasswordCipherService:30-32` 构造器生成密钥；`authService.js:88` 用模块级 promise 永久缓存）。
- **涉及范围**：`RsaPasswordCipherService`、`authService.getPasswordPublicKey`。
- **严重程度**：中低
- **修复推荐度**：建议
- **建议修复方案**：密钥对从配置/密钥库加载并固定；或前端在解密失败（400「密码参数错误」）时清掉缓存的公钥、重新拉一次再重试一次。
- **不修的影响**：偶发「改密码失败」，刷新页面又好，很难复现定位。

### B24 搜索每次按键都请求全量书目，且只覆盖前 100 本

- **类型**：前端性能 / 正确性
- **通俗解释**：搜索框每输入一个字符就发一次请求，每次都拉 100 本书回来在前端过滤；没有防抖。同时因为写死 `size=100` 且没有分页 UI，第 101 本之后的书永远看不到、也搜不到。
- **触发场景**：输入「Java」会连发 4 次请求；书目超过 100 本时首页不全。
- **置信度**：高（`useBookSearch.js:33-43` 每 `onChange` 都 `submit`；`bookApiService.js:8` 固定 `size=100`；后端 `BookServiceImpl:40` 上限也是 100）。
- **涉及范围**：`useBookSearch`、`bookListLoader`、`bookApiService.fetchBooks`、`BookListPage`、后端 `GET /api/books`。
- **严重程度**：中（当前只有 11 本书，属于「以后会炸」）
- **修复推荐度**：建议
- **建议修复方案**：用后端已有的 `keyword` 分页接口（`fetchBooksPaged`），输入防抖 300ms，表格/网格加 Pagination；或改为「回车/点搜索才请求」。
- **不修的影响**：书目一多就不全；请求量随输入长度线性增长。

### B25 统计把全表订单读进内存聚合，无 SQL 聚合、无分页

- **类型**：性能 / 可扩展性
- **通俗解释**：管理员统计是把「时间范围内所有订单 + 所有订单项 + 所有书」全部查出来，在 Java 里用 Map 累加。订单量上万后内存和响应时间都会爆。
- **触发场景**：订单表数据量增长后打开「统计管理」。
- **置信度**：高（`StatisticsServiceImpl.loadAllOrders` + `buildBookSalesStats` 全量遍历；`@EntityGraph` 一次 fetch 所有关联）。
- **涉及范围**：`StatisticsServiceImpl`、`OrderRepository.searchAllOrders`。
- **严重程度**：中（当前 3 笔订单，完全无感）
- **修复推荐度**：建议
- **建议修复方案**：改成 SQL 聚合：
  ```sql
  select b.id, b.title, sum(i.number), sum(i.number * i.price)
  from order_item i join order_tbl o on ... join book b on ...
  where o.created_at >= ? and o.created_at < ?
  group by b.id order by sum(i.number) desc
  ```
  并加分页/limit；用户消费榜同理。
- **不修的影响**：数据量上来后统计页超时/OOM。

### B26 单元测试 8 个失败，`npm run backend:test` 必红

- **类型**：测试失效 / 测试与代码脱节
- **通俗解释**：代码改了但测试没跟着改，加上 JDK 25 与当前 Mockito 版本不兼容，跑测试必失败。
- **触发场景**：`mvnw test` 或 `npm run backend:test`。
- **置信度**：**已验证**。`Tests run: 41, Failures: 1, Errors: 7`：
  - `JwtAuthenticationInterceptorTest` 4 个用例 `NullPointerException: path is null`（测试的 mock 没 stub `getRequestURI()`，而拦截器新增了 `isPublicEndpoint`）；
  - `CatalogSearchServiceTest` 1 个断言失败（mock 的是 `findAll()`，服务已改用 `findByTitleContainingOr...`）；
  - `ShoppingAgentServiceTest`、`AssistantServiceTest` 各 1 个 `MockitoException: Could not modify all classes`（JDK 25 + SB 3.2.1 自带 Mockito 的 inline mock 不兼容）；
  - `PolicyRagServiceTest`、`TextEmbeddingServiceTest` 等通过。
- **涉及范围**：`src/test/java/...`、`pom.xml`（Mockito/ByteBuddy 版本、JDK 版本）。
- **严重程度**：中（CI 红、不敢重构）
- **修复推荐度**：建议
- **建议修复方案**：
  1. 拦截器测试补 `when(request.getRequestURI()).thenReturn("/api/cart"); when(request.getMethod()).thenReturn("GET")`；
  2. Catalog 测试改为 mock `findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc`；
  3. Mockito 两个用例：用 JDK 21 跑（项目要求就是 21），或在 `pom.xml` 升级 `mockito-core`/`byte-buddy` 到支持 JDK 25 的版本，或加 `-Dnet.bytebuddy.experimental=true`。
- **不修的影响**：无法用测试守住回归；答辩/CI 上「测试全红」很掉分。

### B27 `/api/users/register`、`/api/users/login` 是打不通的死接口

- **类型**：后端冗余 / 接口不一致
- **通俗解释**：`UserController` 里还留着注册和登录接口，但 `/api/users/**` 被 JWT 拦截器保护，没 token 就 401，所以这两个接口永远调不通。前端实际用的是 `/api/auth/*`。
- **触发场景**：按 OpenAPI/旧文档调用 `POST /api/users/register`。
- **置信度**：高（上一轮实测 401；`WebConfig:36` 把 `/api/users/**` 全保护，白名单里只有 `/api/auth/**`）。
- **涉及范围**：`UserController.java:31-39`、`WebConfig.java:36`、`openapi.json`。
- **严重程度**：中低（误导）
- **修复推荐度**：建议
- **建议修复方案**：删除这两个端点（保留 `/api/auth/*`），或把注册/登录路径加入白名单并明确以哪套为准；同步更新 `openapi.json`。
- **不修的影响**：第三方/助教按文档接入会直接 401，误判成「鉴权坏了」。

### B28 登录/注册密码明文过网，只有改密码用了 RSA

- **类型**：安全 / 传输
- **通俗解释**：改密码走 RSA 加密，登录和注册却是明文 JSON。如果演示在局域网/公网 HTTP 下进行，抓包即可拿到密码。
- **触发场景**：HTTP 环境下抓包；或浏览器 DevTools 看请求体。
- **置信度**：高（`authService.loginUser/registerUser` 直接 `JSON.stringify({password})`）。
- **涉及范围**：登录、注册全链路。
- **严重程度**：中（本地演示可接受，公网不可接受）
- **修复推荐度**：建议
- **建议修复方案**：最优先上 HTTPS（TLS 可覆盖全部接口）；若必须纯 HTTP 演示，登录/注册也复用现有 RSA 加密（后端已有解密服务）；长期建议改成「前端先取 challenge，服务端做挑战应答」。
- **不修的影响**：同网段可被嗅探；与「改密码用 RSA」的安全叙事自相矛盾。

### B29 `init.sql` 需手工执行且会 `DROP DATABASE`；新库空表无法登录

- **类型**：部署 / 可复现性
- **通俗解释**：Spring 只负责建表（`ddl-auto: update`），不负责灌数据。新机器上如果只启动应用，会得到一个「有表没数据」的库：没有管理员账号、没有一本书，登录不进去。而 `init.sql` 第一行就是 `drop database if exists bookstore`，误跑就清库。
- **触发场景**：新环境部署；或误在已有数据的库上执行 `init.sql`。
- **置信度**：高（`application.yml` 无 `spring.sql.init`/Flyway；`init.sql:1` 是 `drop database`）。
- **涉及范围**：`db/init.sql`、`application.yml`、`README.md:84-117`。
- **严重程度**：中
- **修复推荐度**：建议
- **建议修复方案**：改用 Flyway/Liquibase，拆成 `V1__schema.sql` + `V2__seed.sql`（seed 用幂等 insert / `insert ignore`），去掉 `drop database`；或至少提供 `init-data-only.sql` 并让 `spring.sql.init.mode=always` 只在空库时生效。
- **不修的影响**：换机器必踩；误执行会丢失全部数据。

---

## 5. P3 详细说明（低成本、可选）

### B30 `getCurrentUser` 的 `JSON.parse` 没有保护

- **类型**：前端健壮性
- **通俗解释**：`localStorage` 里的用户对象一旦是残缺 JSON（手改、旧版本遗留、写一半断电），`JSON.parse` 抛异常，`AppLayout` 在渲染期崩，整站白屏。
- **触发场景**：DevTools 里把 `bookstore.currentUser` 改成 `{`，刷新。
- **置信度**：高（`authService.js:7-10`）。
- **涉及范围**：全站（`AppLayout`、所有 loader 都调它）。
- **严重程度**：低（触发条件偶发，但后果是白屏）
- **修复推荐度**：可选
- **修复方案**：`try { return raw ? JSON.parse(raw) : null } catch { clearCurrentUser(); return null; }`。
- **不修的影响**：偶发白屏，用户只能清缓存。

### B31 详情页优先用路由 state 里的旧库存/旧价格

- **类型**：前端数据新鲜度
- **通俗解释**：从列表点进详情时，把列表里的 book 对象塞进路由 state 直接用，只有直接刷新/分享链接才用接口数据。列表可能是几分钟前拉的，库存价格都可能过期。
- **触发场景**：列表页停留较久 → 别人买走最后一本 → 点进详情仍显示有货 → 点「立即购买」才报库存不足。
- **置信度**：高（`BookDetailPage.jsx:15-16` `bookFromState || loadedBook`）。
- **涉及范围**：`BookDetailPage`、`BookCard`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：state 只用于首屏占位，`useEffect` 里始终以 `loadedBook` 覆盖；或干脆不用 state。
- **不修的影响**：显示过期库存，下单才失败。

### B32 购物车不能改数量，只能删了重加

- **类型**：功能缺失
- **通俗解释**：购物车行只显示「数量：N」，没有加减按钮，后端也没有「修改数量」接口，只有「加购累加」和「删除」。
- **触发场景**：想从 1 本改成 5 本。
- **置信度**：高（`CartRow.jsx` 无输入控件；`CartController` 只有 GET/POST/DELETE）。
- **涉及范围**：`CartRow`、`CartPage`、`CartController`、`CartService`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：加 `PATCH /api/cart/items/{id}`（body `number`，校验 1..stock），前端加 `InputNumber` + 防抖。
- **不修的影响**：操作繁琐；用户会反复「删了重加」，放大 B20 的并发风险。

### B33 结算弹窗点「管理地址」后返回，已勾选商品全丢

- **类型**：前端交互
- **通俗解释**：去「我的」加地址会把购物车页面卸载，勾选状态只是组件内 state，回来就清空了。
- **触发场景**：购物车勾选 3 件 → 结算 → 发现没地址 → 点「管理地址」→ 加完地址回购物车 → 勾选没了。
- **置信度**：高（`CartPage.jsx:17` 组件内 `useState(new Set())`）。
- **涉及范围**：`CartPage`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：勾选状态放 URL query 或 `sessionStorage`；或地址管理用弹窗内嵌，不跳页。
- **不修的影响**：多一步重复操作。

### B34 选「今天/近7天」后下拉框自动变回「自定义」

- **类型**：前端交互 / 状态映射
- **通俗解释**：`resolvePresetFromFilters` 只要 URL 里有日期就返回 `"custom"`，所以选完预设、路由更新后，下拉框会被重置成「自定义时间范围」。
- **触发场景**：订单页/统计页选择「今天」。
- **置信度**：高（`dateRangePresets.js:62-64`）。
- **涉及范围**：`OrdersPage`、`DateRangeFilter`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：在 URL 里同时带 `range=today`，`resolvePresetFromFilters` 优先读 `range`；或用「起止日期反查预设」。
- **不修的影响**：筛选看起来没生效，用户重复点击。

### B35 订单没有明细时书名显示空白

- **类型**：前端边界
- **通俗解释**：`items.map(...).join(" / ")` 对空数组返回 `""`，不是 `null`，所以 `?? "未知书籍"` 不会生效，界面显示空。
- **触发场景**：历史脏订单 / items 为空。
- **置信度**：高（`OrderRow.jsx:12-14`）。
- **涉及范围**：`OrderRow`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：`const names = order.items?.map(i => i.book?.title).filter(Boolean) ?? []; const title = names.join(" / ") || "未知书籍";`。
- **不修的影响**：偶发空白行。

### B36 轮播图定时器每次重建；`banners` 为空会算出 NaN

- **类型**：前端边界
- **通俗解释**：`useEffect` 依赖了 `index`，每次切图都清掉旧定时器再建新的（虽然能跑，但属于反模式）；`clampIndex` 在 `length=0` 时是 `x % 0` → NaN。
- **触发场景**：正常轮播（性能损耗极小）；配置里 banners 被清空。
- **置信度**：高（`BannerCarousel.jsx:7-13`、`utils/math.js:2-4`）。
- **涉及范围**：`BannerCarousel`、`clampIndex`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：effect 只依赖 `banners.length`，用函数式 `setIndex(i => ...)`；`length === 0` 直接返回 0。
- **不修的影响**：几乎无感，属于代码卫生。

### B37 `API_BASE_URL` 写死 localhost:8080，Vite 代理成摆设

- **类型**：部署 / 配置
- **通俗解释**：`vite.config.js` 配了 `/api` 代理到 8080，但前端代码用的是绝对地址 `http://localhost:8080`，代理永远不生效。用手机、局域网 IP 或换端口访问时，请求全打到「访问者自己的 localhost」。
- **触发场景**：`npm run dev -- --host` 后用手机访问；或后端换端口。
- **置信度**：高（`apiClient.js:1-3` vs `vite.config.js:server.proxy`）。
- **涉及范围**：`apiClient.js`、`vite.config.js`、部署说明。
- **严重程度**：中低（只影响非本机访问）
- **修复推荐度**：可选
- **修复方案**：默认用相对路径 `/api`（开发走 Vite 代理，生产走 Nginx 同源），需要跨域时再用 `VITE_API_BASE_URL` 覆盖。
- **不修的影响**：换机器/换端口演示直接连不上。

### B38 未登录也能看到「购物车/订单/我的」导航

- **类型**：前端体验
- **通俗解释**：导航项配置里没标 `authOnly`（代码支持这个字段但配置里没人用），所以游客也能看到，点了才被 redirect 到登录页。
- **触发场景**：未登录访问首页。
- **置信度**：高（`appConfig.js:14-26` 只有 `adminOnly/customerOnly/guestOnly`）。
- **涉及范围**：`appConfig`、`AppLayout`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：给购物车/订单/我的/统计加 `authOnly: true`（过滤逻辑已存在）。
- **不修的影响**：游客点进去被弹回，体验略差。

### B39 注册成功后不落 token，还要再登录一次

- **类型**：前端体验 / 接口能力浪费
- **通俗解释**：后端 `/api/auth/register` 返回了 token 和 user，前端却丢掉，只提示「注册成功，请登录」。
- **触发场景**：注册完成后。
- **置信度**：高（`RegisterPage.jsx:86-88` 未 `saveAuth`）。
- **涉及范围**：`RegisterPage`、`authService.registerUser`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：`saveAuth(response.token, response.user)` 后按角色跳转。
- **不修的影响**：多一次输入密码。

### B40 调试残留：接口里 `sleep(300)`、大量死代码、commonPool 跑阻塞任务

- **类型**：代码卫生 / 潜在性能
- **通俗解释**：`SecureBookController` 每个请求人为睡 300ms（演示虚拟线程用的），但它挂在正常路由上；`CatalogSearchService` 里 `features/overlap/normalize/nonNull/ScoredBook` 全是没用的死代码；`BookstoreSkillService` 用 `CompletableFuture.supplyAsync`（默认 ForkJoinPool.commonPool）跑「sleep + 数据库查询」，高并发会占满公共线程池。
- **触发场景**：压测 `/api/secure/books`；AI 助手并发查询竞品价格。
- **置信度**：高。
- **涉及范围**：`SecureBookController:57-59`、`CatalogSearchService:54-108`、`BookstoreSkillService:71-76`。
- **严重程度**：低
- **修复推荐度**：可选
- **修复方案**：演示接口加注释并移出主路由（或加 `@Profile("demo")`）；删死代码；阻塞任务用独立线程池或直接同步调用（虚拟线程下同步更简单）。
- **不修的影响**：答辩时被问「这里为什么睡 300ms」；线程池被慢调用拖垮。

### B41 数据库里有调试脏数据

- **类型**：运维 / 数据
- **通俗解释**：`book` 表 id 13、14 是之前调试留下的：书名/作者/分类都是 `????`（编码丢失），ISBN 还重复。
- **触发场景**：首页/管理端会显示这两本乱码书；影响 AI 按 ISBN 查库存。
- **置信度**：**已验证**（`select id,title,isbn from book`）。
- **涉及范围**：`bookstore.book`，共 2 行。
- **严重程度**：低
- **修复推荐度**：可选（演示前清理）
- **修复方案**：确认无用后 `delete from book where id in (13,14)`（若有购物车/订单引用需先处理外键）；之后按 B22 加唯一索引。
- **不修的影响**：演示时列表出现两本乱码书。

---

## 6. 我实际做过的验证（可复现）

```bash
# 1) 编译 + 单测
cd bookstore-backend
JAVA_HOME=<jdk21/25> ./mvnw -o clean test-compile -DskipTests   # BUILD SUCCESS
JAVA_HOME=<jdk21/25> ./mvnw -o test                            # Tests run: 41, Failures: 1, Errors: 7

# 2) 前端构建
cd bookstore-frontend && npm run build                          # built in 10s，1.38MB

# 3) 启动后端（18080）
cd bookstore-backend && ./mvnw -o spring-boot:run -Dmaven.test.skip=true \
  -Dspring-boot.run.jvmArguments="-Dserver.port=18080"
curl http://localhost:18080/api/books?size=2                    # 200
curl http://localhost:18080/api/shopping-agent/knowledge/status # READY / 9 / 512
```

**越权与伪造实测结果（用临时注册的普通顾客 token）：**

| 请求 | 期望 | 实际 |
|---|---|---|
| `GET /api/users/1/addresses` | 403 | **200**，返回管理员收货地址 |
| `GET /api/orders?userId=1` | 403 | **200**，返回管理员 3 笔订单 |
| `GET /api/statistics/me?userId=1` | 403 | **200**，返回管理员消费明细 |
| `GET /api/admin/users?adminId=1` | 403 | **200**，返回全部用户（邮箱/余额） |
| `GET /api/admin/orders?adminId=1` | 403 | **200**，返回全站订单 |
| `PUT /api/users/9`（顾客 A 改顾客 B） | 403 | **200**，B 的昵称/邮箱被改 |
| 自签 `role=ADMIN` 的 JWT 访问 `/api/admin/users` | 401 | **200** |
| `POST /api/auth/register` 带 `balance:999999999` | 忽略/400 | **201**，余额被写入 |
| `GET /api/books/admin`（无 token） | 401 | **200** |
| `POST /api/cart/items` `number:999`（库存 10） | 400 | **201**，购物车 999 本 |
| `POST /api/auth/login` body `{bad` | 400 + message | 400，**无 message 字段** |
| `GET /api/books?page=abc` | 400 + message | 400，**无 message 字段** |

> 测试期间临时创建的 2 个探测账号（id 8、9）及其购物车数据已删除，未改动业务数据；后端验证进程仍在 18080 运行，可随时停掉。

---

## 7. 建议的修复批次

**第 1 批（半天，安全止血）—— B01、B02、B03、B04、B12**
这 5 项是同一类病：**身份从客户端来**。统一改成「身份只从 token 来」，管理端加 `ADMIN` 角色校验，管理图书接口迁到 `/api/admin/books`。改完后所有接口的越权测试应全部 403。

**第 2 批（1 天，可用性）—— B05、B13、B09、B10**
模型加载失败降级 + DeepSeek 端点确认/切换 + 库存原子扣减 + 金额单位统一。这 4 项决定「换台机器能不能跑」「AI 功能是不是真的能演示」「钱算得对不对」。

**第 3 批（1~2 天，数据与体验）—— B06~B08、B11、B15、B16、B18~B23、B26**
余额决策、加购校验、401 处理、会话失效、异常兜底、测试修复。

**第 4 批（可选）—— P3 全部 + B24、B25、B27~B29**
性能与代码卫生，答辩前挑着做即可。

---

## 8. 需要你先拍板的 3 个决策

1. **余额到底做不做？**（B06/B07）
   - 不做：删字段、删 UI、删死异常类，最省事；
   - 要做：必须同时实现「原子扣减 + 流水 + 并发安全」，否则不如没有。
2. **AI 功能是否必须在线可用？**（B13）
   - 必须：需要你提供一个可用的 `DEEPSEEK_API_KEY`，我才能确认端点是 404 还是模型名不对；
   - 不必须：建议把两个 AI 页面标注为「演示模式」，并保留知识库/书目检索的本地降级回答。
3. **演示数据库要不要重置？**（B41）
   - 重置：用去掉 `drop database` 的幂等 seed 重新灌 11 本书；
   - 不重置：我按 id 精确删掉 13、14 两条乱码数据。

---

## 9. 附：环境类注意事项（不算代码 bug，但会让人误判）

| 项 | 说明 |
|---|---|
| JDK 版本 | `pom.xml` 要求 `java.version=21`；本机默认 `JAVA_HOME` 若是 17，编译直接报「不支持发行版本 21」。README 已写 21+，但没写「必须设置 JAVA_HOME」。 |
| JDK 25 | 能编译能跑，但 SB 3.2.1 自带 Mockito 不支持，单测会挂（B26）。日常建议 21。 |
| `.models/` | 182MB，被 `.gitignore` 排除，且路径写死相对 `bookstore-backend`（B05）。 |
| `npm run dev` | 通过 `scripts/dev.mjs` 以 `bookstore-backend` 为 cwd 启动，所以模型路径恰好正确；换成 `java -jar` 就会失败。 |
| `init.sql` | 必须手工执行；首行 `drop database`（B29）。 |
| 种子管理员 | `admin / admin123`（实测可登录，id=1）。 |
| 后端验证进程 | 当前占用 18080 端口，验证完毕后请关闭，避免和 8080 的开发实例混淆。 |

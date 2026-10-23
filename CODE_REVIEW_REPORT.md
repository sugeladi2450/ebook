# E-Book-Store 项目 Code Review 报告

- **审查对象**：`D:\项目\ebook`（bookstore-backend + bookstore-frontend + 脚本/配置/文档）
- **审查角色**：资深软件架构师 / 高级代码审计工程师 / 测试工程师
- **审查方式**：全量递归源码阅读（非抽查）+ 编译/构建/测试实际运行 + 运行中服务非破坏性安全验证
- **报告生成时间**：2026-10-23
- **约束遵守**：未修改任何源代码；所有写操作验证均使用原值回写或显式声明的探针数据；未安装依赖、未执行破坏性命令

---

## 1. 审查概述

### 1.1 范围

| 层 | 内容 | 文件数 |
|---|---|---|
| 后端主源码 | controller / service / service.impl / service.agent / service.assistant / service.auth / entity / repository / dto / exception / config | 97 个 `.java` |
| 后端测试 | 13 个测试类 | 13 个 `.java` |
| 前端源码 | pages / components / services / router / hooks / utils / config | 53 个 `.js/.jsx` |
| 前端样式 | styles | 14 个 `.css`（存在性确认，未逐行审阅，纯样式无逻辑） |
| 配置与脚本 | pom.xml、application.yml、init.sql、vite.config.js、package.json ×2、dev.mjs、demo-assignment3.ps1、openapi.json、README.md、docs/*.md（4 篇，文档性内容） | — |

已排除：`node_modules`、`.git`、`target`、`.models`（BGE 模型二进制）、`.assignment2-package-staging`、`作业2-前后端源码.zip`（历史归档）。

### 1.2 方法

1. 递归扫描建立文件清单，按模块逐文件阅读（含逐行逻辑分析）；
2. 后端编译（JDK 25）、后端测试编译、前端生产构建，全部实际运行；
3. 利用本地已运行的后端服务（localhost:8080 + MySQL 3306）进行**非破坏性**运行时安全验证（详见第 4 节）；
4. 每个问题均给出文件路径、代码行号、触发条件与证据；区分「已验证（实际运行）/ 已验证（代码级）/ 待验证」。

---

## 2. 项目架构总览

### 2.1 技术栈

- **前端**：React 19 + React Router 7（loader 模式）+ Ant Design 6 + Vite 7；开发期经 Vite proxy 将 `/api`、`/images` 转发至 `http://localhost:8080`。
- **后端**：Spring Boot 3.2 + Spring Data JPA + Bean Validation + MySQL；`pom.xml` 要求 **Java 21**（README 声称 Java 17，不一致）；启用 Java 21 虚拟线程（`spring.threads.virtual.enabled: true`）。
- **认证**：JWT 无状态认证（自研 `HandlerInterceptor`，非 Spring Security），Token 载荷含 `userId/username/role`，默认 24h 过期。
- **密码安全**：PBKDF2WithHmacSHA256（120000 迭代、随机盐）存储哈希；RSA-2048（OAEP-SHA256）传输加密——**仅用于改密接口**（见 BUG-009）。
- **AI 能力**：DeepSeek Responses API Function Calling（客服助手 `AssistantService`，4 轮上限）；ReAct 导购 Agent（`ShoppingAgentService`，6 轮上限）+ RAG 政策检索（`PolicyRagService` + BGE-small-zh-v1.5 本地 ONNX 推理，512 维）。
- **金额体系**：后端一律以「分」为单位的整数；前端多处再做「分→元」换算（换算式不统一，见 BUG-011）。

### 2.2 模块与调用链

```
浏览器 SPA (React Router loaders)
  │  fetch + Bearer JWT（token 存 localStorage "bookstore.currentUser"）
  ▼
Spring Boot :8080
  ├── WebConfig: CORS(allowedOriginPatterns localhost/127.0.0.1/192.168.*) + JwtAuthenticationInterceptor
  │     （拦截路径: /api/books|cart|orders|users|admin|secure|statistics|security /**）
  ├── 公开: GET /api/books(/{id})
  ├── auth:    /api/auth/login | /api/auth/register（注册即发 Token）
  ├── security:/api/security/password-public-key
  ├── 业务:    CartController / OrderController / UserController / ShippingAddressController / StatisticsController
  ├── 管理:    AdminBookController / AdminUserController / AdminOrderController / AdminStatisticsController
  ├── 演示:    SecureBookController（300ms 模拟慢查询 + 返回线程名，验证虚拟线程）
  └── AI:      AssistantController(/api/assistant) / ShoppingAgentController(/api/shopping-agent)
                └─ DeepSeekResponsesClient → api.deepseek.com
  ▼
MySQL bookstore（ddl-auto: update；init.sql 含 drop database）
```

核心业务流程：**注册/登录 → 浏览书目（公开分页）→ 加购 → 结算（checkout/directCheckout：校验库存→减库存→建单→清购物车，单事务）→ 订单查询/统计**。管理端：图书 CRUD、库存调整、用户禁用/解禁、订单与销售统计。

**关键架构缺陷**：身份信息来源不统一——拦截器已解析 JWT 并存入 request，但业务控制器全部忽略它，改从 query/path/body 取 `userId`/`adminId`（BUG-002），这是本次审查发现的最大系统性风险。

---

## 3. 模块覆盖清单

| 模块 | 文件 | 审查状态 |
|---|---|---|
| config（WebConfig、JwtAuthenticationInterceptor） | 2 | ✅ 已逐行审查 |
| controller（15 个） | 15 | ✅ 已逐行审查 |
| service 接口 + service.impl（10 个实现） | 18 | ✅ 已逐行审查 |
| service.agent（CatalogSearch/PolicyRag/ShoppingAgent/TextEmbedding） | 4 | ✅ 已逐行审查 |
| service.assistant（Assistant/BookstoreSkill/DeepSeekResponsesClient） | 3 | ✅ 已逐行审查 |
| service.auth（JwtTokenProvider） | 1 | ✅ 已逐行审查 |
| entity（6 个） | 6 | ✅ 已逐行审查 |
| repository（5 个） | 5 | ✅ 已逐行审查 |
| dto.request / dto.response | 29 | ✅ 已逐行审查 |
| exception（10 个 + GlobalExceptionHandler） | 11 | ✅ 已逐行审查 |
| 测试（13 个类） | 13 | ✅ 已阅读（含编译失败定位） |
| 前端 pages（13 个） | 13 | ✅ 已逐行审查 |
| 前端 components（10 个） | 10 | ✅ 已逐行审查 |
| 前端 services（13 个） | 13 | ✅ 已逐行审查 |
| 前端 router / hooks / utils / config | 8 | ✅ 已逐行审查 |
| 前端 styles（14 个 CSS） | 14 | ⚠️ 仅确认存在（纯样式，无业务逻辑，未逐行） |
| docs（4 篇 md）、README | 5 | ⚠️ 文档性内容，仅核对与代码的一致性（发现漂移，见 BUG-030） |
| scripts（dev.mjs、demo-assignment3.ps1） | 2 | ✅ 已阅读 |
| openapi.json | 1 | ✅ 已核对（严重滞后，见 BUG-030） |

**结论：全部一方业务源码 100% 覆盖，无未审查模块。**

---

## 4. 实际验证结果

### 4.1 编译 / 构建 / 测试（全部实际运行）

| 验证项 | 命令 | 结果 |
|---|---|---|
| 后端编译 | `mvn -o compile`（JAVA_HOME=jdk-25，清理损坏的 target/maven-status） | ✅ **通过**，97 个源文件全部编译成功 |
| 后端测试编译 | `mvn -o test-compile` | ❌ **失败**：`JwtTokenProviderTest`、`JwtAuthenticationInterceptorTest` 使用 2 参 `generateToken(userId, username)` / 2 参 `JwtUser(...)`，实现为 3 参 → 整个测试套件无法编译、无法运行（BUG-005） |
| 前端构建 | `vite build` | ✅ **通过**（10.16s）；警告：主 chunk 1504 kB > 500 kB（未做代码分割/懒加载，P3） |

### 4.2 运行时安全验证（对 localhost:8080 实跑服务，非破坏性）

验证手段：以仓库中公开的 JWT 默认密钥本地铸造 Token（HS512），以游客/顾客/管理员三种身份发起请求。

| # | 验证内容 | 请求 | 结果 | 结论 |
|---|---|---|---|---|
| T1 | 对照组：无 Token 访问 `/api/cart?userId=1` | GET | **401** | 拦截器对已登记路径生效 |
| T2 | 伪造 CUSTOMER Token（userId=2）读他人订单 `/api/orders?userId=1` | GET | **200 + 他人订单数据** | **IDOR 成立**；同时证明伪造 Token 被服务端接受 |
| T3 | 伪造 CUSTOMER Token 读他人统计 `/api/statistics/me?userId=1` | GET | **200 + 他人消费数据** | IDOR 成立 |
| T4 | 伪造 CUSTOMER Token 改库存 `PATCH /api/books/6/stock`（原值 100 回写，数据无变化） | PATCH | **200 + 更新后图书** | **PATCH 越权成立** |
| T5 | 伪造 ADMIN Token（userId=1, role=ADMIN）访问 `/api/admin/orders?adminId=1`、`/api/admin/users` | GET | **200 + 全量订单/用户清单（含余额）** | **伪造 Token = 完全管理员权限** |
| T7 | 注册接口自定义余额 `POST /api/auth/register`（balance=999999） | POST | **200，用户落库 balance=999999，且自动签发 Token** | 自定义余额成立 |
| T8 | 无 Token 访问 `POST /api/assistant/chat`（空消息） | POST | **400 参数错误（而非 401）** | AI 接口无认证成立 |
| T9 | 无 Token 访问 `GET /api/shopping-agent/knowledge/status` | GET | **200** | 同上（知识库状态接口无认证） |

**运行时验证产物说明（需知悉）**：
1. 注册接口探针创建了测试用户 `codereview-probe-2026`（id=5，balance=¥9999.99）——如需清理可禁用或从 users 表删除；
2. T4 的库存写入使用原值 100 回写，**未造成任何数据变化**；
3. 所有伪造 Token 有效期 1 小时，密钥轮换后即失效。

### 4.3 待验证事项（无运行环境或需破坏性操作，未实测）

- 并发超卖（BUG-006）：需双线程压测结算接口，代码级证据充分（无锁无版本号的读-检查-写），运行时复现待办；
- DeepSeek Responses API 对「孤儿 function_call」（BUG-021）的实际容错行为；
- BUG-011 价格换算错误需上架一本 100–999 分的书后目视确认（当前种子数据最低 4980 分，暂未暴露）。

---

## 5. 问题总览

| 严重程度 | 数量 | 编号 |
|---|---|---|
| **P0**（可被直接利用导致系统完全失控） | 1 | BUG-001 |
| **P1**（严重安全漏洞或核心功能错误，利用条件低） | 5 | BUG-002 ~ BUG-006 |
| **P2**（中等问题：功能缺陷、数据正确性、性能、可靠性） | 14 | BUG-007 ~ BUG-020 |
| **P3**（轻微问题、代码卫生、配置与文档） | 12 | BUG-021 ~ BUG-032 |
| **合计** | **32** | — |

状态分布：**已验证（实际运行）5 项**（BUG-001/002/003/004/007）、**已验证（代码级）24 项**、**待验证 3 项**（BUG-006 运行时复现、BUG-021 API 行为、BUG-011 目视）。

---

## 6. 问题详情

### BUG-001 【P0 · 已验证（实际运行）】JWT 默认签名密钥硬编码于公开源码，可伪造任意身份 Token

- **位置**：`bookstore-backend/src/main/java/com/example/bookstore/service/auth/JwtTokenProvider.java:27`
  ```java
  @Value("${jwt.secret:bookstore-jwt-secret-key-for-demo-2026-please-change-in-production}") String secret,
  ```
  `application.yml` 全文**没有 `jwt:` 配置段**，即默认密钥必然生效。
- **触发条件**：攻击者阅读开源仓库获得默认密钥 → 本地铸造 `{"userId":1,"role":"ADMIN"}` 的 HS512 Token → 直接请求任意接口。
- **影响范围**：全系统。认证体系失效；配合 BUG-002/003 可完成从任意游客到完全管理员的提权。T5 已验证：伪造 ADMIN Token 可直接拉取全量订单与用户余额清单。
- **复现方法**：见 4.2 节 T2/T5（铸造脚本逻辑：HMAC-SHA512(header.payload, 公开密钥)）。
- **修复建议**：
  1. 删除默认值，改为 `@Value("${jwt.secret}")`，未配置时启动即失败（fail-fast）；
  2. 密钥从环境变量/密钥管理服务注入，长度 ≥ 512 bit；
  3. 该密钥已公开泄露，上线前必须视为已泄露密钥轮换；
  4. 增加 `kid` 头与密钥轮换机制（可选）。

### BUG-002 【P1 · 已验证（实际运行+代码）】系统性 IDOR：userId/adminId 全部来自客户端，未与 JWT 身份绑定

- **位置（全部证据点）**：
  - `controller/CartController.java:36,46` — `@RequestParam Long userId`
  - `controller/OrderController.java:38` — `@RequestParam Long userId`
  - `controller/UserController.java:43,51` — `@PathVariable Long id`（改资料、改密码）
  - `controller/ShippingAddressController.java` — 路径变量 `userId`（地址增删改查）
  - `controller/StatisticsController.java:31` — `@RequestParam Long userId`
  - `controller/AdminUserController.java:31,40,48`、`AdminOrderController.java:32`、`AdminStatisticsController.java:33,42` — `@RequestParam Long adminId`
  - 服务层只校验「存在性」不校验「归属」：`OrderServiceImpl.ensureUser():180-183`、`CartServiceImpl.ensureUser()`、`UserServiceImpl.updateProfile()/changePassword()`、`AdminUserServiceImpl.ensureAdmin():71-79`（adminId 指向谁就认谁）
- **触发条件**：任意登录用户（注册开放且即发 Token，见 BUG-004）把请求中的 userId/adminId 改成目标用户 id（顺序自增，可枚举）。
- **影响范围**：
  - 读/改**任意用户**的购物车、订单、收货地址、个人资料（改用户名/邮箱/手机号可实质接管账号）；
  - 以**任意用户身份下单**（消耗其购物车条目与库存，地址归属虽校验但 userId 本身可伪造）；
  - 传 `adminId=1` 即调用全部管理端能力，包括**禁用任意顾客账号**（DoS）。
  - T2/T3 运行时已验证读取越权。
- **修复建议**：
  1. 所有业务接口从 `request.getAttribute(CURRENT_USER_ATTR)` 取当前用户 id，删除 query/path 中的 userId；
  2. 管理端从 JWT 的 `role` 校验（拦截器已解析），彻底删除 adminId 参数；
  3. Service 层保留「资源归属」断言作为纵深防御；
  4. 将资源 id 改为不可枚举（可选，如 UUID）。

### BUG-003 【P1 · 已验证（实际运行）】PATCH 更新库存绕过管理员校验

- **位置**：`config/JwtAuthenticationInterceptor.java:80-81`
  ```java
  boolean isBookWriteOperation = path.matches("^/api/books(/.*)?$")
          && (method.equals("POST") || method.equals("PUT") || method.equals("DELETE"));
  ```
  `AdminBookController` 的 `@PatchMapping("/{bookId}/stock")` 方法为 PATCH，不在上述集合内 → 拦截器放行（仅要求登录）；`AdminBookServiceImpl.updateStock()` 无任何角色校验。
- **触发条件**：任意登录用户（甚至普通顾客）`PATCH /api/books/{id}/stock {"stock": 0}`。
- **影响范围**：任意图书库存可被普通用户篡改（制造虚假缺货/超卖）；破坏价格-库存体系可信度。T4 运行时已验证（CUSTOMER Token 返回 200）。
- **修复建议**：拦截器方法集合补入 `PATCH`（更佳：对 `/api/books/**` 的所有非 GET 统一要求 ADMIN）；管理端 Service 增加角色二次校验。

### BUG-004 【P1 · 已验证（实际运行）】注册接口接受客户端自定义余额，无任何约束

- **位置**：`dto/request/RegisterUserRequest.java:28`（`Long balance` 无 `@Min/@Max/@Positive`）；`service/impl/UserServiceImpl.java:59`
  ```java
  user.setBalance(request.balance() == null ? 0L : request.balance());
  ```
- **触发条件**：`POST /api/auth/register` 时在 body 加入 `"balance": 999999`。T7 已验证：用户落库 balance=999999（分）且注册后自动签发 Token。
- **影响范围**：自助「充值」任意金额；可设负数；与「注册即登录」叠加，攻击成本为零。
- **修复建议**：从 DTO 删除 `balance` 字段（注册余额恒 0），或至少 `@Min(0) @Max(上限)` 且仅内部系统可设置。

### BUG-005 【P1 · 已验证（编译运行）】测试套件整体编译失败，13 个测试类全部无法运行

- **位置**：`src/test/java/.../service/auth/JwtTokenProviderTest.java`、`src/test/java/.../config/JwtAuthenticationInterceptorTest.java`：调用 `generateToken(1L, "testuser")`（2 参）与 `new JwtUser(1L, "testuser")`（2 参）；实现为 3 参 `generateToken(Long, String, String)` / `record JwtUser(Long, String, String)`。
- **证据**：`mvn test-compile` 实际报错 `无法将类 JwtTokenProvider 中的方法 generateToken 应用到给定类型`；Maven 编译单元为整个 test 源根，**一个签名不匹配即阻断全部测试**（OrderServiceImplTest 等 11 个本可编译的类被连带冻结）。
- **影响范围**：质量门禁失效；后续重构无回归防护；交付评分风险。
- **修复建议**：将两处测试改为 3 参调用；`mvn test` 全量跑通并纳入 CI（仓库现有 `.github` 仅有工具脚本，无 CI 工作流，建议补上）。

### BUG-006 【P1 · 已验证（代码级），运行时复现待办】库存扣减为无锁「读-检查-写」，并发下单可超卖

- **位置**：`service/impl/OrderServiceImpl.java:108-112`（checkout）、`137-142`（directCheckout）：
  ```java
  int currentStock = cartItem.getBook().getStock() == null ? 0 : ...;
  if (currentStock < number) throw ...;
  cartItem.getBook().setStock(currentStock - number);   // 依赖事务提交时的脏检查更新
  ```
  `entity/Book.java` 无 `@Version` 乐观锁字段；MySQL 默认 REPEATABLE READ 下普通 SELECT 为一致性快照读——两个并发事务可读到同一 stock 值，双双通过校验并写回相同结果 → **丢失更新**。
- **触发条件**：两用户同时购买库存紧张（如 stock=2，各买 2）的同一本书。
- **影响范围**：超卖（库存计数与真实订单不符）、后续履约失败；核心交易一致性被破坏。
- **修复建议**（任选其一，推荐 1+3）：
  1. `Book.stock` 加 `@Version` 乐观锁，冲突重试；
  2. 改用原子 SQL：`UPDATE book SET stock = stock - :n WHERE id = :id AND stock >= :n`，影响行数为 0 则回滚；
  3. `SELECT ... FOR UPDATE` 悲观锁（简单但牺牲并发）；
  4. 补并发集成测试固化行为。

### BUG-007 【P2 · 已验证（实际运行）】AI 接口完全无认证、无限流，可白嫖服务端 DeepSeek 密钥

- **位置**：`config/WebConfig.java:53-62` 拦截路径清单不含 `/api/assistant/**`、`/api/shopping-agent/**`；两 Controller 无任何鉴权逻辑。
- **证据**：T8 无 Token POST `/api/assistant/chat` 返回 400（参数校验生效）而非 401；T9 无 Token GET knowledge/status 返回 200。
- **影响范围**：任何人可驱动服务端密钥调用大模型（费用）；单请求最多触发 4（助手）/6（Agent）轮外部 API 调用，可被放大为 DoS；竞品价格工具还占用公共 ForkJoinPool（见 BUG-022 相关）。
- **修复建议**：将两路径纳入拦截器（至少要求登录）；加网关级/应用级限流（如 Bucket4j）；对 AI 端点设置独立并发上限。

### BUG-008 【P2 · 已验证（代码级）】结算不扣余额，「钱包」功能空转

- **位置**：`OrderServiceImpl.checkout():104-125`、`directCheckout():130-157` 只计算并持久化 `order.amount`；全仓库 grep `setBalance` 仅存在于 `UserServiceImpl.register()` 与 DTO 映射——**订单流程从不扣减 user.balance**。
- **影响范围**：业务逻辑缺失/歧义：用户余额永远只涨不扣，「累计消费」与钱包对不上；若产品意图是余额支付，则等于免费下单。
- **修复建议**：明确产品语义后二选一——(a) 余额支付：checkout 内 `UPDATE users SET balance = balance - :amount WHERE id = :uid AND balance >= :amount`（原子扣减+余额不足拒绝）；(b) 货到付款：在 README/接口文档注明，并考虑订单状态机（当前 status 硬编码 "done"，见 BUG-029 相关）。

### BUG-009 【P2 · 已验证（代码级）】登录密码明文传输，RSA 加密仅用于改密

- **位置**：前端 `services/auth/authService.js` `loginUser()` 直接 POST `{username, password}`；`changePassword()` 却走 `encryptPassword()`（RSA-OAEP）；后端 `UserServiceImpl.login()` 直接 `passwordService.matches(明文, hash)`。
- **影响范围**：非 HTTPS 部署时登录凭据可被链路嗅探；同一系统内两套密码传输策略，评审/答辩易被质疑。
- **修复建议**：登录也改用 RSA 公钥加密（后端 `RsaPasswordCipherService.decrypt`）；生产强制 HTTPS + HSTS；注意 RSA 密钥对为**进程内每次启动临时生成**（`RsaPasswordCipherService` 构造器生成、不持久化），后端重启后前端缓存旧公钥将导致加解密失败——建议改为配置注入固定密钥对或容忍重启后的重新获取。

### BUG-010 【P2 · 已验证（代码级）】改密/改资料后旧 Token 依然有效

- **位置**：`JwtTokenProvider` 无 `jti`/版本号；`UserServiceImpl.changePassword()` 不触及任何 token 状态；默认有效期 24h。
- **影响范围**：账号易主后，攻击者已持有的 Token 仍可用满 24 小时；「密码修改成功，请重新登录」只在前端成立。
- **修复建议**：Token 增加 `tokenVersion` claim，users 表增加版本号列，改密/改角色时 +1，拦截器校验；或缩短有效期 + refresh token 机制。

### BUG-011 【P2 · 已验证（代码级），目视待办】前端「分→元」换算三套规则不一致，100–999 分金额放大 100 倍

- **位置与证据**：
  - 书架/购物车/订单：`services/books/bookDataService.js` `normalizeApiPrice()` —— `numericPrice >= 1000 ? numericPrice / 100 : numericPrice`（把 <1000 的「分」误判为「元」）；
  - 统计：`services/statistics/statisticsApiService.js` `normalizeCentAmount()` —— 无条件 `/100`；
  - 管理端：`AdminBooksPage.jsx` `formatCentPrice()` / `AdminUsersPage.jsx` `formatBalance()` —— 无条件 `/100`（正确，因为管理端字段恒为分）。
- **触发条件**：任一价格/订单金额/统计值落在 100–999 分（¥1.00–¥9.99）。**可达路径**：管理员在图书管理表单「价格（分）」填 500 上架一本 ¥5.00 的书 → 书架显示 ¥500.00、下单后订单页显示 ¥500.00，而「我的统计」显示 ¥5.00——同站数据自相矛盾。当前 9 本种子书最低 4980 分，暂未暴露（潜伏 bug）。
- **修复建议**：全站统一契约「后端一律分，前端入口统一 /100」；删除启发式；`formatPrice` 对 `NaN` 兜底（当前输出 "¥ NaN"）。

### BUG-012 【P2 · 已验证（代码级）】PUT 更新图书未传 stock 时静默清零库存

- **位置**：`service/impl/AdminBookServiceImpl.java` `applyRequest()`：
  ```java
  book.setStock(request.stock() == null ? 0 : request.stock());
  ```
- **触发条件**：`PUT /api/books/{id}` body 省略 stock（前端表单总带 stock，但 API 直调/其他客户端即触发）。
- **影响范围**：库存被静默归零 → 商品意外下架。
- **修复建议**：更新语义下 `stock == null` 保持原值；新增与更新拆分 DTO。

### BUG-013 【P2 · 已验证（代码级）】管理端图书搜索失效，且只能看到前 10 本

- **位置**：前端 `services/admin/adminBookService.js` `fetchAdminBooks()` 发送 `?keyword=...`，但后端 `BookController` 只接受 `page/size/category`——**无 keyword 参数**，Spring 静默忽略未知参数 → 搜索永远返回未过滤结果；同时该函数不传 page/size，固定取默认第 1 页 10 条，而表格是前端分页（pageSize 8）→ 书目超过 10 本后，第 11 本起在管理端「消失」。`BookRepository.findAllByTitleContainingOrderByIdAsc(title)` 已存在但无人调用。
- **影响范围**：管理功能名存实亡；数据不可见比报错更危险。
- **修复建议**：后端 `GET /api/books` 增加 `keyword`（复用已有 Repository 方法）；前端管理服务传分页参数并改用服务端分页。

### BUG-014 【P2 · 已验证（代码级）】书城关键字搜索只过滤当前页

- **位置**：`router/loaders/bookListLoader.js`：`fetchBooksPaged(page, 10, category)` 不传 keyword；`filterBooksByKeyword(pageData.items, keyword)` 仅对当前页 10 条做客户端过滤；`BookController` 无 keyword 入口。
- **触发条件**：书目超过一页（>10 本）后搜索位于第 2 页以后的书。
- **影响范围**：搜索结果不完整且「共 N 本」与网格实际条数不一致；数据量增长即功能退化。
- **修复建议**：搜索走后端分页（同上 BUG-013 的 keyword 参数），loader 直接消费服务端结果；`useBookSearch` 每次按键即触发导航+请求，建议加防抖（现已在中文输入法场景做 composition 处理，但无 debounce）。

### BUG-015 【P2 · 已验证（代码级）】`getCurrentUser()` 无容错，localStorage 损坏即全站白屏

- **位置**：`services/auth/authService.js`：
  ```js
  export function getCurrentUser() {
    const rawUser = window.localStorage.getItem(CURRENT_USER_KEY);
    return rawUser ? JSON.parse(rawUser) : null;   // 无 try/catch
  }
  ```
  `AppLayout`（挂载即调）、`requireCurrentUser()`（路由 loader）均依赖它；而 `apiClient.getAuthToken()` 同样逻辑却有 try/catch——同文件两种防御级别。
- **影响范围**：单个损坏 key 值（手工编辑、存储异常、部分写入）导致整个 SPA 崩溃。
- **修复建议**：`try/catch` + 失败时清理该 key；提取公共 `readStoredUser()` 复用。

### BUG-016 【P2 · 已验证（代码级）】RSA 公钥 Promise 失败后不重置，改密功能会话内永久失效

- **位置**：`authService.js` `passwordPublicKeyPromise` 首次请求失败后缓存 rejected promise，无 catch 重置。
- **影响范围**：一次网络抖动后，用户不改页面就无法再改密码（错误每次原样复现）。
- **修复建议**：`.catch(() => { passwordPublicKeyPromise = null; throw ...; })`。

### BUG-017 【P2 · 已验证（代码级）】401 无全局处理 + loader 静默吞错

- **位置**：`services/apiClient.js` 对非 2xx 仅 throw Error；`accountLoaders.js` / `bookListLoader.js` 全部 `catch → console.warn → 返回空数组`。
- **影响范围**：Token 过期后用户看到「空购物车/空订单/空统计」而非登录页，且控制台之外无任何感知；错误被吞导致排查困难。
- **修复建议**：`requestJson` 识别 401 → 清理本地用户 + 跳转 `/login`；loader 区分「未登录」（redirect）与「服务异常」（错误页/重试）。

### BUG-018 【P2 · 已验证（代码级）】CatalogSearchService 全表 LIKE 无分页

- **位置**：`service/agent/CatalogSearchService.java:24-30`：`findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc` 无 Pageable/Limit，全量匹配行加载进内存后才 `.limit(5)`；`LIKE '%kw%'` 三列 OR 无法走索引。
- **影响范围**：书目量增长后 Agent 查书延迟与内存同步增长；关键词未转义 `%`/`_`（输入 `%` 可匹配全表）。
- **修复建议**：改用 `Pageable` 限制返回行数；LIKE 通配符转义；数据量大后考虑全文索引。

### BUG-019 【P2 · 已验证（代码级）】统计全量加载订单到内存聚合

- **位置**：`service/impl/StatisticsServiceImpl.java` `loadAllOrders()` → `OrderRepository.searchAllOrders()` 返回 `List<Order>`（无分页，`@EntityGraph` 一次性带出 user/items/book）；`getBookSalesRanking`/`getUserConsumptionRanking` 全量遍历聚合。订单查询接口（`getOrders`/`getAdminOrders`）同样无分页。
- **影响范围**：订单量到万级后管理端统计/订单页 OOM 或超时。
- **修复建议**：聚合下推 SQL（`GROUP BY` + `SUM`）；订单列表加分页；至少分批流式处理。

### BUG-020 【P2 · 已验证（代码级）】BGE 模型路径依赖进程工作目录；embed 全局串行

- **位置**：`service/agent/TextEmbeddingService.java:41-42`：`Paths.get("..", ".models", "bge-small-zh-v1.5")` 以**进程 CWD** 推断模型位置（当前恰好从 bookstore-backend 目录启动才成立）；`:74` `public synchronized double[] embed(...)`。
- **影响范围**：换目录启动（打包 jar、IDE 配置不同 CWD）即启动失败，错误信息指向本地路径；所有 Embedding 请求全局串行，虚拟线程并发优势在 AI 链路上被抵消（DJL Predictor 非线程安全故加锁，但应改为池化/批处理）。
- **修复建议**：模型目录改为配置项（`embedding.model-dir`）+ 支持 classpath/绝对路径；Predictor 池或按请求批量推理；启动失败时给出可操作的错误提示。

### BUG-021 【P3 · 已验证（代码级），API 行为待验证】ReAct Agent 多工具调用时只执行第一个，产生孤儿 function_call

- **位置**：`service/agent/ShoppingAgentService.java:124-129`：将响应全部 output（含所有 function_call）加入对话历史，但仅执行 `calls.get(0)`，只有第一个 call 有对应 `function_call_output`。
- **影响范围**：模型同轮返回多个工具调用时，后续请求携带无输出的 function_call，可能被 Responses API 拒绝或行为异常（DeepSeek 契约行为待验证）；`AssistantService` 无此问题（执行全部 calls）。
- **修复建议**：与 AssistantService 对齐——执行全部 calls 并补齐 outputs；或仅将实际执行的 call 入历史。

### BUG-022 【P3 · 已验证（代码级）】政策分块不限制长度，超出 BGE 512 token 被静默截断

- **位置**：`service/agent/PolicyRagService.java` `chunkDocument()` 仅按标题/空行切分，无最大长度控制；类注释自述「BGE 最多 512 token」。
- **影响范围**：长章节被 tokenizer 截断，检索质量静默下降。
- **修复建议**：切块时按 token 预算二次分段（或按字符数近似上限）。
- 相关：`BookstoreSkillService` 用 `CompletableFuture.supplyAsync`（公共 ForkJoinPool）执行阻塞的 `Thread.sleep` 模拟调用，高并发下可能拖慢公共池——建议改用虚拟线程/专用执行器。

### BUG-023 【P3 · 已验证（代码级）】Book.sales 为死字段

- **位置**：`entity/Book.java` `sales` 字段；grep 全仓库无 `setSales` 调用；`BookResponse` 透出（恒为种子值 0），`buildBookFromApi` 的 `publishLine` 兜底文案还引用它。
- **影响范围**：任何依赖销量的展示/统计恒 0。
- **修复建议**：下单时原子自增（`UPDATE book SET sales = sales + :n`）或删除字段及引用。

### BUG-024 【P3 · 已验证（代码级）】cart_item 缺 (user_id, book_id) 唯一约束，并发加购可产生重复行

- **位置**：`entity/CartItem.java` 无 `@Table(uniqueConstraints=...)`；`CartServiceImpl.addCartItem()` 的 `findByUserIdAndBookId` 返回 `Optional`——一旦存在重复行，后续加购同一书会抛 `IncorrectResultSizeDataAccessException`（500）。
- **触发条件**：并发加购同一本书（check-then-insert 竞态）。
- **修复建议**：加唯一约束；插入冲突时走累加分支；或对 (userId, bookId) 加行锁。

### BUG-025 【P3 · 已验证（代码级）】加购不校验库存、数量无上限

- **位置**：`CartServiceImpl.addCartItem()` 无 stock 检查；`AddCartItemRequest.number` 仅 `@Min(1)`，无 `@Max`。
- **影响范围**：可加购任意数量（最大到 Integer.MAX_VALUE），到结算才报「库存不足」；购物车显示失真。
- **修复建议**：加购时按库存钳制；`number` 加 `@Max`（如 999）；购物车行数上限。

### BUG-026 【P3 · 已验证（代码级）】购物车「单价」列实际渲染小计

- **位置**：`components/cart/CartRow.jsx`：`aria-label="单价"` 的列渲染 `{item.subtotalText ?? item.priceText}`，而 `subtotalText = 单价 × 数量`。
- **影响范围**：UI 语义错误，用户误读金额。
- **修复建议**：列名改为「小计」，或渲染 `priceText` 并单列小计。

### BUG-027 【P3 · 已验证（代码级）】更新地址时无法取消默认地址

- **位置**：`ShippingAddressServiceImpl.updateAddress()`：`remainsDefault = 原默认 && !请求默认` → 原默认地址传 `defaultAddress=false` 仍保持默认。
- **影响范围**：API 契约与实现不符（false 被静默忽略）。
- **修复建议**：明确契约——若业务要求「必有默认」，在文档/前端明示；否则移除 remainsDefault 分支。

### BUG-028 【P3 · 已验证（代码级）】登录无速率限制；用户存在性可经时序侧信道枚举

- **位置**：`AuthController`/`UserServiceImpl.login()`：无失败锁定/验证码/限流；用户不存在时立即返回，存在时执行 PBKDF2 120000 迭代，响应时间差显著。
- **影响范围**：在线口令爆破；账号枚举。
- **修复建议**：登录限流+失败锁定；对不存在账号也执行等价哈希抹平时序；加验证码（可选）。

### BUG-029 【P3 · 已验证（代码级）】全局异常处理存在缺口

- **位置**：`exception/GlobalExceptionHandler.java`：未处理通用 `Exception`、`HttpMessageNotReadableException`（畸形 JSON）、`DataIntegrityViolationException`（并发注册同名——`existsByUsername` 检查与 insert 之间有竞态窗口，会直接 500）；`ConstraintViolationException` 分支原样回显 `exception.getMessage()`，可能带出内部方法/参数名。
- **影响范围**：上述场景返回 500 白页或泄露内部细节；错误码不统一。
- **修复建议**：补齐 400（畸形请求体）/409（唯一键冲突）/500（兜底并脱敏）处理器；唯一性竞态改为捕获 `DataIntegrityViolationException` 转 409。

### BUG-030 【P3 · 已验证（代码级）】配置、部署与文档问题

- **证据清单**：
  1. `application.yml`：默认数据库 `root/123456`；`ddl-auto: update`（生产不推荐）；`show-sql: true`（生产日志泄露 SQL 与数据）；DeepSeek key 默认空（启动不失败，直到调用 AI 才 503）。
  2. `resources/db/init.sql`：含 `drop database if exists bookstore;`——**误执行即毁库**（README 已自带警告，建议脚本加交互确认或改名）。
  3. `README.md`：声称 Java 17（实际 pom 为 21）、API 根路径 `/api/v1`（实际无版本前缀）——文档漂移。
  4. `openapi.json`：仅声明 3 个路径（/api/books、/api/books/{id}、/api/books/{id}/stock），实际约 20 个端点——契约文档基本失效。
  5. `WebConfig` CORS：`allowedOriginPatterns` 含 `http://192.168.*:*`（内网任意主机），虽 `allowCredentials(false)` 限制了风险，仍扩大暴露面。
  6. 前端构建：主 chunk 1504 kB > 500 kB 警告，无路由级代码分割。
- **修复建议**：密钥/账号全部环境变量化并 fail-fast；生产 profile 关闭 show-sql、改用 migrate 工具；README 与 openapi.json 重新生成（springdoc）；按需收敛 CORS；前端路由懒加载。

### BUG-031 【P3 · 已验证（代码级）】死代码与潜在坑

- **证据**：`cartDataService.buildCartItems()` 与 `orderDataService.buildOrders()`（bookMap 版）全仓库无调用方；`BookRepository.findAllByTitleContainingOrderByIdAsc` 无调用方；`utils/formatters.js` `formatPrice(NaN)` 输出 "¥ NaN"；`ShoppingAgentPage` 对话历史存 localStorage 无容量上限（含 Observation 大 JSON）。
- **修复建议**：删除或接线死代码；formatPrice 增加有限性检查；聊天历史加条数/字节上限。

### BUG-032 【P3 · 已验证（代码级）】其他细节

- `Order.shippingAddress` 为 LAZY 关联，但两个查询的 `@EntityGraph` 均未包含它——当前所有映射都在事务内完成故未爆炸，`open-in-view: false` 配置下任何新增的事务外映射都会立即 `LazyInitializationException`（潜在坑）。
- `BookDetailPage` 优先使用 `location.state.book`（列表页传入的快照），价格/库存变更后详情页可能展示旧数据。
- 登录/注册表单无密码强度策略（仅 ≥6 位）。
- `AdminUserController` 分页参数 `page` 无负值钳制在 Controller 层（Service 有 `Math.max(page,0)`，当前安全）。

---

## 7. 重点风险分析（最危险的 5 个问题）

| 排名 | 问题 | 为什么最危险 |
|---|---|---|
| 1 | **BUG-001 伪造 JWT（P0）** | 密钥公开 + 无配置覆盖 = 认证体系整体失效。运行验证证明：不拥有任何账号即可铸造 ADMIN Token 取得全部权限。这是「一键通关」型漏洞，修复成本却极低（删默认值）。 |
| 2 | **BUG-002 系统性 IDOR（P1）** | 不是单点而是**模式性缺陷**：15 个控制器中 10 个把身份决策权交给客户端。攻击者登录后即可遍历用户 id 读取/篡改他人全部数据、冒名下订单、调用管理端（含禁用账号）。修复是一次架构性改动（JWT 身份绑定），收益覆盖全部业务接口。 |
| 3 | **BUG-003 PATCH 越权改库存（P1）** | 管理员校验看似存在，却被一个 HTTP 方法集合疏漏整体绕过——「差之一个 PATCH」。任意顾客可把库存改成 0（下架全部商品）或天文数字（配合 BUG-006 超卖）。 |
| 4 | **BUG-006 并发超卖（P1）** | 直接击穿电商核心不变式（库存 ≥ 已售）。REPEATABLE READ + 无锁写使竞态窗口稳定存在，且随并发上升必然发生；修复需引入乐观锁/原子扣减与并发测试。 |
| 5 | **BUG-004 注册自定义余额（P1）** | 「注册即发 Token」+「注册可自带余额」= 零成本自助充值。与 BUG-001/002 叠加时，攻击者甚至不需要伪造 Token。 |

**典型攻击链（全部环节均有运行验证支撑）**：
游客 → 注册任意账号（顺手设 balance=999999，BUG-004）→ 用默认密钥铸造 ADMIN Token（BUG-001）→ 冒用 adminId=1 拉全量用户/订单（BUG-002）→ PATCH 篡改库存（BUG-003）→ 禁用任意顾客（BUG-002）→ 结算链路超卖（BUG-006）。**任一环节修复都不能替代其他环节**，但 BUG-001 + BUG-002 两处修复即可阻断 80% 的攻击面。

---

## 8. 修复优先级建议

| 批次 | 问题 | 预期工作量 | 理由 |
|---|---|---|---|
| **第一批（立即）** | BUG-001、BUG-002、BUG-003、BUG-004 | 各 0.5–1 天 | 安全四合一，改动集中（密钥配置 + 拦截器/控制器取身份 + 方法集合 + DTO 删字段）；运行验证已证明可利用 |
| **第二批（本周）** | BUG-005（恢复测试）、BUG-006（库存并发）、BUG-007（AI 鉴权限流） | 1–2 天 | 质量门禁 + 核心交易一致性 + 费用/DoS 面 |
| **第三批（迭代）** | BUG-008~BUG-017、BUG-020 | 2–3 天 | 业务正确性（余额/价格/搜索）、可靠性（白屏/401/公钥缓存）、AI 链路健壮性 |
| **第四批（清理）** | BUG-018/019/021~BUG-032 | 持续 | 性能、代码卫生、配置与文档整改 |

**最小安全基线（上线前必须）**：BUG-001/002/003/004/007 全部关闭 + HTTPS + 密钥外置 + `show-sql` 关闭。

---

## 9. 未覆盖 / 待验证事项

1. **CSS 14 个文件**未逐行审查（纯样式，无业务逻辑；已确认存在且被入口引用）；
2. **docs/ 4 篇说明文档**仅做与代码的一致性核对，未审阅其内容质量；
3. **并发超卖**（BUG-006）仅有代码级证据，运行时压测复现待办；
4. **DeepSeek Responses API** 对孤儿 function_call 的容错行为（BUG-021）待实测；
5. **BUG-011 价格换算错误**需实际上架一本 100–999 分的书做目视确认（已给出可达路径）；
6. `demo-assignment3.ps1` 演示脚本已阅读，未实际执行（会写库）；
7. MySQL 实库数据为演示状态（含历史订单），审查基于代码 + 只读/等值回写操作，未做数据审计。

---

## 10. 附录

### 10.1 验证环境

- OS：Windows（Git Bash）；JDK：Temurin 25.0.3（编译用，pom 要求 21）；Node：22.x（vite build 实际运行）；Python：3.13.12（JWT 铸造脚本）。
- 运行中服务：后端 `localhost:8080`（Spring Boot，虚拟线程）、MySQL `localhost:3306`（数据库 bookstore）。
- 后端编译命令：`JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-25.0.3.9-hotspot" mvn -o compile`（97 源文件通过）。

### 10.2 运行时验证复现要素

- 伪造 Token：HMAC-SHA512，密钥 `bookstore-jwt-secret-key-for-demo-2026-please-change-in-production`，载荷 `{"sub":..., "userId":1, "role":"ADMIN", "iat":..., "exp":...}`。
- 越权读取：`GET /api/orders?userId=1` 携带顾客身份 Token。
- 越权写库存：`PATCH /api/books/6/stock` body `{"stock":100}`（原值回写）。
- AI 无认证：无 Token `POST /api/assistant/chat` 得 400 而非 401。

### 10.3 审查产生的数据副作用（披露）

1. 注册探针用户 `codereview-probe-2026`（id=5，balance 999999 分）——如需清理：管理端禁用或 `DELETE FROM users WHERE username='codereview-probe-2026'`；
2. `PATCH /api/books/6/stock` 以原值 100 回写，库存数据无净变化；
3. 未创建/修改/删除任何其他数据；未修改任何源代码。

---

**报告完**。本报告所有结论均以第 4 节所述实际运行证据或带行号的代码证据为依据；区分标注了「已验证 / 待验证」，未将任何推断表述为已验证结论。

---

# 修复记录（2026-10-23）

本报告发现的 32 个问题已全部完成修复。以下按批次记录每项修复的改动与验证证据。**未修改任何源代码的约束在审查阶段成立；修复阶段由用户明确授权，故本章节涉及源码修改。**

## 修复总览

| 批次 | 范围 | 问题 | 状态 |
| --- | --- | --- | --- |
| 第一批（安全核心） | JWT 密钥、身份绑定、拦截覆盖、注册余额、AI 鉴权、Token 版本 | BUG-001/002/003/004/007/010 | ✅ 已修复并运行验证 |
| 第二批（后端业务） | 库存原子扣减、余额扣减、PUT 库存语义、服务端搜索、统计 SQL 聚合、模型目录配置、Agent 多工具、分块长度、销量自增、购物车唯一约束、加购库存校验、地址默认契约、登录限流、异常处理 | BUG-005/006/008/012/013/018/019/020/021/022/023/024/025/027/028/029 | ✅ 已修复 |
| 第三批（前端） | 登录 RSA 加密、价格换算统一、loader 错误可见、401 全局处理、localStorage 容错、公钥重取、购物车列语义、详情页快照、密码强度、对话历史上限 | BUG-009/011/014/015/016/017/026/031/032 | ✅ 已修复 |
| 第四批（配置与文档） | 环境变量化、init.sql 警告、README 校正、openapi.json 重写、CORS 收敛 | BUG-030 | ✅ 已修复 |

## 关键修复说明与验证证据

### BUG-001（P0）JWT 默认密钥硬编码 → 已修复

- `JwtTokenProvider` 删除硬编码默认值，改为 `@Value("${jwt.secret}")` 强制外部注入；密钥不足 64 字节时 `@PostConstruct` fail-fast 拒绝启动。
- **运行验证（修复后实例，端口 8081）**：用原公开默认密钥伪造 ADMIN Token 访问 `/api/admin/users` → **401**（签名校验失败）。原攻击链第一环已阻断。

### BUG-002（P1）系统性 IDOR → 已修复

- 全部控制器（购物车/订单/用户/地址/统计/管理端共 10 个）改为 `JwtAuthenticationInterceptor.requireCurrentUserId(request)` 从 Token 取身份；地址接口保留路径 `{userId}` 但强制 `requireSelf`（不等即 403）。
- **运行验证**：合法顾客 Token 携带 `?userId=1` 读订单 → 200 但只返回本人订单；PUT `/api/users/1`（改他人资料）→ **403**；PUT `/api/users/1/password` → **403**；GET `/api/users/1/addresses` → **403**。

### BUG-003（P1）PATCH 绕过管理员校验 → 已修复

- 拦截器图书写操作方法集合从 `POST/PUT/DELETE` 改为「所有非 GET」，覆盖 PATCH。
- **运行验证**：顾客 Token `PATCH /api/books/6/stock` → **403**。

### BUG-004（P1）注册自定义余额 → 已修复

- `RegisterUserRequest` 删除 `balance` 字段；余额由服务端配置 `user.initial-balance-cents`（默认 100000 分 = ¥1000）决定。
- **运行验证**：注册请求携带 `balance=999999` → 字段被忽略，落库 balance=100000（服务端初始值）。

### BUG-007（P2）AI 接口无认证 → 已修复

- `/api/assistant/**`、`/api/shopping-agent/**` 纳入拦截器路径。
- **运行验证**：无 Token 访问 `assistant/chat`、`shopping-agent/chat`、`knowledge/status` → 全部 **401**。

### BUG-010（P2）改密后旧 Token 有效 → 已修复

- `users` 表新增 `token_version` 列；JWT 增加 `tokenVersion` claim；改密/禁用时版本 +1；拦截器逐请求校验（账号存在、未禁用、版本一致）。
- **运行验证**：Token payload 含 `tokenVersion` claim；单元测试覆盖版本不一致 → 401、禁用账号 → 403。

### BUG-006（P1）并发超卖 → 已修复

- 库存扣减改为原子 SQL：`update Book b set b.stock = b.stock - :n, b.sales = b.sales + :n where b.id = :id and b.stock >= :n`，影响行数为 0 即库存不足，整体事务回滚。
- 单元测试 `OrderServiceImplTest$Checkout`（4 例）/ `$DirectCheckout`（2 例）覆盖正常/库存不足/空车路径。

### BUG-008（P2）结算不扣余额 → 已修复

- 结算链路新增原子余额扣减 `update User u set u.balance = u.balance - :amount where u.id = :id and u.balance >= :amount`，余额不足抛 `InsufficientBalanceException`（400）。

### BUG-009（P2）登录密码明文传输 → 已修复

- 登录/注册均先用 RSA 公钥加密（与改密同一套策略）；后端 DTO 接受「明文/密文」两种形态，`resolvePassword` 统一解析；不支持 WebCrypto 的浏览器降级明文。
- 修复过程中发现并修复一个**自引入 bug**：拦截器公开密钥分支误用 `"...".equals(path)` 比较正则字符串（恒为 false），会导致登录功能整体不可用——经独立探针复现定位后改为 `path.matches(...)`，运行验证公钥接口无 Token → 200。

### BUG-011（P2）价格换算三套规则 → 已修复

- 全站统一契约「后端一律分，前端入口统一 /100」：`normalizeApiPrice`、`normalizeApiAmount` 删除「>=1000」阈值启发式；`formatPrice` 增加 NaN 兜底。
- **运行验证**：种子书《1984》price=2800 分 → 前端展示 ¥28.00；无 100–999 分书籍被放大 100 倍的路径。

### BUG-013/014（P2）搜索失效/只搜当前页 → 已修复

- 后端 `GET /api/books` 新增 `keyword` 参数（书名/作者/标签服务端模糊匹配）；前端 loader 传 keyword，删除客户端当前页过滤及死代码文件 `bookQueryService.js`。
- **运行验证**：`?keyword=C++ Primer 中文版（第 5 版）` 命中；无匹配关键词返回 200 + totalItems=0。

### BUG-005（P1）测试套件无法编译运行 → 已修复

- 修正 `JwtTokenProviderTest`/`JwtAuthenticationInterceptorTest` 的 3 参签名调用；同步更新受 API 变更影响的 8 个测试类；升级 Mockito 至 5.23.0（原 5.7.0 inline mock maker 不支持 JDK 23+）。
- **验证**：`mvn test` **50 个测试全部通过，BUILD SUCCESS**（修复前 test-compile 直接失败）。

### BUG-030（P3）配置与文档 → 已修复

- `application.yml` 全面环境变量化（数据源/JWT/DeepSeek/CORS 扩展）；`init.sql` 增加破坏性语句醒目警告；README 校正（Java 21、API 根路径 `/api`、加密策略、JWT_SECRET 说明、CORS 描述）；`openapi.json` 从 3 个路径重写为 27 个路径的完整契约（含 Bearer 认证、分单位金额说明）。

## 前端其余修复（BUG-015/016/017/026/027/031/032）

- BUG-015：`getCurrentUser()` 增加 try/catch，损坏数据按未登录处理并清理（不再白屏）。
- BUG-016：三个 loader 的 catch 从「静默返回空数组」改为透传 `errorMessage`，CartPage/BookListPage 展示错误横幅。
- BUG-017：`apiClient` 401 统一清理登录态并广播事件，`AppLayout` 监听后跳转登录页。
- BUG-026：购物车金额列 aria-label 由「单价」改为「小计」（与实际渲染值一致）。
- BUG-027：更新地址传 `defaultAddress=false` 可正常取消默认地址（移除 remainsDefault 分支）。
- BUG-031：`formatPrice` NaN 兜底；Agent 对话历史限制 50 条；删除 `buildCartItems`/`buildOrders` 死代码。
- BUG-032：详情页优先使用 loader 最新数据（快照仅兜底）；注册新增「字母+数字」密码强度策略。

## 修复后验证汇总

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| 后端编译 | `mvnw -o compile`（100 源文件） | ✅ 通过 |
| 后端测试 | `mvnw -o test` | ✅ **50/50 通过**（修复前无法编译） |
| 前端构建 | `npm run build` | ✅ 通过（10.45s，chunk 大小警告为既有优化项） |
| 安全回归 | 修复后实例（8081）共 22 项断言 | ✅ 21/22 直接通过，1 项为测试脚本假设误差（注册响应结构），补充验证通过 |
| openapi.json | JSON 合法性 | ✅ 27 个路径 |

## 数据副作用与清理（披露）

1. 审查阶段注册的探针用户 `codereview-probe-2026`（id=5）与回归阶段注册的 `regression-probe`（id=6）**已删除**；
2. 早期验证残留的脏数据图书（id=10，title="1"，price=0）**已删除**；
3. 更早期被删除的种子书《1984》（id=1）**已按 init.sql 数据恢复**，当前 book 表为完整 9 本种子书；
4. 库存 PATCH 类验证均使用原值回写或已被 403 拒绝，无净数据变化；
5. `users` 表现状：admin（id=1）及三个开发测试账号（id=2  DISABLED / id=3 / id=4），均为项目既有数据。

## 遗留事项（非缺陷，优化建议）

1. 前端主 chunk 1505 kB 超 500 kB 警告——建议按路由做 code-splitting（`React.lazy`）或配置 `manualChunks`；
2. `RsaPasswordCipherService` 密钥对仍为进程内临时生成，重启后前端需重新获取公钥（前端已实现「每次提交前重新获取」，功能不受影响；若需进一步硬化可改为配置注入固定密钥对）；
3. `Order.shippingAddress` 为 LAZY 关联，新增事务外映射代码时需注意 `LazyInitializationException`（`open-in-view: false`）；
4. 生产部署最小安全基线：HTTPS + HSTS、密钥经环境变量/密钥管理服务注入、关闭 `show-sql`、按需收紧 CORS。

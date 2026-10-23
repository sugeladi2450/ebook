# 四份作业相关 Bug 清单（作业1–4）

> 排查对象：`D:\项目\ebook`（代码 + 配置 + 文档 + 提交包 + 数据库现状）
> 排查方式：**不是纯看代码** —— 真实编译、真实启动、真实 HTTP 请求、真实调用 DeepSeek、真跑单元测试、直连 MySQL 核对数据。
> 排序原则：先"跑不起来 / 能被判错"的，再"看起来能跑但答错 / 丢分"的，最后"代码脏但不影响演示"的。

---

## 一、结论摘要

| 结论 | 说明 |
|---|---|
| **作业4 目前无法演示** | 不设 `JWT_SECRET` 后端直接启动失败；`/api/admin/**` 任意登录用户都能读全站数据 |
| **作业3 评分示例会翻车** | 作业原文那句"关于微服务的书"跑出来书目为空，且 ReAct 循环跑到 6/6 触顶 |
| **作业2 提交包残缺** | 解压后缺主启动类，评委根本跑不起来 |
| **作业1 文档与实现对不上 5 处** | 重复 ISBN 不报 409、错误响应体不一致、size 语义不同、缺 Location、缺 securitySchemes |
| **测试全红** | 38 个用例里 13 个失败/报错，横跨作业2/3/4 的配套测试 |

---

## 二、优先级总览

| 编号 | 优先级 | 所属作业 | 一句话问题 | 严重程度 | 修复难度 |
|---|---|---|---|---|---|
| A01 | **P0** | 作业1-4 | 没设 `JWT_SECRET` 后端直接启动失败，且文档/README 完全没提 | 致命 | 低 |
| A02 | **P0** | 作业4 | `/api/admin/**` 只验 token 不验角色，顾客能读全站用户/订单/统计 | 致命 | 低 |
| A03 | P1 | 作业4 | 作业示例路径 `GET /api/books/{id}` 是公开的，匿名返回 200 | 高 | 低 |
| A04 | P1 | 作业1/4 | `/api/books/admin` 匿名可读全量书目；`excludePathPatterns("GET /api/books")` 是无效写法 | 高 | 低 |
| A05 | P1 | 作业3/4 | 说明文档写 `/api/v1/...`，实际是 `/api/...`，照文档 curl 全 404 | 高 | 低 |
| A06 | P1 | 作业4 | 说明声称"拦截器测试覆盖 4 场景"，实际 4 个全 NPE 报错 | 高 | 低 |
| A07 | P1 | 作业4 | 虚拟线程证据字段看不出虚拟线程（返回 `tomcat-handler-27`） | 中高 | 低 |
| A08 | P1 | 作业2 | 提交包 `作业2-前后端源码.zip` 缺主类/缺前端页面，跑不起来 | 高 | 中 |
| A09 | P1 | 作业3 | 评分示例"微服务"检索恒空 + ReAct 跑到 6/6 触顶，随时 502 | 高 | 中 |
| A10 | P1 | 作业3 | 并行工具调用共用同一段 Thought，日志 Thought/Action 错位 | 中高 | 低 |
| A11 | P1 | 作业3 | 向量模型降级成零向量时仍报 `READY`，RAG 静默失效 | 高 | 低 |
| A12 | P1 | 作业2/3 | 配套测试 4 类失败原因，`mvn test` 全红 | 中高 | 中 |
| A13 | P1 | 作业1 | 重复 ISBN 不拦截，文档写 409，实测连续两次 201 | 中高 | 低 |
| A14 | P1 | 作业1 | 错误响应体三种形状，全都不是文档定义的 `{status,error,message,path,timestamp}` | 中高 | 低 |
| A15 | P2 | 作业1 | `size` 默认 10（文档 20）、越界不报 400 而是静默截断 | 中 | 低 |
| A16 | P2 | 作业1 | `POST /api/books` 返回 201 但没有文档承诺的 `Location` 头 | 低 | 低 |
| A17 | P2 | 作业1 | `openapi.json` 没有 `securitySchemes`，写接口的 401/403 未声明 | 中 | 低 |
| A18 | P2 | 作业1/2 | 11 本书里 5 本 `isbn=null`，违反文档 schema；作业2 对这 5 本查不到库存 | 中 | 中 |
| A19 | P2 | 作业1 | 项目自带 `validate_openapi.js` 判定口径错，真问题被假报错淹没 | 中 | 低 |
| A20 | P2 | 作业2 | 工具轮次用尽直接抛 502，没有"最后一次无工具总结" | 中 | 低 |
| A21 | P2 | 作业2 | `INVALID_ISBN` 自纠正分支实际触发不到（模型压根不调工具） | 中 | 低 |
| A22 | P2 | 作业3 | `CatalogSearchService` 大段死代码，`relevanceScore` 恒为 1.0 | 低 | 低 |
| A23 | P2 | 作业2/3/4 | pom 要求 JDK 21，本机只有 17/25；JDK 25 下 Mockito 崩 | 中 | 中 |

---

## 三、详细清单

### A01｜后端缺少 `JWT_SECRET` 直接启动失败

| 字段 | 内容 |
|---|---|
| **类型** | 配置缺陷 / 可部署性 |
| **通俗解释** | JWT 签名密钥被改成了"必填项"，不填就抛异常。但 README、`docs/`、作业说明里一个字都没提这个变量。 |
| **触发场景** | 按 README 原样执行 `cd bookstore-backend && ./mvnw spring-boot:run`（环境里没有 `JWT_SECRET`） |
| **存在置信度** | **100%**（实测复现） |
| **影响范围** | 作业1（要看接口）、作业2/3（要开服务）、作业4（要登录）**全部**；`mvn test` 的 `contextLoads` 也挂 |
| **严重程度** | 致命（0 分风险） |
| **修复推荐度** | 必须修 |
| **修复难度** | 低（1 行配置 + 1 行文档） |
| **建议修复方案** | `application.yml` 给开发环境一个默认值：`secret: ${JWT_SECRET:dev-only-secret-please-change-32chars-min}`；同时把 `JWT_SECRET` 写进 README 环境变量表（现在表里只有 `DEEPSEEK_*`）。生产环境仍要求外部注入。 |
| **不修的影响** | 任何人 clone 下来都起不了服务，答辩现场如果换了机器/清了环境变量就当场翻车 |

**实测证据**
```
Caused by: java.lang.IllegalStateException: jwt.secret 未配置，请设置 JWT_SECRET 环境变量
	at com.example.bookstore.service.auth.JwtTokenProvider.<init>(JwtTokenProvider.java:25)
[ERROR] BUILD FAILURE
```

---

### A02｜`/api/admin/**` 只要登录就能进，顾客秒变管理员

| 字段 | 内容 |
|---|---|
| **类型** | 鉴权缺陷 / 越权（Broken Access Control） |
| **通俗解释** | 拦截器只做两件事：验 token、检查"图书写操作"是不是 ADMIN。`/api/admin/**` 只验了 token，没验角色。而三个 Admin 控制器的注释都写着"必须是 ADMIN 角色才能访问"——注释在撒谎。 |
| **触发场景** | 任意新注册的普通顾客，拿自己的 token 请求 `/api/admin/users`、`/api/admin/orders`、`/api/admin/statistics/books` |
| **存在置信度** | **100%**（实测复现） |
| **影响范围** | 作业4 的"无状态鉴权"整条链路；作业1 的管理端接口；全站隐私数据 |
| **严重程度** | 致命 |
| **修复推荐度** | 必须修 |
| **修复难度** | 低（拦截器 5 行） |
| **建议修复方案** | 在 `JwtAuthenticationInterceptor.preHandle` 里补一条：<br>`if (path.startsWith("/api/admin/") && !"ADMIN".equals(user.role())) { writeForbidden(...); return false; }`<br>更好的做法是把 `isBookWriteOperation` 泛化成"受保护路径 + 所需角色"的映射表。 |
| **不修的影响** | 演示时只要评委试着用顾客账号点一下管理端，就是"整套权限体系不成立"，作业4 的鉴权 1 分直接没了 |

**实测证据**（新注册 CUSTOMER `id=10`）
```
顾客 token → GET /api/admin/users              → 200，返回 admin 的邮箱/余额/全部用户
顾客 token → GET /api/admin/orders?page=0&size=2 → 200，返回全站订单
顾客 token → GET /api/admin/statistics/books    → 200，返回全站销量
顾客 token → POST /api/books                    → 403（这条是好的，说明只有图书写操作做了角色校验）
```

---

### A03｜作业4 的验收路径是公开接口，401 验收对不上

| 字段 | 内容 |
|---|---|
| **类型** | 需求-实现不一致 / 验收风险 |
| **通俗解释** | 作业4 原文写"提供图书查询的 RESTful API（如 `GET /api/books/{id}`）"，紧接着要求"未携带正确 Token 返回 401"。但项目里 `GET /api/books/**` 是给前台浏览用的公开接口，匿名就是 200。真正要做 401 演示的是另一个路径 `/api/secure/books/{id}`。 |
| **触发场景** | 按作业原文 curl `GET /api/books/1` 不带 token |
| **存在置信度** | **100%**（实测 200） |
| **影响范围** | 作业4 评分项 E"证明鉴权生效（401 拦截与 200 成功）" |
| **严重程度** | 高（很容易被判定为"没做到"） |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低（改文档/演示脚本，不动业务代码） |
| **建议修复方案** | 二选一：<br>①（推荐）在作业4 说明里明确写"鉴权演示接口是 `/api/secure/books/{id}`，`/api/books/**` 是前台公开接口"，并把 curl 命令换成 secure 路径；<br>② 若要严格对齐，可加一个 `GET /api/books/{id}` 的受保护重载（如 `/api/v1/books/{id}`）专供作业验收。 |
| **不修的影响** | 评委按作业原文验证，看到 200 会认为"Token 没生效"，这 1 分丢掉且很难解释 |

---

### A04｜`/api/books/admin` 匿名可读全量书目 + 白名单写法本身是错的

| 字段 | 内容 |
|---|---|
| **类型** | 鉴权缺陷 + 配置失效（静默失效） |
| **通俗解释** | ① `isPublicEndpoint` 里用 `"GET".equals(method) && path.startsWith("/api/books")` 一刀切，导致管理端书目列表 `/api/books/admin` 也被当成公开接口；② `WebConfig.excludePathPatterns("GET /api/books", "GET /api/books/*")` 这种"带 HTTP 方法"的写法 Spring 根本不认，从上线起就没生效过，只是被 ① 兜住了，所以看起来"能用"。 |
| **触发场景** | 匿名 `GET /api/books/admin`；或以后想放开某个 POST 时照抄这个写法 |
| **存在置信度** | **100%**（实测 200 + 代码确认） |
| **影响范围** | 作业1（管理接口无鉴权）、作业4（鉴权覆盖面） |
| **严重程度** | 高 |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | ① 把公开判断收窄成精确匹配：`if ("GET".equals(method) && (path.equals("/api/books") || path.matches("^/api/books/\\d+$")))`；<br>② 删掉 `WebConfig` 里两条无效的 `excludePathPatterns`，只保留真正按路径的 `/api/auth/**` 等，避免误导后来人。 |
| **不修的影响** | 书目全字段（含简介、库存）对外裸奔；且这个"假白名单"会持续误导后续改权限的人 |

---

### A05｜作业3/作业4 说明文档的接口路径全是 `/api/v1/...`，实际没有 v1

| 字段 | 内容 |
|---|---|
| **类型** | 文档错误 / 交付物不一致 |
| **通俗解释** | `docs/作业3-实现说明.md`、`docs/作业4-实现说明.md` 里的 `POST /api/v1/shopping-agent/chat`、`GET /api/v1/secure/books/1`、`POST /api/v1/auth/login` 全部不存在；真实路径是 `/api/...`。 |
| **触发场景** | 照着说明文档复制 curl / PowerShell 命令验证 |
| **存在置信度** | **100%**（实测两个路径都 404） |
| **影响范围** | 作业3、作业4 的"验证步骤"和答辩演示 |
| **严重程度** | 高（照文档做就是错，评委会认为你没跑通） |
| **修复推荐度** | 必须修 |
| **修复难度** | 低 |
| **建议修复方案** | 全局把 `docs/*.md` 里的 `/api/v1/` 替换成 `/api/`；如果确实想要版本号，就在 `application.yml` 加 `server.servlet.context-path` 并同步改前端 `API_BASE_URL`（不推荐，改动面大）。 |
| **不修的影响** | 交付文档与可运行系统对不上，等于交了一份"跑不通的说明书" |

---

### A06｜作业4 声称的 4 个拦截器测试全是 NPE

| 字段 | 内容 |
|---|---|
| **类型** | 测试缺陷 / 文档夸大 |
| **通俗解释** | 测试里 `mock` 出来的 `HttpServletRequest` 没告诉它"请求路径是什么"，拦截器一调 `getRequestURI()` 就拿到 `null`，`startsWith` 直接 NPE。4 个用例一个都没真正跑到断言。 |
| **触发场景** | `mvnw test`，或评委跑测试 |
| **存在置信度** | **100%**（实测 4/4 ERROR） |
| **影响范围** | 作业4 评分项 E 的"自动化测试"证据；`mvn test` 整体可信度 |
| **严重程度** | 高 |
| **修复推荐度** | 必须修 |
| **修复难度** | 低（每个用例 2 行 stub） |
| **建议修复方案** | 在 `setUp()` 里补：<br>`when(request.getRequestURI()).thenReturn("/api/secure/books");`<br>`when(request.getMethod()).thenReturn("GET");`<br>并加 1 个"顾客访问 /api/admin/users 应 403"的用例（配合 A02）。 |
| **不修的影响** | "4 个场景全绿"的截图交不出来；文档里"拦截器测试覆盖 4 种场景"属于不实描述 |

**实测证据**
```
JwtAuthenticationInterceptorTest.shouldRejectRequestWithoutAuthHeader -- ERROR
java.lang.NullPointerException: Cannot invoke "String.startsWith(String)" because "path" is null
（其余 3 个用例同样报错）
```

---

### A07｜虚拟线程确实开了，但"证据字段"证明不了它是虚拟线程

| 字段 | 内容 |
|---|---|
| **类型** | 可观测性缺陷 / 文档错误 |
| **通俗解释** | 虚拟线程是**真的生效了**（我用 jcmd 确认进程里存在 `org.apache.tomcat.util.threads.VirtualThreadExecutor` 和 Spring 的 `TomcatVirtualThreadsWebServerFactoryCustomizer`）。问题在于接口返回的 `thread` 字段取的是 `Thread.getName()`，虚拟线程和平台线程名字长得一样，返回的是 `tomcat-handler-27`。而说明文档让评委"看线程名类似 `VirtualThread[...]`"——那个格式来自 `toString()`，不是 `getName()`，所以截图永远等不到。 |
| **触发场景** | 带 token 请求 `/api/secure/books`，看返回 JSON 的 `thread` 字段 |
| **存在置信度** | **100%**（实测 `thread` = `tomcat-handler-27`；jcmd 类直方图确认 VirtualThreadExecutor 存在） |
| **影响范围** | 作业4 评分项 B"成功开启虚拟线程"的举证 |
| **严重程度** | 中高（实现对了，证据链断了） |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | `SecureBookController` 里把 `Thread.currentThread().getName()` 换成：<br>`Thread.currentThread().isVirtual()` + `Thread.currentThread().toString()`<br>返回 `{"virtual": true, "thread": "VirtualThread[#27,tomcat-handler-27]/runnable@ForkJoinPool-1-worker-1"}`，截图一眼就能看出是虚拟线程。同步修正 `docs/作业4-实现说明.md` 第 78 行的错误描述。 |
| **不修的影响** | 可能被判"没开虚拟线程"，白丢 1 分——而代码其实是对的 |

**实测证据**
```
GET /api/secure/books → {"currentUser":"admin", ..., "thread":"tomcat-handler-27"}
jcmd GC.class_histogram → org.apache.tomcat.util.threads.VirtualThreadExecutor ×1
                          org.springframework.boot.autoconfigure.web.embedded.TomcatVirtualThreadsWebServerFactoryCustomizer ×1
```

---

### A08｜作业2 提交包缺主启动类，评委跑不起来

| 字段 | 内容 |
|---|---|
| **类型** | 交付物缺陷（打包不完整） |
| **通俗解释** | `作业2-前后端源码.zip` 里只有 30 个文件，`BookstoreBackendApplication.java`（唯一带 `main` 的类）不在里面；前端只有 `App.jsx / router / 两个页面`，路由引用的其它页面文件也缺。还有一个条目名是乱码 `╝⌠╠∙░σ═╝╞¼.jpg`。 |
| **触发场景** | 评委解压后 `mvn spring-boot:run` 或 `npm run build` |
| **存在置信度** | **高**（已解包逐项核对） |
| **影响范围** | 作业2 全部 5 分 |
| **严重程度** | 高 |
| **修复推荐度** | 必须修 |
| **修复难度** | 中（写个打包脚本，按白名单复制） |
| **建议修复方案** | 用脚本从当前工程重新打包：后端包含 `pom.xml + src/main + src/test`（排除 `target`），前端包含 `package.json + vite.config.js + index.html + src/**`（排除 `node_modules`），并压缩前统一用 UTF-8 文件名；打包后**自己解压到一个空目录跑一遍**。 |
| **不修的影响** | "提交源码"环节直接拿不到分，代码写得再好也白搭 |

---

### A09｜作业3 评分示例原句"微服务"检索恒空 + ReAct 跑到 6/6 触顶

| 字段 | 内容 |
|---|---|
| **类型** | 检索能力缺陷 + 循环上限过紧 |
| **通俗解释** | `search_book_catalog` 只做 SQL `LIKE '%关键词%'`，没有同义词、没有分词、没有向量召回。库里没有"微服务"字样的书，于是模型换着关键词连试 5 次全部返回空，第 6 次才去查政策——刚好等于 `MAX_REACT_ITERATIONS = 6`，再多一步就直接抛 502。 |
| **触发场景** | 直接跑作业文档里的原句："我想买一本关于微服务的书，另外如果我买了不喜欢，拆了塑封还能退吗？" |
| **存在置信度** | **100%**（实测 steps=6、books 全空、最终回答"未匹配到任何在售图书"） |
| **影响范围** | 作业3 评分项 D"正确路由并先后调用查书和查政策"、以及整场演示的稳定性 |
| **严重程度** | 高 |
| **修复推荐度** | 必须修（三条措施至少做前两条） |
| **修复难度** | 中 |
| **建议修复方案** | ① **最省事**：往 `book` 表补 1–2 本"微服务/分布式/架构"主题的书（或把现有书 tag 扩成"计算机 / 后端 / 微服务"）；<br>② `CatalogSearchService` 增加兜底：精确 LIKE 为空时退化为"按 tag 分类返回 Top N"，并在 Observation 里带 `fallback=true`；<br>③ `ShoppingAgentService` 增加"连续 2 次空结果就不再重试"的短路逻辑（见 A10 的同款位置），避免烧到上限。 |
| **不修的影响** | 用作业原文演示必然答不出书；且 6/6 触顶意味着任何稍复杂的问题都可能 502 |

---

### A10｜一轮里并行调用两个工具时，Thought 被复制成同一段

| 字段 | 内容 |
|---|---|
| **类型** | Agent 轨迹缺陷（日志可读性） |
| **通俗解释** | 模型一轮里可能同时发出 `search_book_catalog` + `query_store_policy` 两个调用，但代码只在**这一轮响应里取一次** `extractThoughtFromResponse()`，然后给每个 call 都贴同一段思考。结果日志出现"Thought 说要查政策，Action 却是查书目"的错位。 |
| **触发场景** | 用户问题同时含"推荐书 + 问政策"（正是作业3 的指定案例） |
| **存在置信度** | **100%**（实测 step2 与 step3 的 `thought` 字面完全相同） |
| **影响范围** | 作业3 评分项 E"运行日志清晰展示 Thought → Action → Observation" |
| **严重程度** | 中高（评委正盯着这条链路看） |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | 若 `calls.size() > 1`，对第 2 个及以后的 call 使用 `thoughtSummary(call.name())`（方法已存在但没被调用）生成针对性摘要，或把一步拆成"本轮 Thought + 多个 Action 分别展示"。前端 `ReActStep` 也可改成"一个 Thought 卡片 + N 个 Action 卡片"。 |
| **不修的影响** | ReAct 轨迹自相矛盾，最容易被追问的地方恰好答不上 |

---

### A11｜向量模型加载失败时静默降级，RAG 仍显示"已就绪"

| 字段 | 内容 |
|---|---|
| **类型** | 降级策略缺陷（静默错误） |
| **通俗解释** | `TextEmbeddingService` 加载模型失败时不再崩了（这是好事），但 `embed()` 返回全零向量；全零向量之间余弦相似度恒为 0，排序退化成"永远返回文档最前面几段"。`PolicyRagService.status()` 只看 chunk 数量，照样返回 `READY`，前端卡片显示"已就绪"。 |
| **触发场景** | 换机器 / 新 clone（`.models` 被 gitignore）/ 改了 `embedding.model-dir` 目录 |
| **存在置信度** | 高（代码路径确定；本次机器模型可加载，未实际触发） |
| **影响范围** | 作业3 的 RAG 正确性 + 演示环境可移植性 |
| **严重程度** | 高（"能跑但答错"比报错更糟） |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | ① `status()` 增加 `embeddingAvailable` 字段并参与 `status` 判定（不可用则 `DEGRADED`）；<br>② `search()` 在模型不可用时返回 `degraded: true` 且 `matches: []`，让 Agent 明确说"政策库检索不可用，请人工确认"，而不是拿无关段落硬答；<br>③ 前端 `KnowledgeCard` 增加"降级"状态展示。 |
| **不修的影响** | 换台电脑演示，政策回答变成"看起来有依据其实全是文档前几段"，一问细节就露馅 |

---

### A12｜作业2/3 配套单元测试 4 类失败原因，`mvn test` 全红

| 字段 | 内容 |
|---|---|
| **类型** | 测试缺陷（陈旧测试 + 环境不兼容） |
| **通俗解释** | 测试是照着"上一版实现"写的，实现重构后没同步：① `TextEmbeddingServiceTest` 用 `new TextEmbeddingService()`，但构造器早就改成要传 `modelDir` → 编译期就错；② `CatalogSearchServiceTest` mock 的是 `bookRepository.findAll()`，实现已改成调 `findByTitleContainingOr...` → mock 返回空，断言失败；③ `PolicyRagServiceTest` 同样是构造器不匹配；④ `ShoppingAgentServiceTest` / `AssistantServiceTest` 是 JDK 25 下 Mockito 无法 mock（`Could not modify all classes`）。 |
| **触发场景** | `cd bookstore-backend && ./mvnw test` |
| **存在置信度** | **100%**（38 用例：1 failure + 12 errors，共 10 个测试类红） |
| **影响范围** | 作业2、作业3、作业4 的"自动化测试"证据；整份交付的可信度 |
| **严重程度** | 中高 |
| **修复推荐度** | 必须修（至少让作业2/3/4 相关测试变绿） |
| **修复难度** | 中 |
| **建议修复方案** | ① `TextEmbeddingServiceTest`：`new TextEmbeddingService("../.models/bge-small-zh-v1.5")`；<br>② `CatalogSearchServiceTest`：stub 改成 `findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc(any(),any(),any())`；<br>③ `PolicyRagServiceTest`：按新构造器传 `Resource` + `TextEmbeddingService`；<br>④ Mockito 问题：装 JDK 21 跑测试（见 A23），或把 `spring-boot-starter-parent` 升到 3.4+ 以获得支持 JDK 25 的 Mockito。 |
| **不修的影响** | 评委跑一次 `mvn test` 就看到满屏红，会直接质疑"代码没测过" |

---

### A13｜重复 ISBN 不拦截，文档承诺的 409 从未出现

| 字段 | 内容 |
|---|---|
| **类型** | 业务校验缺失 / 文档-实现不一致 |
| **通俗解释** | `openapi.json` 明确写"ISBN 在系统内唯一，重复时返回 409"，但 `AdminBookServiceImpl.createBook` 压根没查重，数据库也没唯一索引。 |
| **触发场景** | 连续两次 `POST /api/books` 传同一个 ISBN |
| **存在置信度** | **100%**（实测两次都 201，生成 id 15、16，ISBN 都是 `9780000000001`） |
| **影响范围** | 作业1 评分项 D（状态码完整性）；作业2 的 `findFirstByIsbn` 会随机命中其中一本 |
| **严重程度** | 中高 |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | ① `createBook` 前 `if (bookRepository.existsByIsbn(request.isbn())) throw new DuplicateIsbnException(...)`，`GlobalExceptionHandler` 映射 409；<br>② `Book.isbn` 加 `@Column(unique = true)`（注意先清理现有重复数据，否则 `ddl-auto: update` 会失败）。 |
| **不修的影响** | 按文档测一遍就发现 409 不存在；同一本书在库存/价格接口上出现两个结果 |

---

### A14｜错误响应体有三种形状，没有一种符合文档

| 字段 | 内容 |
|---|---|
| **类型** | 契约不一致（错误响应） |
| **通俗解释** | 文档定义 `ErrorResponse = {status, error, message, path, timestamp}`。实际：业务异常返回 `{"message":...}`；校验异常返回 `{"message":"参数错误","details":{...}}`；参数类型错误（`page=abc`）走 Spring 默认处理器返回 `{timestamp,status,error,path}`——**恰恰没有 message**。前端 `apiClient` 为了兼容，同时读 `details` 和 `message`。 |
| **触发场景** | `GET /api/books/99999`（404）、`POST` 缺字段（400）、`GET /api/books?page=abc`（400） |
| **存在置信度** | **100%**（三种都实测抓到了） |
| **影响范围** | 作业1 评分项 D"响应结构体（状态码、错误信息）"；前端错误提示 |
| **严重程度** | 中高 |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | 在 `GlobalExceptionHandler` 统一产出文档结构：`{status, error, message, path, timestamp}`（`details` 作为可选扩展字段），并新增 `@ExceptionHandler(MethodArgumentTypeMismatchException.class)`、`MissingServletRequestParameterException`，避免落到 Spring 默认体。 |
| **不修的影响** | 用 Swagger/Postman 的 schema 校验一跑就报错；"错误信息规范"这一分站不住 |

---

### A15｜`size` 默认值和越界行为与文档不一致

| 字段 | 内容 |
|---|---|
| **类型** | 契约不一致（参数语义） |
| **通俗解释** | 文档写 `size` 默认 20、范围 1–100、越界返回 400。实际 `@RequestParam(defaultValue = "10")`，且 `safeSize = max(1, min(size, 100))` 静默截断——`size=0` 返回 1 条、`size=1000` 返回 100 条，都是 200。 |
| **触发场景** | 不带 `size` 请求；或传 `size=0` / `size=1000` |
| **存在置信度** | **100%**（实测三次） |
| **影响范围** | 作业1 文档准确性；分页调用方 |
| **严重程度** | 中 |
| **修复推荐度** | 建议 |
| **修复难度** | 低 |
| **建议修复方案** | 二选一：<br>① 实现向文档靠：`defaultValue = "20"` + `@Min(1) @Max(100)` + 类上加 `@Validated`，越界抛 `ConstraintViolationException`（已有处理器，返回 400）；<br>② 文档向实现靠：把 default 改成 10，把"400"改成"自动收敛到 1–100"。**推荐 ①**，因为文档已经声明了 400。 |
| **不修的影响** | 文档和实现对不上；不传 size 时每页条数与文档示例不符 |

---

### A16｜`POST /api/books` 少了 `Location` 响应头

| 字段 | 内容 |
|---|---|
| **类型** | RESTful 规范细节 |
| **通俗解释** | 文档写了 201 会带 `Location: .../api/books/{id}`，实际只是 `ResponseEntity.status(CREATED).body(...)`。 |
| **触发场景** | 创建图书后看响应头 |
| **存在置信度** | **100%**（实测无 Location 头） |
| **影响范围** | 作业1 评分项 C"符合 RESTful 规范"的细节分 |
| **严重程度** | 低 |
| **修复推荐度** | 建议（顺手） |
| **修复难度** | 低 |
| **建议修复方案** | `return ResponseEntity.created(URI.create("/api/books/" + created.id())).body(created);` |
| **不修的影响** | 严格按 REST 打分时会扣细节分 |

---

### A17｜`openapi.json` 没声明安全方案，写接口的 401/403 缺失

| 字段 | 内容 |
|---|---|
| **类型** | 契约不完整 |
| **通俗解释** | 实际 `POST /api/books`、`PATCH /api/books/{id}/stock` 都必须带 `Bearer ADMIN` token（实测匿名 401、顾客 403），但文档里既没有 `components.securitySchemes`，也没在这两个操作上写 401/403。 |
| **触发场景** | 别人按文档调 `POST /api/books` 直接 401；项目自带校验脚本也报 warn/fail |
| **存在置信度** | **100%**（脚本输出 + 实测 401/403） |
| **影响范围** | 作业1 评分项 D"接口定义完整" |
| **严重程度** | 中 |
| **修复推荐度** | 强烈建议 |
| **修复难度** | 低 |
| **建议修复方案** | 补 `components.securitySchemes.bearerAuth = {type: http, scheme: bearer, bearerFormat: JWT}`；两个写操作加 `"security": [{"bearerAuth": []}]`，responses 补 401/403。 |
| **不修的影响** | 文档"看起来完整"，一对接就 401，属于最关键的信息缺失 |

---

### A18｜11 本书里 5 本 `isbn` 为 null，违反自家 schema

| 字段 | 内容 |
|---|---|
| **类型** | 数据质量 / schema 违约 |
| **通俗解释** | 文档里 `isbn` 是 `required`、`type: string`、`minLength: 10`。但 id 1–5（《1984》《C++ Primer》《Java 核心技术》等）的 `isbn` 全是 NULL，接口原样返回 `"isbn": null`。 |
| **触发场景** | `GET /api/books/1`；或对这几本书用作业2 的 `check_inventory` 查库存 |
| **存在置信度** | **100%**（MySQL 直查 + 接口实测） |
| **影响范围** | 作业1 schema 校验；作业2 的 ISBN 库存查询覆盖率（只有 4/11 本能查） |
| **严重程度** | 中 |
| **修复推荐度** | 建议 |
| **修复难度** | 中（要补真实 ISBN） |
| **建议修复方案** | ① 补齐 5 本书的 ISBN（`init.sql` + 现有库同步 UPDATE）；<br>② 若业务上允许无 ISBN，则把 schema 改为 `"nullable": true` 并去掉 required——**二选一，别两边都不动**。 |
| **不修的影响** | 任何 schema 校验工具都会标红；作业2 演示"换本书查库存"时容易查不到 |

---

### A19｜自带的 `validate_openapi.js` 判定口径错，真问题被假报错淹没

| 字段 | 内容 |
|---|---|
| **类型** | 工具缺陷 |
| **通俗解释** | 脚本硬编码去找 `doc.paths['/api/books/{id}']`，但文档用的是 `{bookId}`（文档内部是自洽的、OpenAPI 合法），于是报"缺少 GET /api/books/{id}"；又要求必须有 `PUT /api/books/{bookId}`，可作业1 只要求"列表/详情/新增/更新库存"，PUT 属于额外要求。结果每次跑都是 4 条 error，其中只有 2 条（缺 401/403）是真的。 |
| **触发场景** | `node tools/validate_openapi.js` |
| **存在置信度** | **100%**（实测输出 4 errors + 2 warnings） |
| **影响范围** | 作业1 自检流程；容易误判"文档已达标"或"一直修不好" |
| **严重程度** | 中 |
| **修复推荐度** | 建议（改 10 行） |
| **修复难度** | 低 |
| **建议修复方案** | 路径匹配改成"遍历 `paths`，把模板变量归一化后比较"（`{bookId}` → `{}`）；`PUT` 改为可选检查（warning 而非 error）；把 `security` 检查升级为 error。 |
| **不修的影响** | 自检长期红着，改到最后大家都当它是噪音，真错就漏过去了 |

---

### A20｜工具轮次用尽直接 502，没有"最后一次总结"

| 字段 | 内容 |
|---|---|
| **类型** | 健壮性缺陷 |
| **通俗解释** | `AssistantService` 的 `for (round = 0; round < 4; round++)` 结束后直接 `throw DeepSeekApiException`，即使模型已经有工具结果、只差一句自然语言总结，也会被当成失败返回 502。 |
| **触发场景** | 模型连续 4 轮都要求调工具（问题复杂 / 模型钻牛角尖） |
| **存在置信度** | 中高（逻辑确定，未构造出实际触发） |
| **影响范围** | 作业2 的稳定性（演示时偶发"请求失败"很难解释） |
| **严重程度** | 中 |
| **修复推荐度** | 建议 |
| **修复难度** | 低 |
| **建议修复方案** | 循环结束后再发一次**不带 tools** 的请求：`request.remove("tools")` + `tool_choice=none`，让模型基于已有 Observation 收尾；只有这次也失败才抛异常。 |
| **不修的影响** | 复杂问题偶发 502，答辩现场无法解释也没法兜底 |

---

### A21｜`INVALID_ISBN` 自纠正分支实际触发不到

| 字段 | 内容 |
|---|---|
| **类型** | 演示可复现性缺陷 |
| **通俗解释** | `BookstoreSkillService.validateIsbn` 里的 `INVALID_ISBN` 分支写得挺好，但实测输入"ISBN 是 1234"时，模型在**调工具之前**就自己判断出格式不对，直接回复用户，`toolCalls` 是空数组——工具级的自纠正证据拿不到。 |
| **触发场景** | 想演示作业2 评分项 E 的"错误 ISBN → 模型 Self-Correction" |
| **存在置信度** | **100%**（实测 `toolCalls: []`） |
| **影响范围** | 作业2 评分项 E 的证据链 |
| **严重程度** | 中 |
| **修复推荐度** | 建议 |
| **修复难度** | 低 |
| **建议修复方案** | 换一个"格式合法但库里没有"的例子（如 `9780000000009`）来展示 `found=false` 的纠正；或者在 System Prompt 里加一句"无论 ISBN 看起来是否合法，都必须先调用工具确认"，让工具级 `INVALID_ISBN` 也能被触发。 |
| **不修的影响** | 异常处理这一分只能靠超时案例撑，少一个可展示分支 |

---

### A22｜`CatalogSearchService` 残留大段死代码，`relevanceScore` 恒为 1.0

| 字段 | 内容 |
|---|---|
| **类型** | 代码质量 / 可维护性 |
| **通俗解释** | `features()`、`overlap()`、`normalize()`、`nonNull()`、`ScoredBook` 全都没人调用了（上一版打分算法被换成纯 LIKE），`Comparator` import 也没用；返回的 `relevanceScore` 硬编码 `1.0`。 |
| **触发场景** | 答辩追问"你的书目检索相关性怎么算的" |
| **存在置信度** | **100%**（代码静态确认；也是 `CatalogSearchServiceTest` 失败的根因） |
| **影响范围** | 作业3 的检索质量说明 |
| **严重程度** | 低（不影响运行） |
| **修复推荐度** | 建议 |
| **修复难度** | 低（删除） |
| **建议修复方案** | 删掉死代码；要么老实标注 `relevanceScore` 为"是否命中"的 0/1，要么接 A09 的 tag 兜底并给出真实排序依据。 |
| **不修的影响** | 代码像"改到一半没清理"，评审印象分下降 |

---

### A23｜pom 要求 JDK 21，本机只有 17/25；JDK 25 下 Mockito 直接崩

| 字段 | 内容 |
|---|---|
| **类型** | 环境/依赖不匹配 |
| **通俗解释** | `pom.xml` 写 `java.version=21`，但机器上装的是 JDK 17 和 25（没有 21）。用 17 编译直接"不支持发行版本 21"；用 25 能编译，但 Spring Boot 3.2.1 带的 Mockito 版本在 25 上无法 mock（`Could not modify all classes`），作业2/3 的两个核心测试因此报错。 |
| **触发场景** | 换机器 / 新环境按 README 直接 `mvnw test` |
| **存在置信度** | **100%**（17 编译报错、25 测试报错均已实测） |
| **影响范围** | 作业2/3/4 的测试与构建可复现性 |
| **严重程度** | 中 |
| **修复推荐度** | 建议 |
| **修复难度** | 中 |
| **建议修复方案** | ①（推荐）装 JDK 21 并在 README/说明里写死 `JAVA_HOME`；<br>② 或把 `spring-boot-starter-parent` 升到 3.4.x/3.5.x（内置 Mockito 5.14+，支持 JDK 25），并回归一遍；<br>③ 加 `.mvn/jvm.config` 或 `maven.compiler.release` 明确目标版本。 |
| **不修的影响** | 换台电脑就编不过 / 测不过，交付可复现性差 |

---

## 四、建议修复顺序（4 批）

**第 1 批：让作业4 能演示（不改业务逻辑，全是低风险改动）**
1. A01 给 `jwt.secret` 默认值 + 补 README
2. A02 拦截器补 `/api/admin/**` 角色校验
3. A05 文档路径 `/api/v1/` → `/api/`
4. A07 返回 `isVirtual` + `toString()`
5. A06 测试补 `getRequestURI/getMethod` stub

> 做完这一批，作业4 的 A–E 五项都能拿出干净的截图。

**第 2 批：让作业1 的文档与实现对齐（改 2 个文件 + 1 个脚本）**
6. A13 重复 ISBN → 409
7. A14 统一错误响应体
8. A15 size 默认 20 + `@Min/@Max`
9. A16 加 `Location`
10. A17 补 `securitySchemes`
11. A19 修校验脚本口径

**第 3 批：让作业2/3 的演示稳定（要动一点逻辑）**
12. A09 补"微服务"主题书 + 检索兜底 + 空结果短路
13. A10 并行调用分别生成 Thought
14. A11 状态字段区分 `READY/DEGRADED`
15. A12 修 4 个陈旧测试
16. A20、A21 收尾轮 + 换个可复现的异常案例
17. A08 重新打作业2 提交包

**第 4 批：收尾**
18. A03（把鉴权演示路径写清楚，属文档为主）
19. A04、A18、A22、A23

---

## 五、已验证正常的部分（别白改）

以下是我实测**跑通**的，修 bug 时不要动它们：

- **作业1**：分页（`page`/`size`）、`category` 分类过滤（返回 4 本计算机书）、详情、`POST /api/books` 201、`PATCH /api/books/{id}/stock` 200、负库存 400、匿名写 401、顾客写 403 —— 全部符合预期。
- **作业2**：真实调用 DeepSeek Responses API 成功。`check_inventory` + `get_competitor_price` 两个工具名、参数、返回值都对；价格 5900 分 → 回复 `¥59.00` 换算正确；`00000` 触发 `COMPETITOR_API_TIMEOUT` 且模型如实说明"接口超时，建议稍后重试"；非法 ISBN 时模型正确拒绝并给出格式要求。
- **作业3**：政策文档 9 个 chunk、512 维、`READY`；"拆了塑封还能退吗"检索 Top1 = `塑封图书`（相似度 0.7934）；ReAct 三步链路完整，最终回答同时区分了"图书推荐"和"政策依据"。
- **作业4**：虚拟线程**确实生效**（`VirtualThreadExecutor` 在进程里）；`JWT` 生成/解析/过期校验正常；`/api/secure/books` 匿名 401、带 token 200。
- **前端**：`npm run build` 通过（1.38 MB bundle，只有体积 warning）。
- **提示**：以上探测用的临时账号（`probe_hw_1`）和测试图书（ISBN `9780000000001`）我已从 MySQL 删除，服务进程已关闭，工作区无残留改动。

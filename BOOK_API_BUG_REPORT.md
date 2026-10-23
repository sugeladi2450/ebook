# 图书核心接口 Bug 报告（列表 / 详情 / 新增 / 库存）

> 检查范围：`GET /api/books`、`GET /api/books/{id}`、`POST /api/books`、`PATCH /api/books/{id}/stock`（附带 `PUT /api/books/{id}`、`GET /api/books/admin`）
> 检查时间：2026-10-24　检查方式：读代码 + 真实启动服务打接口 + 直连 MySQL 核对 + 跑单元测试
> **本次未修改任何代码**，所有实测账号/图书已清理，数据库已复原为检查前的 11 条记录。

---

## 0. 结论速览

| 编号 | 优先级 | 功能 | 一句话结论 | 置信度 |
|---|---|---|---|---|
| K01 | **P0** | 列表 | 接口把结果包进了 `data`，前端还在按老结构取 `items` → **首页书籍列表恒为空（"共 0 本"）** | 已实测 |
| K02 | **P0** | 管理端列表 | `GET /api/books/admin` **匿名就能访问**，零鉴权 | 已实测 |
| K03 | P1 | 新增 | 重复 ISBN 不校验、数据库无唯一索引 → 连续两次都返回 201 | 已实测 |
| K04 | P1 | 新增 | 请求里的 `description` 被静默丢弃，新书详情**永远显示"暂无简介"** | 已实测 |
| K05 | P1 | 更新 | `PUT` 少传字段就把价格清零、封面清空、ISBN 抹掉（库存却保留） | 已实测 |
| K06 | P1 | 列表 | 分类过滤是"子串包含"：`category=小说` 会把"文学/经典小说"也带出来 | 已实测 |
| K07 | P1 | 列表 | 同时传 `category` + `keyword` 时，分类条件被**静默忽略** | 已实测 |
| K08 | P1 | 列表 | 分页参数越界被静默修正（`size=0`→1、`size=1000`→100），默认 10 与文档 20 不符，错误体还缺 `message` | 已实测 |
| K09 | P1 | 新增 | 契约里必填的 `isbn/tag/price/stock` 实际都可省略，能建出 `isbn=null`、`price=0` 的书 | 已实测 |
| K10 | P1 | 库存 | 库存更新是"读-改-写"，与下单扣减并发会互相覆盖（丢失更新） | 代码级高 |
| K11 | P2 | 列表 | 列表返回全部长文本字段，且查询无 `ORDER BY` | 已实测 |
| K12 | P2 | 列表 | 关键词里带 `%` 就搜不到（书名"100%纯棉手册"用 `100%` 查返回 0） | 已实测 |
| K13 | P2 | 详情 | 详情页优先用列表给的快照，不重新请求接口 → 显示过期库存/价格 | 代码级确定 |
| K14 | P2 | 详情 | 404 文案是英文 `Book not found with id: 99999`，且缺 `status/error/path/timestamp` | 已实测 |
| K15 | P2 | 列表 | 前端没有任何分页/分类控件，`fetchBooksPaged` 是死代码；书超 100 本永远看不到 | 代码级确定 |
| K16 | P2 | 列表 | 列表加载失败被吞成空数组，"服务挂了"与"没有书"无法区分；封面为空显示破图 | 代码级确定 |
| K17 | P2 | 全部 | 这四个接口**零 Controller 测试、零 AdminBookService 测试**，唯一单测只测一个没人调用的死方法 | 已实测 |
| K18 | P2 | 列表/详情 | 库里两条脏数据（书名 `????`、ISBN 重复）会污染列表、分类过滤和库存查询 | 已实测 |
| K19 | P3 | 列表 | 公开参数 `slow=true` 可让任何人每次请求多睡 300ms，响应还泄露内部线程名 | 已实测 |

---

## 1. P0：不修就等于功能没做

### K01 · 列表接口响应被包了一层 `data`，前端列表页恒为空

| 字段 | 内容 |
|---|---|
| 类型 | 前后端契约不一致 / 集成回归 |
| 存在置信度 | **100%（已实测响应结构 + 代码路径唯一）** |
| 影响范围 | 首页书籍列表（`/` 路由）、关键词搜索、全站图书入口 |
| 严重程度 | 致命（页面看起来"一本书都没有"） |
| 修复推荐度 | 必须立刻修 |
| 修复难度 | 极低（2 行） |

**产生原因**
提交 `3b02fd0`（"虚拟线程演示整合到公开接口"）把 `BookController.getBooks` 的返回类型从 `PageResult<BookResponse>` 改成了 `Map.of("data", result, "thread", ..., "slow", ...)`，但前端 `bookApiService.js:10` 仍在读 `result.items`，全仓没有任何地方读 `result.data`。

**通俗解释**
后端把"书架"装进一个叫 `data` 的箱子再递过来，前端却还在箱子外面找书，找不到就当"没有书"。

**触发场景**
打开首页 / 进入书籍列表（走 `bookListLoader` → `fetchBooks()`），或搜索任意关键词。
实测响应：`{"slow":false,"data":{"items":[...],"totalItems":11,...},"thread":"tomcat-handler-161"}`；前端 `Array.isArray(result)` 为 false，`result.items` 为 `undefined`，`?? []` 得到空数组。

**建议修复方案**
优先改后端（同时满足作业1 的 `BookPage` 契约）：
```java
// BookController: 直接把分页对象作为响应体，演示用的 thread/slow 放到响应头
return ResponseEntity.ok()
        .header("X-Demo-Thread", Thread.currentThread().toString())
        .body(result);
```
若必须保留 `data` 包装，则前端同步改：`const payload = result.data ?? result; const books = payload.items ?? [];`，并同步修 `openapi.json` 的 `BookPage` 与前端所有调用点。

**不修的影响**
整个书店"没有书可看"，详情页只能靠直接输入 URL 打开，作业1 的验收（翻页、分类过滤、详情跳转）全部无法演示。

---

### K02 · `GET /api/books/admin` 匿名可访问

| 字段 | 内容 |
|---|---|
| 类型 | 鉴权绕过 / 越权访问 |
| 存在置信度 | 100%（实测匿名 200，返回 11 条） |
| 影响范围 | 管理端图书列表（含 ISBN、库存、完整简介），以及未来加到此接口的任何字段 |
| 严重程度 | 高 |
| 修复推荐度 | 必须修 |
| 修复难度 | 低（改白名单匹配方式） |

**产生原因**
`JwtAuthenticationInterceptor.isPublicEndpoint()` 用前缀判断：
```java
if ("GET".equals(method) && path.startsWith("/api/books")) return true;
```
`/api/books/admin` 同样以 `/api/books` 开头，于是被当成"公开的书目浏览"直接放行，后面的 ADMIN 角色校验根本没执行。
另外 `WebConfig` 里的 `excludePathPatterns("GET /api/books", "GET /api/books/*")` 是**无效写法**（Spring 不认识 `"GET /path"` 这种字符串），从来没生效过——所有放行实际都依赖上面那段 `startsWith`。

**通俗解释**
保安只看了"是不是来书店"（路径前缀），没看"是不是要进员工办公室"（`/admin`）。

**触发场景**
不带任何 token 访问 `GET /api/books/admin` → 200；带普通顾客 token 访问 → 同样 200。

**建议修复方案**
```java
// 1) 精确匹配公开的图书读取路径，明确排除 /admin
private boolean isPublicBookRead(String method, String path) {
    if (!"GET".equals(method)) return false;
    return path.equals("/api/books")
        || path.matches("^/api/books/\\d+$");
}
// 2) 删掉 WebConfig 里那两行无效的 excludePathPatterns
// 3) 管理端接口路由建议改到 /api/admin/books，与其它管理接口保持一致，避免前缀撞车
```

**不修的影响**
管理端接口实际上"只有登录框、没有门锁"；现在泄露的是公开书目数据，一旦有人往这个接口加成本价、进货量、下架标记，就是直接的数据泄露。

---

## 2. P1：功能能跑，但结果不对 / 会丢数据

### K03 · 重复 ISBN 不校验，数据库也没有唯一索引

| 字段 | 内容 |
|---|---|
| 类型 | 业务规则缺失 / 数据完整性 |
| 存在置信度 | 100%（实测两次 201，生成 id 17、18 同 ISBN） |
| 影响范围 | 新增图书、书目列表、作业2 的 `check_inventory`（按 ISBN 查库存） |
| 严重程度 | 高 |
| 修复推荐度 | 强烈建议 |
| 修复难度 | 中（要先清脏数据才能加索引） |

**产生原因**
`AdminBookServiceImpl.createBook` 只做 `save`，没有查重；`book` 表只有主键，`isbn` 上没有唯一索引；`openapi.json` 明确写了"重复时返回 409"，实现里 409 分支根本不存在。

**通俗解释**
同一个身份证号能办两张读者证，之后按身份证查人，系统只能随便给一个。

**触发场景**
同一个 ISBN 连续 POST 两次（实测：`9780000000001` 建出 id 17 和 18）；库里现存 id 13/14 就是同 ISBN `9787111000000`，库存分别是 10 和 99。

**建议修复方案**
```java
// 1) 先清数据：SELECT isbn,COUNT(*) FROM book GROUP BY isbn HAVING COUNT(*)>1;
// 2) 加唯一索引：ALTER TABLE book ADD UNIQUE KEY uk_book_isbn (isbn);
// 3) Service 里显式查重并抛 DuplicateIsbnException → 409
bookRepository.findFirstByIsbn(isbn).ifPresent(b -> { throw new DuplicateIsbnException(isbn); });
// 4) 兜底：createBook 捕获 DataIntegrityViolationException → 409（并发下的双保险）
```

**不修的影响**
目录里出现"同名同 ISBN 两本书"，价格/库存互相矛盾；作业2 的库存查询用 `findFirstByIsbn`（无排序），返回哪一本不确定，演示时可能报出 99 本而实际货架上只有 10 本。

---

### K04 · 新增图书不支持 `description`，新书详情永远"暂无简介"

| 字段 | 内容 |
|---|---|
| 类型 | 字段缺失 / 契约不符 |
| 存在置信度 | 100%（实测传入 description 后返回 `"description":"暂无简介"`） |
| 影响范围 | 新增图书 → 详情页简介、列表卡片摘要 |
| 严重程度 | 中高 |
| 修复推荐度 | 强烈建议 |
| 修复难度 | 低 |

**产生原因**
`AdminBookRequest` 只有 `title/author/cover/isbn/stock/price/tag` 七个字段，Jackson 把请求里多出来的 `description` 直接丢掉；`applyRequest` 发现为空就补 `"暂无简介"`。`openapi.json` 的 `CreateBookRequest` 里则明确列了 `description`。前端管理页表单也没有简介输入框。

**通俗解释**
表单上让你写简介，后端收件时把这张纸直接扔了，最后贴上"暂无简介"的标签。

**触发场景**
`POST /api/books` 带 `"description":"这是通过接口新增的简介"` → 201，但返回体里 `description` 是 `"暂无简介"`；详情页同样。

**建议修复方案**
`AdminBookRequest` 补 `@Size(max = 2000) String description`（可选再补 `translator`、`publishLine`），`applyRequest` 里 `book.setDescription(hasText ? trim : "暂无简介")`；前端新增/编辑弹窗加"简介"文本域。

**不修的影响**
所有通过后台新增的书都是"无简介"的空壳，详情页对用户没有信息量；作业1 的请求体 schema 与实际接受字段对不上，是明显的扣分点。

---

### K05 · `PUT` 少传字段就清零价格 / 清空封面 / 抹掉 ISBN

| 字段 | 内容 |
|---|---|
| 类型 | 数据丢失 / 更新语义不一致 |
| 存在置信度 | 100%（实测：只传 title/author/tag → price=0、cover=""、isbn=null，stock 保留 9） |
| 影响范围 | 图书编辑（管理端）、任何按 PATCH 习惯调 PUT 的客户端 |
| 严重程度 | 高（静默毁数据） |
| 修复推荐度 | 强烈建议 |
| 修复难度 | 低 |

**产生原因**
`applyRequest` 对字段的处理规则不统一：`stock == null` 时"保留原值"，而 `price == null` 直接 `0`、`cover` 空则 `""`、`isbn` 空则 `null`。同一个请求里三种语义并存。

**通俗解释**
改书名的时候，系统顺手把价格打了 0 折、把封面撕了、把 ISBN 涂了——因为"你没传"被当成"你要清空"。

**触发场景**
`PUT /api/books/17` 只传 `{"title","author","tag"}` → 200，但价格变 0、封面变空串、ISBN 变 null。前端正常走弹窗会带上全部字段，所以 UI 路径暂时不触发，但任何脚本、Postman、第三方对接都会中招。

**建议修复方案**
二选一，别混着来：
- 把该接口语义改成 **PATCH**：`null` 一律表示"不修改"，只更新非 null 字段（和 `stock` 现有行为对齐）；
- 或保持 PUT 全量替换，但把 `price/isbn/tag` 全部加 `@NotNull`，请求缺字段直接 400，绝不静默写 0。

**不修的影响**
一次"只改标签"的调用就能让书变成 0 元、无封面、无 ISBN，而列表照常展示，很难第一时间发现是哪次操作弄坏的。

---

### K06 · 分类过滤是"子串包含"，跨分类串味

| 字段 | 内容 |
|---|---|
| 类型 | 查询逻辑错误 / 数据模型设计缺陷 |
| 存在置信度 | 100%（实测 `category=小说` 返回 3 本，含两本"文学/…小说"） |
| 影响范围 | 书目列表分类过滤、前台分类导航（若后续加） |
| 严重程度 | 中高 |
| 修复推荐度 | 建议修 |
| 修复难度 | 中（涉及 tag 数据规范化） |

**产生原因**
`findByTagContaining(category)` 生成的是 `tag LIKE '%分类%'`；而库里的 tag 是复合字符串（`文学 / 经典小说`、`计算机 / Java`），所以任何子串都会命中。

**通俗解释**
按"小说"找书，结果把"文学/经典小说"也算成小说分类——因为书名分类里正好带"小说"两个字。

**触发场景**
- `category=小说` → 3 本（id 1、6、9），其中 1、6 属于"文学"大类；
- `category=Java` → 1 本（这个刚好符合直觉，容易让人误以为过滤没问题）。

**建议修复方案**
根治：把 `tag` 拆成 `category`（一级）+ `sub_category`（二级）两列，或建 `book_category` 关联表，过滤走等值匹配。
过渡（不动表结构）：约定 tag 格式为 `一级 / 二级`，过滤改为
```sql
WHERE tag = :c OR tag LIKE CONCAT(:c, ' / %')
```
同时给前端提供 `GET /api/books/categories` 返回可选的分类枚举，避免自由输入。

**不修的影响**
分类页的内容不可信；数据越多串味越严重，"按分类浏览"这个核心导购入口失去意义。

---

### K07 · `category` 和 `keyword` 同时传，分类条件被静默忽略

| 字段 | 内容 |
|---|---|
| 类型 | 参数组合逻辑错误 |
| 存在置信度 | 100%（实测 `category=文学&keyword=Java` 返回 2 本计算机书） |
| 影响范围 | 列表页"在某个分类里搜索"的场景 |
| 严重程度 | 中 |
| 修复推荐度 | 建议修 |
| 修复难度 | 中（要写组合查询） |

**产生原因**
`BookServiceImpl.getBooksPaged` 是 `if (keyword != null) {...} else if (category != null) {...}`，两个条件互斥，keyword 优先，category 直接被丢弃且不报错。

**通俗解释**
你在"文学"分类里搜 Java，系统只记住了"搜 Java"，把"文学"忘得一干二净。

**触发场景**
`GET /api/books?category=文学&keyword=Java` → 返回 `计算机 / Java`、`计算机 / 程序设计` 两本，统计显示 total=2，与"文学"无关。

**建议修复方案**
改成 AND 组合查询：`BookRepository` 用 `JpaSpecificationExecutor` 拼条件，或写一条 JPQL：
```java
@Query("""
    SELECT b FROM Book b
    WHERE (:kw IS NULL OR b.title LIKE %:kw% OR b.author LIKE %:kw% OR b.tag LIKE %:kw%)
      AND (:cat IS NULL OR b.tag = :cat OR b.tag LIKE CONCAT(:cat, ' / %'))
    """)
```
（注意别再用方法名派生的 `Or...Containing`，加一个条件就得再写一个方法。）

**不修的影响**
一旦前端加上"分类 + 搜索"的组合交互，用户会看到明显不属于当前分类的结果，且没有任何报错提示可以排查。

---

### K08 · 分页参数越界被静默修正，默认值/错误体与文档不符

| 字段 | 内容 |
|---|---|
| 类型 | 参数校验缺失 / 契约不符 |
| 存在置信度 | 100%（逐项实测） |
| 影响范围 | 所有列表调用方、前端错误提示 |
| 严重程度 | 中 |
| 修复推荐度 | 建议修 |
| 修复难度 | 低 |

**产生原因**
`BookServiceImpl.getBooksPaged` 里 `Math.max(1, page)` / `Math.max(1, Math.min(size, 100))` 把非法值悄悄改成合法值；Controller 的 `defaultValue = "10"` 与 `openapi.json` 的 `default: 20` 不一致；`?page=abc` 由 Spring 默认机制处理，返回 `{timestamp,status,error,path}`，**没有 `message` 字段**。

**通俗解释**
你说"我要第 0 页"，系统不告诉你"页码从 1 开始"，而是默默给你第 1 页；你说"每页 0 条"，它给你 1 条——参数写错了永远发现不了。

**触发场景（实测）**

| 请求 | 状态码 | 实际结果 | 契约要求 |
|---|---|---|---|
| 无参数 | 200 | 10 条，pageSize=10 | 20 条 |
| `page=0` / `page=-3` | 200 | 当成第 1 页 | 400 |
| `size=0` / `size=-1` | 200 | pageSize=1 | 400 |
| `size=1000` | 200 | 截断为 100 | 400（"size 必须介于 1 和 100 之间"） |
| `page=abc` | 400 | 体里**没有** `message` | 统一 ErrorResponse |
| `page=99&size=3` | 200 | 空数组 | 契约未定义（建议文档说明） |

**建议修复方案**
```java
@GetMapping("/books")
public ResponseEntity<...> getBooks(
    @RequestParam(defaultValue = "1")  @Min(1) int page,
    @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, ...)
```
类上加 `@Validated`；`GlobalExceptionHandler` 增加 `MethodArgumentTypeMismatchException` 与 `ConstraintViolationException` 的处理，统一输出 `{status,error,message,path,timestamp}`；service 层去掉静默 clamp。

**不修的影响**
前端传错参数时用户只看到 "Request failed with status 400"（因为 `apiClient.js` 取不到 `message`）；作业1 的"参数边界"验收项会被逐条打叉。

---

### K09 · 新增图书的必填项形同虚设

| 字段 | 内容 |
|---|---|
| 类型 | 入参校验缺失 / 契约不符 |
| 存在置信度 | 100%（实测只传 title/author 也 201） |
| 影响范围 | 新增图书、目录数据质量、下游按 ISBN 的功能 |
| 严重程度 | 中高 |
| 修复推荐度 | 建议修 |
| 修复难度 | 低 |

**产生原因**
`AdminBookRequest` 里只有 `title`、`author` 是 `@NotBlank`，`isbn` 只有 `@Size(max=64)`，`tag/price/stock` 都允许 null；`applyRequest` 再给它们补默认值（tag="图书"、price=0、stock=100）。而 `openapi.json` 的 `CreateBookRequest.required` 是 `[title, author, isbn, tag, price, stock]`，`Book.isbn` 还要求 `minLength: 10`。

**通俗解释**
表格上印着"这六项必填"，实际收件时只要你写了书名和作者，剩下四项自动填上"图书 / 0 元 / 100 本 / 无身份证"。

**触发场景**
`POST /api/books` 只传 `{"title":"探针最简书","author":"作者"}` → 201：
`{"isbn":null,"tag":"图书","price":0,"stock":100,"cover":"","description":"暂无简介"}`，该记录还立刻出现在列表里。

**建议修复方案**
```java
@NotBlank @Pattern(regexp = "\\d{10}|\\d{13}", message = "ISBN 必须是 10 位或 13 位数字")
String isbn,
@NotBlank String tag,
@NotNull @Min(0) Integer price,
@NotNull @Min(0) Integer stock,
```
同时前端表单把 ISBN/价格/库存设为必填（现在库存和价格是必填，ISBN/分类不是）。

**不修的影响**
目录里混进无 ISBN、0 元的书；作业2 按 ISBN 查询永远查不到这些书，作业1 的 `Book` schema（required isbn）与实际返回直接冲突。

---

### K10 · 库存更新是"读-改-写"，与下单扣减并发会丢更新

| 字段 | 内容 |
|---|---|
| 类型 | 并发 / 竞态条件 |
| 存在置信度 | 高（代码级确定，时间窗窄不易复现） |
| 影响范围 | 库存准确性、超卖 |
| 严重程度 | 中高 |
| 修复推荐度 | 建议修 |
| 修复难度 | 低-中 |

**产生原因**
`AdminBookServiceImpl.updateStock` 是 `findById → setStock → save`，JPA 提交时把包括 `stock` 在内的整行按**读到的快照值**写回。而订单侧用的是原子 `UPDATE book SET stock = stock - :n WHERE stock >= :n`（`deductStock`），两者并发时管理端的绝对赋值会覆盖掉刚发生的扣减。

**通俗解释**
管理员看到"还剩 10 本"正准备改成 50，这期间有人买走 2 本（实际 8 本），管理员保存后库存变回 50 —— 被买走的 2 本又"复活"了。

**触发场景**
`PATCH /api/books/3/stock {"stock":50}` 与一笔下单扣减在同一毫秒窗口内对同一本书执行。

**建议修复方案**
```java
// 原子更新，不读快照
@Modifying
@Query("UPDATE Book b SET b.stock = :stock WHERE b.id = :id")
int setStock(@Param("id") Long id, @Param("stock") int stock);
```
返回值 0 时抛 404；如需严格串行，再加 `@Version` 乐观锁或 `SELECT ... FOR UPDATE`。

**不修的影响**
秒杀/批量下单场景下库存对不上，实际发不出货或多卖；对账时找不到原因（因为两口子都"成功"了）。

---

## 3. P2：体验 / 可维护性 / 数据质量

### K11 · 列表返回全部长文本，且查询没有排序

| 字段 | 内容 |
|---|---|
| 类型 | 性能 / 响应体设计 |
| 存在置信度 | 100%（实测单本 444 字节，11 本 5050 字节；`findAll(pageable)` 无 Sort） |
| 影响范围 | 列表接口流量、翻页性能 |
| 严重程度 | 中低 |
| 修复推荐度 | 可选（数据量大时建议） |
| 修复难度 | 低 |

**产生原因**
列表直接复用 `BookResponse`，把 `intro/listDesc/description/intro2` 四个 TEXT 字段全带上；`PageRequest.of(page, size)` 没有排序参数。

**通俗解释**
买一页书单，商家把每本书的完整前言都复印给你了；而且这些书的摆放顺序没规定，今天从头排、明天可能从尾排。

**触发场景**
`GET /api/books?page=1&size=50`（当前 11 本无感，几百本时明显）；翻页顺序依赖数据库返回顺序（实测两次一致，但不保证）。

**建议修复方案**
新增 `BookSummary`（id/title/author/tag/price/cover/stock/sales），列表用它；`PageRequest.of(page-1, size, Sort.by("id").ascending())`。

**不修的影响**
目录上千本时首屏响应变大、翻页可能重复/漏行，排查起来很费时间。

---

### K12 · 关键词里带 `%` 或 `_` 搜不到

| 字段 | 内容 |
|---|---|
| 类型 | 查询转义 bug |
| 存在置信度 | 100%（书名"100%纯棉手册"，`keyword=100%` 返回 0，`keyword=纯棉` 返回 1） |
| 影响范围 | 关键词搜索 |
| 严重程度 | 低 |
| 修复推荐度 | 可选 |
| 修复难度 | 低 |

**产生原因**
`BookServiceImpl.escapeLike` 手工把 `%` 转成 `\%`，而 Spring Data 的 `Containing` 派生查询**自己也会对参数做转义**，结果变成 `\\\\%`，等于去找"反斜杠+百分号"。

**通俗解释**
两个人先后给同一句话加了一层引号，最后数据库要找的是"带引号的引号"，当然找不到。

**触发场景**
书名含 `%`/`_` 的书（如"100%纯棉手册"），用 `keyword=100%` 搜索 → total=0。

**建议修复方案**
删掉 `escapeLike`，直接用 `Containing`；若一定要自己控制，就改用 JPQL 显式 `LIKE :kw ESCAPE '\\'` 并只转义一次。

**不修的影响**
少数带特殊字符的书搜不出来，用户会认为"系统里没有这本书"。

---

### K13 · 详情页优先用列表快照，不重新请求接口

| 字段 | 内容 |
|---|---|
| 类型 | 前端数据一致性 |
| 存在置信度 | 100%（`BookDetailPage:14` `bookFromState || loadedBook`） |
| 影响范围 | 从列表点进详情的所有访问（主要路径） |
| 严重程度 | 中低 |
| 修复推荐度 | 可选 |
| 修复难度 | 低 |

**产生原因**
`BookCard` 通过 `state={{ book }}` 把列表里那份已格式化的对象传给详情页，详情页优先用它，loader 拉到的接口数据反而被忽略。

**通俗解释**
你手里拿着半小时前打印的书单去看详情，店员后来改的库存你根本看不到。

**触发场景**
停留在列表页 → 管理员改价/改库存 → 点进详情，价格和库存仍是旧值；另开标签直接访问 `/books/3` 才是最新的。

**建议修复方案**
详情页始终以 loader 数据为准，`state.book` 只用于首屏骨架/占位；或干脆不传 state，让详情页自己拉。

**不修的影响**
用户看到"有货"点进去却提示库存不足，或价格与结算页不一致，产生投诉。

---

### K14 · 404 文案英文、错误体字段不全

| 字段 | 内容 |
|---|---|
| 类型 | 错误响应不统一 |
| 存在置信度 | 100%（实测 `/api/books/99999` → `{"message":"Book not found with id: 99999"}`） |
| 影响范围 | 详情 404、所有异常分支的前端提示 |
| 严重程度 | 低 |
| 修复推荐度 | 建议修（作业1 有"统一错误响应"评分点） |
| 修复难度 | 低 |

**产生原因**
`ResourceNotFoundException` 的 message 用英文拼装；`GlobalExceptionHandler.errorBody` 只输出 `{message, details}`，而 `openapi.json` 的 `ErrorResponse` 要求 `{status, error, message, path, timestamp}`；类型转换错误又走 Spring 默认体，形成第三种形状。

**通俗解释**
同一个 APP，有的报错说英文，有的给半截信息，前端只能兜底显示"请求失败 400"。

**触发场景**
`GET /api/books/99999` / `GET /api/books/abc` / `PATCH .../stock {"stock":"abc"}` 分别返回三种不同结构的错误体。

**建议修复方案**
抽一个 `ApiError` record 统一输出五个字段（`status/error/message/path/timestamp`），`ResourceNotFoundException` 改中文"未找到 ID 为 X 的图书"，并给 `MethodArgumentTypeMismatchException` 加处理器。

**不修的影响**
前端错误提示不友好，作业1 的"错误码 + 统一错误响应"直接丢分。

---

### K15 · 前端没有分页和分类过滤，`fetchBooksPaged` 是死代码

| 字段 | 内容 |
|---|---|
| 类型 | 功能缺失 / 死代码 |
| 存在置信度 | 100%（全仓 grep 仅定义处出现） |
| 影响范围 | 列表页交互；"支持分页和分类过滤"这一验收点 |
| 严重程度 | 中（作为作业验收点则偏高） |
| 修复推荐度 | 建议修 |
| 修复难度 | 中 |

**产生原因**
`bookApiService.fetchBooksPaged()` 写完后没有任何组件调用；`bookListLoader` 固定 `fetchBooks()`（即 `?page=1&size=100`），关键词在前端 `filterBooksByKeyword` 里做本地过滤，页面也没有分页器/分类下拉。

**通俗解释**
后端提供了"翻页"和"按分类看"的能力，前端只搬了第一页，还没有分类按钮。

**触发场景**
书目超过 100 本后，第 101 本起永远不显示，且没有任何翻页入口；用户无法按分类浏览。

**建议修复方案**
列表页接 `fetchBooksPaged(page, size, category, keyword)`，用 URL query 保存 `page/category/q`（loader 已经能读 `request.url`），配 `Pagination` + 分类 `Select`；不用就把死代码删掉。

**不修的影响**
"分页 + 分类过滤"只在 Postman 里成立，演示和实际使用都体现不出来。

---

### K16 · 列表异常被吞成空数组，封面为空显示破图

| 字段 | 内容 |
|---|---|
| 类型 | 错误静默 / UI 健壮性 |
| 存在置信度 | 100%（`bookListLoader` catch → `books = []`；`applyRequest` 默认 `cover=""`） |
| 影响范围 | 列表页空态、新增图书的卡片展示 |
| 严重程度 | 低 |
| 修复推荐度 | 可选 |
| 修复难度 | 低 |

**产生原因**
loader 里 `catch { console.warn(...) }` 后返回空列表；`BookCard` 直接 `<img src={book.cover}>`，cover 为 `""` 时浏览器显示破图。

**通俗解释**
后端挂了，页面照样显示"共 0 本"，用户以为书店关门了；新书没填封面，卡片上就是一个破图标。

**触发场景**
后端未启动 / 超时 / 500 时打开首页；新增一本不填封面的书后浏览列表。

**建议修复方案**
loader 把异常抛给路由 `errorElement`，页面区分"加载失败（含重试）"与"暂无数据"；封面给默认占位图 + `onError` 兜底。

**不修的影响**
故障被伪装成"没数据"，排查时间长；新增图书的展示效果差。

---

### K17 · 这四个接口零 Controller 测试、零 AdminBookService 测试

| 字段 | 内容 |
|---|---|
| 类型 | 测试覆盖缺口 |
| 存在置信度 | 100%（`find src/test -name "*Controller*Test*"` 为空；`BookServiceImplTest` 4 个用例只覆盖 `getAllBooks`/`getBookById`） |
| 影响范围 | 回归安全（K01 这种回归本可以被一条断言拦住） |
| 严重程度 | 中 |
| 修复推荐度 | 建议修 |
| 修复难度 | 中 |

**产生原因**
只有 Service 层少量 Mockito 单测，没有任何 `@WebMvcTest`/MockMvc 契约测试；`BookService.getAllBooks()` 在实际代码里已无调用方（只有测试在用），`getBooksPaged`（分页+分类+关键词）则完全没有测试。

**通俗解释**
测试考的全是"已经不用的旧接口"，真正在用的新逻辑没人看着，所以 K01 把响应结构改坏了也没人报警。

**触发场景**
`mvn test`：`BookServiceImplTest` 4 个用例全绿，但改坏列表响应结构、去掉分类过滤、把 `size` 默认值改错，测试都不会红。

**建议修复方案**
补 `@WebMvcTest(BookController.class)`：断言列表响应**顶层**含 `items/totalItems/...`（防 K01 复发）、`page=abc` 返回 400 且体里有 `message`、匿名 `GET /api/books/admin` 返回 401；补 `AdminBookServiceImplTest`：重复 ISBN → 409、`stock=null` 保留原值、`price=null` 不写 0。

**不修的影响**
每次重构都靠人眼回归，同类问题会反复出现（K01 已经是第二次）。

---

### K18 · 两条脏数据污染目录

| 字段 | 内容 |
|---|---|
| 类型 | 数据质量 |
| 存在置信度 | 100%（`id 13/14` 的 title 十六进制为 `3F3F3F3F`，即四个半角问号；tag `3F3F`；ISBN 相同） |
| 影响范围 | 列表、详情、分类过滤（`category=??` 能查出这 2 本）、按 ISBN 查库存 |
| 严重程度 | 低-中（演示时很显眼） |
| 修复推荐度 | 建议修 |
| 修复难度 | 极低 |

**产生原因**
历史测试用非 UTF-8 客户端（终端/脚本）提交中文，字符在入库前被替换成 `?`；接口侧不做任何"可读性/重复"校验，于是脏数据留在生产库里。

**通俗解释**
书架上有两本连书名都印成"？？？？"的书，还和另一本共用同一个 ISBN。

**触发场景**
浏览列表第 3 页、搜索 `??`、按 ISBN `9787111000000` 查库存。

**建议修复方案**
```sql
DELETE FROM book WHERE id IN (13,14);           -- 确认无购物车/订单引用（外键会拦住）
```
清理后同步 K03 的唯一索引；`init.sql` 里也检查一下有没有同类占位数据。

**不修的影响**
演示时第一眼就能看到乱码书；配合 K03 的重复 ISBN，作业2 的库存演示可能取到错的那本（10 本 vs 99 本）。

---

### K19 · 公开参数 `slow=true` 可被滥用，且泄露内部线程名

| 字段 | 内容 |
|---|---|
| 类型 | 性能滥用 / 信息泄露 / 文档缺失 |
| 存在置信度 | 100%（实测 `?slow=true` 耗时 310ms，响应含 `thread: tomcat-handler-161`） |
| 影响范围 | 列表接口可用性、openapi 契约 |
| 严重程度 | 低 |
| 修复推荐度 | 可选 |
| 修复难度 | 低 |

**产生原因**
为演示虚拟线程在公开接口上加了 `Thread.sleep(300)` 开关，且把 `Thread.currentThread().getName()` 直接写进业务响应，`openapi.json` 里没有这个参数。

**通俗解释**
为了演示"我们能同时接待很多客人"，在门口装了个"每位客人都要排队 0.3 秒"的按钮，谁都能按。

**触发场景**
`GET /api/books?slow=true` 反复调用；或前端/评委照文档调用时发现响应里多出两个没见过的字段。

**建议修复方案**
用 `@Profile("demo")`/配置开关限定该参数（生产关闭）；线程信息放响应头 `X-Demo-Thread` 而非 body；在 `openapi.json` 里补上参数说明（或干脆移除，改用日志/actuator 证明虚拟线程）。

**不修的影响**
默认关闭时无实际危害，但会让接口契约变"多出来两个字段"，评审时容易被追问。

---

## 4. 建议修复顺序

| 批次 | 内容 | 说明 |
|---|---|---|
| **第 1 批（立刻）** | K01、K02 | K01 让首页没书、K02 让管理端裸奔，两处改动都只有几行 |
| **第 2 批（同一天）** | K03、K04、K05、K09 | 都是"新增/编辑"的守门问题，一起改完再跑一遍接口回归 |
| **第 3 批（本周）** | K06、K07、K08、K10、K14 | 查询语义与参数校验，建议顺带补 `@WebMvcTest`（K17）防复发 |
| **第 4 批（有空再做）** | K11、K12、K13、K15、K16、K18、K19 | 性能、体验、数据清理 |

## 5. 实测证据附录（关键请求与结果）

```
GET /api/books?page=1&size=2
→ 200 {"slow":false,"data":{"items":[...],"totalItems":11,"totalPages":6,
        "currentPage":1,"pageSize":2},"thread":"tomcat-handler-161"}
  （顶层没有 items，前端 result.items === undefined）

GET /api/books?size=0        → 200  pageSize=1
GET /api/books?size=1000     → 200  pageSize=100
GET /api/books?page=0        → 200  currentPage=1
GET /api/books?page=abc      → 400  {"timestamp","status","error","path"}   ← 无 message
GET /api/books（无参数）      → 200  pageSize=10                            ← 文档写 20

GET /api/books?category=小说&size=50
→ 200 total=3 [1:文学 / 经典小说, 6:文学 / 短篇小说, 9:小说 / 悬疑]
GET /api/books?category=文学&keyword=Java
→ 200 total=2 [3:计算机 / Java, 4:计算机 / 程序设计]                        ← 分类被忽略

GET /api/books/admin（无 token）        → 200，返回 11 条
POST /api/books（无 token）             → 401
POST /api/books（顾客 token）           → 403
POST /api/books（管理员，含 description）→ 201，Location=None，
                                          description="暂无简介"
POST /api/books（同 ISBN 再来一次）      → 201（应为 409）
POST /api/books（仅 title/author）       → 201，isbn=null, tag="图书",
                                          price=0, stock=100
PUT  /api/books/{id}（仅 title/author/tag）→ 200，price=0, cover="", isbn=null,
                                          stock 保留 9

PATCH /api/books/{id}/stock {"stock":42}   → 200
PATCH ... {"stock":-5}                     → 400 {"message":"参数错误","details":{...}}
PATCH ... {"stock":"abc"}                  → 400 Spring 默认体（无 message）
PATCH /api/books/99999/stock               → 404
PATCH（无 token）→ 401；PATCH（顾客 token）→ 403

GET /api/books/99999 → 404 {"message":"Book not found with id: 99999"}
GET /api/books/abc   → 400 Spring 默认体
GET /api/books/1     → 200 完整对象
GET /api/books?slow=true → 200 耗时 310ms，thread="tomcat-handler-161"

DB：book 表 11 行；id 13/14 的 title HEX = 3F3F3F3F（"????"），
    ISBN 同为 9787111000000；isbn 列无唯一索引（仅 PRIMARY KEY）
测试：mvn test -Dtest=BookServiceImplTest → 4/4 通过，
      但只覆盖 getAllBooks（无调用方）与 getBookById；分页/新增/库存 0 覆盖
```

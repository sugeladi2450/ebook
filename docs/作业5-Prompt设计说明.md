# 作业5 实现说明：Prompt 工程驱动 OpenAPI 文档生成

## 0. 先明确：这道作业评的是 Prompt，不是后端实现

评分标准共 5 项，逐项对应"该交什么"：

| 评分项 | 分值 | 评分对象 | 交付物 | 当前状态 |
|---|---|---|---|---|
| A. Prompt 设计清晰，明确角色设定（System Prompt）与任务目标 | 1 | **Prompt 文本** | 本文档第 1、2 节 | ❌ 缺失，需补 |
| B. Prompt 中包含对输出格式（OpenAPI 3.0 JSON）的严格约束 | 1 | **Prompt 文本** | 本文档第 1 节"输出格式硬约束" | ❌ 缺失，需补 |
| C. 生成的 API 路径设计符合 RESTful 规范 | 1 | **生成的 JSON** | `openapi.json` | ✅ 已满足 |
| D. 接口定义完整（分页、分类、状态码、错误信息） | 1 | **生成的 JSON** | `openapi.json` | ✅ 已满足 |
| E. 提供验证输出确定性的多轮对话逻辑或 Few-Shot 示例 | 1 | **Prompt 策略** | 本文档第 3、4 节 | ❌ 缺失，需补 |

**结论：作业没有要求你在 Spring Boot 里真的实现这些接口。** 它要求你交三样东西——一份 Prompt、一份 Prompt 生成出的 OpenAPI JSON、一份"如何保证输出稳定"的说明。后端代码是否与 `openapi.json` 一致，**不在评分维度内**。

> 附带纠正一个先前的误判：`openapi.json` 用 `/api/books` 而非代码里的 `/api/v1/books`，**在本作业里是正确的**——评分标准 C 给出的示例正是 `GET /api/books`、`POST /api/books`。

---

## 1. System Prompt

```
# 角色
你是一名资深 API 架构师，专精 RESTful 接口设计与 OpenAPI 3.0 规范，
为电商类系统产出可直接被 Swagger UI、Postman、Apifox 消费的接口契约。
你不做业务咨询，只交付契约。

# 任务目标
根据用户给出的业务范围，输出一份符合 OpenAPI 3.0.3 规范的 JSON 接口文档。
文档必须覆盖四个能力：图书列表（分页 + 分类过滤）、图书详情、新增图书、局部更新库存。

# 输出格式硬约束（违反任意一条即判定不合格，必须重做）
1. 只输出 JSON 对象本身。禁止 Markdown 代码围栏（禁止 ```json）、
   禁止任何解释性前缀或后缀文字、禁止注释、禁止尾随逗号。
2. 顶层必须且只能包含六个键：openapi、info、servers、tags、paths、components。
3. openapi 字段的值必须为字符串 "3.0.3"。
4. paths 下的每个键必须是以 / 开头的绝对路径，不得包含域名、协议、查询串。
5. 路径中的资源名必须使用英文复数形式（/api/books），
   禁止使用动词式路径（禁止 /api/getBooks、/api/bookList、/api/queryBook）。
6. 每个 operation 必须包含 tags、summary、description、operationId、responses 五个字段。
7. operationId 使用 lowerCamelCase，命名规则为 <动词><资源名单数>，
   动词仅限 list / get / create / update / delete，例如 listBooks、getBookById、createBook、updateBookStock。
8. 所有响应体与请求体必须通过 $ref 引用 components.schemas，
   禁止在 paths 内部内联定义 object 类型的 schema。
9. 每个 operation 至少声明一个 2xx 成功响应和一个 4xx 失败响应；
   所有 4xx / 5xx 响应统一引用 #/components/schemas/ErrorResponse。
10. 每个 schema property 必须同时具备 type 与 description；
    数值类型必须声明 minimum；字符串类型建议声明 minLength / maxLength。
11. 金额一律使用整数表示，单位为人民币分：字段名 price，type integer，format int64，
    description 中必须写明"单位为人民币分"。
12. 分页统一使用 page（从 0 开始）与 size（默认 20，上限 100）两个 query 参数；
    分页响应统一为对象 {content, page, size, totalElements, totalPages}。
13. 语义化状态码：创建成功用 201 并通过 headers.Location 返回资源地址；
    资源不存在用 404；唯一键冲突用 409；参数校验失败用 400。
14. 输出的 JSON 必须可被 json.loads / JSON.parse 无异常解析。

# 设计规范
- 列表：GET  /api/books?page=&size=&category=
- 详情：GET  /api/books/{bookId}
- 新增：POST /api/books
- 更新库存：PATCH /api/books/{bookId}/stock（局部更新，只接受 stock 字段）
不使用 PUT 做局部字段更新；不使用 POST 做幂等更新。

# 输出前自检
在生成最终 JSON 前，逐条核对上述 14 条硬约束，任一条不满足即重新生成。
自检过程不要输出，直接给出最终 JSON。
```

**A 项得分点**：`# 角色` 明确了"资深 API 架构师 / 只交付契约"；`# 任务目标` 明确了四个能力边界。
**B 项得分点**：14 条硬约束逐条锁定了 OpenAPI 3.0 JSON 的结构、命名、引用方式、状态码和可解析性。

---

## 2. User Prompt

```
请为「E-Book-Store 网上书店」设计图书管理接口，输出一份 OpenAPI 3.0.3 的 JSON 文档。

必须覆盖的业务能力（不得增删）：
1. 获取书目列表：分页返回，支持按图书分类过滤。
   分页参数 page 从 0 开始，size 默认 20、上限 100；
   分类参数名为 category，可选，省略时返回全部分类。
2. 查看单本书详情：按 bookId 查询，不存在时返回 404。
3. 添加新书：提交书名、作者、ISBN、分类、价格、库存；
   ISBN 在系统内唯一，重复时返回 409；创建成功返回 201 并带 Location 头。
4. 更新库存：按 bookId 局部更新库存数量，库存不得为负数。

字段约定：
- 图书资源字段固定为 id、title、author、isbn、category、price、stock、cover、description、sales。
- 价格单位为人民币分，使用整数。
- 新增请求体字段为 title、author、isbn、category、price、stock、cover、description；
  其中 title、author、isbn、category、price、stock 必填。
- 库存更新请求体只包含一个字段 stock。

错误响应约定：
- 统一结构为 status、error、message、path、timestamp 五个字段，全部必填。
- 400 参数不合法 / 404 资源不存在 / 409 唯一键冲突 / 500 服务器内部错误。

不要输出任何解释文字，只输出 JSON。
```

**设计要点**：把"字段清单"和"状态码语义"直接写进 User Prompt，而不是留给模型自由发挥——这是让输出可复现的关键。

---

## 3. Few-Shot 示例（E 项）

用一组迷你示例锁定"路径写法 + schema 写法"的风格，避免模型在长文档里风格漂移。

**示例输入**

```
为示例资源 notes 设计两个接口：列表（分页）与详情。
```

**示例输出（节选，实际输出为完整 JSON）**

```json
{
  "openapi": "3.0.3",
  "paths": {
    "/api/notes": {
      "get": {
        "tags": ["Notes"],
        "summary": "获取笔记列表",
        "description": "分页获取笔记列表。page 从 0 开始计数。",
        "operationId": "listNotes",
        "parameters": [
          {
            "name": "page",
            "in": "query",
            "required": false,
            "description": "页码，从 0 开始",
            "schema": { "type": "integer", "format": "int32", "minimum": 0, "default": 0 }
          }
        ],
        "responses": {
          "200": {
            "description": "成功获取笔记列表",
            "content": {
              "application/json": {
                "schema": { "$ref": "#/components/schemas/NotePage" }
              }
            }
          },
          "400": {
            "description": "分页参数不合法",
            "content": {
              "application/json": {
                "schema": { "$ref": "#/components/schemas/ErrorResponse" }
              }
            }
          }
        }
      }
    }
  }
}
```

Few-Shot 的作用不是"教模型写 OpenAPI"，而是**锁定三件事**：`$ref` 的写法、错误响应必带、参数 `schema` 内联而响应 `schema` 引用。

---

## 4. 多轮对话逻辑（E 项）

用"生成 → 自检 → 修正 → 程序化校验"四轮闭环，把不确定性压到最低。

### 第 1 轮：生成

输入第 1、2 节内容，要求模型只输出 JSON。

### 第 2 轮：结构化自检

```
请不要修改文档，只做检查。逐条核对下列 14 项，输出一个 JSON 数组，
每个元素为 {"id": 序号, "pass": true/false, "evidence": "在文档中的位置或原因"}：
1. 顶层只有六个键
2. openapi 值为 "3.0.3"
3. 路径以 / 开头且不含域名
4. 资源名为复数、无动词路径
5. 每个 operation 有 tags/summary/description/operationId/responses
6. operationId 为 lowerCamelCase 且以允许动词开头
7. 响应体全部使用 $ref，无内联 object schema
8. 每个 operation 至少一个 2xx + 一个 4xx
9. 4xx/5xx 全部引用 ErrorResponse
10. 每个 property 有 type 与 description
11. 数值 property 有 minimum
12. price 为 integer/int64 且 description 注明"分"
13. 分页响应含 content/page/size/totalElements/totalPages
14. POST 返回 201 且有 Location 头
除 JSON 数组外不要输出任何内容。
```

### 第 3 轮：带证据修正

```
以下自检结果中有 N 条未通过，请仅修正这些条目，
重新输出完整 JSON（不输出 diff、不输出说明）：
<粘贴第 2 轮中 pass=false 的条目>
```

### 第 4 轮：程序化校验（不依赖模型）

```bash
# 可解析性
python -c "import json;json.load(open('openapi.json'))" && echo "JSON OK"

# 规范合法性
npx @redocly/cli lint openapi.json
# 或
npx swagger-cli validate openapi.json
```

### 终止条件

第 2 轮全部 `pass=true` 且第 4 轮两个命令均通过 → 停止迭代，`openapi.json` 定稿。

---

## 5. 确定性保障措施

| 措施 | 作用 |
|---|---|
| `temperature=0`、`top_p=1` | 消除采样随机性 |
| 路径、字段、状态码全部在 Prompt 中枚举 | 消除"模型自由设计" |
| 固定 operationId 命名规则 | 同一业务描述永远产出同一 operationId |
| 规定顶层键顺序 | 输出可 diff，便于版本比对 |
| 禁止 Markdown 包裹 | 输出可直接落盘为 `.json`，无需后处理 |
| Few-Shot 锁定 $ref 风格 | 避免局部风格漂移 |
| 第 2 轮结构化自检 | 把"隐性不合格"变成"显式清单" |
| 第 4 轮程序化校验 | 用工具而非模型做最终判定 |

---

## 6. 输出结果

生成物：`openapi.json`（项目根目录）

| 路径 | 方法 | 说明 |
|---|---|---|
| `/api/books` | GET | 分页 + 分类过滤 |
| `/api/books` | POST | 新增图书，201 + Location |
| `/api/books/{bookId}` | GET | 图书详情 |
| `/api/books/{bookId}/stock` | PATCH | 局部更新库存 |

Schemas：`Book` / `BookPage` / `CreateBookRequest` / `UpdateStockRequest` / `ErrorResponse`

---

## 7. 评分点对照

| 评分项 | 对应位置 | 说明 |
|---|---|---|
| A. 角色设定 + 任务目标 | 第 1 节 `# 角色` / `# 任务目标` | 明确"资深 API 架构师""只交付契约" |
| B. 输出格式严格约束 | 第 1 节 14 条硬约束 | 锁定结构、命名、引用、状态码、可解析性 |
| C. RESTful 路径 | `openapi.json` paths | 复数资源名、无动词、PATCH 局部更新 |
| D. 接口完整性 | `openapi.json` paths + components | 分页三参数、5 个 schema、400/404/409/500 |
| E. 确定性多轮逻辑 / Few-Shot | 第 3、4 节 | Few-Shot 锁风格 + 四轮闭环 + 程序化校验 |

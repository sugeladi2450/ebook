# 电子书店（Ebook Bookstore）

一个基于 React 和 Spring Boot 开发的前后端分离网上书店项目。系统覆盖图书浏览与检索、用户注册登录、购物车、收货地址、订单结算、个人资料、消费统计，以及面向管理员的图书、用户、订单和销售统计管理功能。

## 功能概览

### 普通用户

- 注册，并使用用户名、邮箱或手机号登录
- 浏览、搜索图书并查看图书详情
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

## 技术栈

| 层级 | 技术 |
| --- | --- |
| 前端 | React 19、React Router 7、Ant Design 6、Vite 7 |
| 后端 | Java 21、Spring Boot 3.2、Spring Web、Spring Data JPA、Bean Validation |
| 数据库 | MySQL |
| 构建与测试 | npm、Maven Wrapper、JUnit 5、Mockito |

后端密码使用 PBKDF2 哈希后存储；修改密码时，浏览器会先使用后端提供的 RSA 公钥加密密码内容，再提交给后端处理。

## 项目结构

```text
ebook/
├── bookstore-frontend/        # React 前端
│   ├── src/
│   │   ├── components/        # 页面组件
│   │   ├── pages/             # 业务页面
│   │   ├── router/            # 路由及数据加载器
│   │   ├── services/          # 后端接口调用
│   │   └── styles/            # 页面样式
│   └── vite.config.js
├── bookstore-backend/         # Spring Boot 后端
│   ├── src/main/java/         # Controller、Service、Repository、Entity 等
│   ├── src/main/resources/
│   │   ├── application.yml    # 服务及数据库配置
│   │   ├── knowledge/         # 退换货与会员政策 RAG 文档
│   │   └── db/init.sql        # 数据库结构和演示数据
│   └── src/test/              # 后端单元测试
├── docs/                      # 作业实现与运行说明
├── scripts/dev.mjs            # 前后端联合启动脚本
└── package.json               # 工作区统一命令
```

## 环境要求

请先安装以下软件：

- JDK 21 或更高版本
- MySQL 8.x（或兼容版本）
- Node.js 20.19+ 或 22.12+
- npm

项目自带 Maven Wrapper，无需单独安装 Maven。

## 快速开始

### 1. 获取项目

```bash
git clone <repository-url>
cd ebook
```

如果项目已经位于本地，直接进入项目根目录即可。

### 2. 准备数据库

启动 MySQL，并确认存在可用的 MySQL 用户。后端默认连接配置如下：

```text
地址：localhost:3306
数据库：bookstore
用户名：root
密码：123456
```

需要导入演示图书和管理员数据时，请执行：

```bash
mysql -u root -p < bookstore-backend/src/main/resources/db/init.sql
```

也可以通过 MySQL Workbench、Navicat 等工具运行以下文件：

```text
bookstore-backend/src/main/resources/db/init.sql
```

> **注意：** `init.sql` 开头包含 `DROP DATABASE IF EXISTS bookstore`，执行后会删除并重建现有的 `bookstore` 数据库。请勿对包含重要数据的数据库直接运行此脚本，必要时应先备份。

如果不需要演示数据，也可以只创建空数据库：

```sql
CREATE DATABASE bookstore
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
```

应用启动后，JPA 会根据实体自动补充或更新数据表结构。

### 3. 配置数据库连接

默认配置位于 `bookstore-backend/src/main/resources/application.yml`。如果本机用户名或密码不同，推荐使用环境变量覆盖配置，避免直接修改并提交本地密码。

PowerShell 示例：

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:mysql://localhost:3306/bookstore?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
$env:SPRING_DATASOURCE_USERNAME = "root"
$env:SPRING_DATASOURCE_PASSWORD = "你的数据库密码"
```

可用的后端环境变量：

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | 后端服务端口 |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://localhost:3306/bookstore...` | MySQL 连接地址 |
| `SPRING_DATASOURCE_USERNAME` | `root` | MySQL 用户名 |
| `SPRING_DATASOURCE_PASSWORD` | `123456` | MySQL 密码 |

### 4. 安装前端依赖

在项目根目录执行：

```bash
npm run frontend:install
```

也可以进入前端目录安装：

```bash
cd bookstore-frontend
npm install
```

### 5. 启动项目

#### 方式一：一键启动前后端（推荐）

回到项目根目录执行：

```bash
npm run dev
```

该命令会同时启动 Spring Boot 后端和 Vite 前端。按 `Ctrl+C` 可以停止两个服务。

#### 方式二：分别启动

终端一启动后端：

```powershell
cd bookstore-backend
.\mvnw.cmd spring-boot:run
```

macOS 或 Linux 使用：

```bash
cd bookstore-backend
./mvnw spring-boot:run
```

终端二启动前端：

```bash
cd bookstore-frontend
npm run dev
```

启动成功后访问：

- 前端页面：<http://localhost:5173>
- 后端服务：<http://localhost:8080>
- API 根路径：`http://localhost:8080/api`

如果 5173 端口已被占用，Vite 会自动尝试其他端口，请以终端显示的地址为准。

## 前端接口地址配置

前端默认请求 `http://localhost:8080`。部署到其他环境时，可以在启动或构建前配置：

```powershell
$env:VITE_API_BASE_URL = "http://你的后端地址:端口"
npm run frontend:build
```

也可以在 `bookstore-frontend` 目录创建 `.env.local`：

```dotenv
VITE_API_BASE_URL=http://localhost:8080
```

## 常用命令

以下命令均在项目根目录执行：

| 命令 | 说明 |
| --- | --- |
| `npm run dev` | 同时启动前端和后端 |
| `npm run frontend:dev` | 仅启动前端开发服务器 |
| `npm run backend:dev` | 仅启动后端（Windows） |
| `npm run frontend:build` | 构建前端生产资源 |
| `npm run backend:build` | 编译后端并跳过测试 |
| `npm run backend:test` | 运行后端测试 |
| `npm run build` | 依次编译后端和构建前端 |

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

## 构建与测试

### 运行后端测试

```bash
npm run backend:test
```

### 构建完整项目

```bash
npm run build
```

前端构建结果位于 `bookstore-frontend/dist`，后端编译结果位于 `bookstore-backend/target`。

### 预览前端生产构建

```bash
npm run frontend:preview
```

## 常见问题

### 后端启动时报数据库连接失败

请检查：

1. MySQL 服务是否已经启动；
2. `bookstore` 数据库是否已经创建；
3. 用户名和密码是否与后端配置一致；
4. MySQL 是否监听在 `localhost:3306`；
5. 当前数据库用户是否具有建表和读写权限。

### 前端页面提示请求失败

请确认后端已经在 8080 端口启动，并检查 `VITE_API_BASE_URL` 是否指向正确地址。如果修改了该环境变量，需要重新启动 Vite 开发服务器。

### 8080 或 5173 端口被占用

后端端口可以通过 `SERVER_PORT` 修改。前端开发服务器通常会自动选择下一个可用端口，并在终端中显示实际访问地址。

### 数据库中没有演示图书

JPA 可以创建表结构，但不会自动插入 `init.sql` 中的演示数据。请手动运行初始化脚本；运行前注意备份已有的 `bookstore` 数据库。

## 开发说明

- 金额在数据库和接口中以整数保存，界面展示时再转换为货币格式，避免浮点数计算误差。
- 前端开发服务器已为 `/api` 和 `/images` 配置到 `localhost:8080` 的代理。
- 后端允许来自本机和局域网常用开发地址的跨域请求。
- 当前登录用户信息保存在浏览器本地存储中。用于生产环境前，建议进一步完善服务端身份认证、接口授权和会话失效机制。

## License

本项目暂未声明开源许可证。如需公开发布或用于商业用途，请先补充许可证并确认相关图片、图书封面和演示数据的使用授权。

## 应用系统体系架构作业5至8

Kafka 异步订单与 SSE、Seata AT 跨库事务、Redis 缓存保护、Spring Cloud Gateway 限流和 MySQL 十万条索引实验已实现。启动、评分项对应、验证脚本与实测截图见 [作业5至8说明](docs/coursework/README.md)。使用 `npm run coursework:start` 启动作业环境，`npm run coursework:verify` 验证。暂未打包。

# 图书管理系统

基于 Web 的图书管理系统，覆盖完整流通生命周期：编目 → 借阅 → 归还 → 库存，并为读者、图书管理员和管理员提供基于角色的访问控制。

**技术栈：** Java 17 · Spring Boot 3 · MySQL 8 · Vue 3 + Vite · Element Plus · ECharts

**当前状态：** 路线图阶段 0–5 已完成——API、面向馆员与读者的 Vue 界面，以及测试/质量基线均已实现。下一阶段为阶段 6（生产环境就绪）。交付说明与验证结果见 [`docs/PROGRESS.md`](docs/PROGRESS.md)。

## 仓库结构

```
.
├── backend/                          # Spring Boot REST API（Maven）
│   ├── src/main/java/com/library/
│   │   ├── common/                   # ApiResponse、分页、错误处理、排序
│   │   ├── config/                   # 安全/CORS、OpenAPI、LibraryProperties
│   │   ├── controller/               # REST 端点
│   │   ├── dto/                      # 按领域划分的请求/响应 DTO
│   │   ├── entity/                   # JPA 实体与枚举
│   │   ├── repository/               # Spring Data JPA 仓库
│   │   ├── scheduler/                # OverdueJob（02:00 扫描）
│   │   ├── security/                 # JWT 过滤器/服务、处理器、principal
│   │   └── service/                  # Service 接口 + impl/ 实现
│   ├── src/main/resources/           # application*.yml、Flyway db/migration、
│   │                                 # db/dev 下仅开发环境使用的种子迁移
│   └── src/test/java/com/library/    # common/、controller/、security/、service/ 单元测试；
│                                     # integration/ MySQL 场景测试
├── frontend/                         # Vue 3 单页应用（Vite、Vitest）
│   ├── scripts/                      # smoke-e2e.mjs 浏览器冒烟测试
│   ├── public/                       # 原样提供的静态资源
│   ├── vitest.config.js              # Vitest + jsdom 配置
│   └── src/
│       ├── api/                      # 按资源划分的 Axios 模块
│       ├── assets/                   # 全局样式
│       ├── components/               # book/、borrow/、common/、reader/ 组件
│       ├── i18n/                     # vue-i18n 配置及 en / zh-CN 语言包
│       ├── layouts/                  # MainLayout.vue
│       ├── router/                   # 路由 + 角色守卫
│       ├── stores/                   # Pinia 用户 store
│       ├── test/                     # Vitest 配置与挂载辅助工具
│       ├── utils/                    # 请求、认证、错误、格式化、查询参数
│       └── views/                    # auth/、books/、circulation/、fines/、
│                                     # portal/（读者页面）、readers/、reports/、
│                                     # NotFoundView.vue
├── docs/
│   ├── API.md                        # REST 契约：路径、角色、负载、错误码
│   ├── DB_SCHEMA.sql                 # MySQL 8 DDL + 种子数据 + 参考查询
│   ├── PROGRESS.md                   # 阶段状态与交付/验证日志
│   ├── ROADMAP.md                    # 历史 v1 技术栈与里程碑
│   └── ROADMAP_V2.md                 # 后续规划（阶段 5–12）
├── docker-compose.yml                # MySQL 8 服务（后端/前端将在阶段 6 加入）
├── .env.example                      # 环境变量模板——复制为 .env
└── README.md
```

`docs/` 是事实来源：任何功能变更都应同步更新 `API.md` 和 `DB_SCHEMA.sql`。

## 环境要求

| 工具 | 版本 |
| --- | --- |
| JDK | 17（LTS） |
| Maven | 3.9+——或使用项目自带的 `backend/mvnw` |
| Node.js | 20+（npm 10+） |
| MySQL | 8.0+——本地安装或 Docker |
| Docker | 可选，用于 `docker compose` |

## 快速开始

### 1. 数据库

方式 A——Docker：

```bash
cp .env.example .env
docker compose up -d mysql
```

容器首次启动时会执行 `docs/DB_SCHEMA.sql`（建表 + 种子数据）。

方式 B——本地 MySQL 8：手动创建数据库并执行脚本：

```bash
mysql -u root -p < docs/DB_SCHEMA.sql
```

`docs/DB_SCHEMA.sql` 中的种子密码是**占位值**；仅开发环境加载的 Flyway 迁移 `backend/src/main/resources/db/dev/V2__real_seed_passwords.sql` 会将其替换为可用的 BCrypt 哈希，对应开发密码 `ChangeMe123!`（账号：`admin`、`librarian01`、`reader2026`）。该迁移仅在 `dev` 配置下加载；`test` 和 `prod` 只执行 `classpath:db/migration`，绝不会应用已公开的开发密码哈希。

### 2. 后端

```bash
cd backend
./mvnw spring-boot:run                 # 默认使用 dev 配置
```

Flyway 会在启动时运行。针对已初始化过种子数据的数据库结构，它会创建基线记录（`V1`）而不重复执行脚本；针对空数据库，则会执行 `V1__baseline_schema.sql`（建表 + 种子数据）。

- API 基础地址：`http://localhost:8081/api/v1`
- 健康检查：`http://localhost:8081/actuator/health`
- OpenAPI 文档：`http://localhost:8081/swagger-ui.html`

环境变量覆盖（见 `.env.example`）：`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`JWT_SECRET`、`SERVER_PORT`。开发端口默认为 `8081`，以避免与其他本地服务冲突。

### 3. 前端

```bash
cd frontend
npm install
npm run dev                            # http://localhost:5173（5173 被占用时为 5174）
```

开发环境下 Vite 会将 `/api` 代理到 `http://localhost:8081`。后端 dev 配置允许来自 `5173` 和 `5174` 的跨域请求；如使用其他端口或主机，可通过 `FRONTEND_ORIGIN` 覆盖。

页面：

- **馆员端：** 仪表盘（KPI 与 ECharts 报表）、图书编目、图书详情、流通服务台（借书/还书/续借）、逾期借阅、读者管理、罚款管理。
- **读者端：** 图书目录、我的借阅、我的罚款、个人资料。
- **公共页面：** 登录与读者自助注册。

使用 `admin` / `librarian01` / `reader2026` 登录，密码为 `ChangeMe123!`。

## 构建

```bash
cd backend && ./mvnw clean package     # 生成 target/library-backend-0.1.0.jar
cd frontend && npm run build           # 生成 dist/
```

## 测试

后端（Maven；Java 17）：

```bash
cd backend
./mvnw test                            # 单元测试 + MockMvc 安全矩阵（surefire）
./mvnw verify                          # 额外运行集成测试（failsafe）+ JaCoCo 覆盖率门槛
```

- 单元测试使用 Mockito，覆盖所有 service、安全辅助类、排序解析器和错误处理器。`SecurityMatrixTest` 通过真实过滤器链验证所有已文档化端点 × 角色（匿名、READER、LIBRARIAN、ADMIN）。
- 集成测试（`*IT`）针对 MySQL 8 运行。默认会启动 Testcontainers 的 `mysql:8.0.45` 容器（需要 Docker）。如需改用已有 MySQL 8 服务器，请将 `TEST_DB_URL` 指向一个允许重置的 schema，例如：

  ```bash
  TEST_DB_URL='jdbc:mysql://127.0.0.1:3308/library_test?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false' \
  TEST_DB_USERNAME=library TEST_DB_PASSWORD=... ./mvnw verify
  ```

  集成测试基类会在每次运行时清空并重新迁移目标 schema，并在每个测试前重置可变表。
- JaCoCo 在 `verify` 阶段强制要求 `com.library.service.**` 行覆盖率 ≥ 70%；报告输出到 `target/site/jacoco/index.html`。

前端（Node 20+）：

```bash
cd frontend
npm test                               # Vitest：工具函数、store、路由、表单、表格
npm run lint                           # ESLint
npm run build                          # 生产构建
```

浏览器冒烟测试（需后端与开发服务器正在运行）：

```bash
cd frontend
npm run smoke                          # 默认访问 http://localhost:5174
```

该测试通过 `playwright-core` 驱动本机已安装的 Chrome/Chromium/Edge（可通过 `E2E_BASE_URL`、`E2E_BROWSER_PATH` 和 `E2E_SCREENSHOT_DIR` 覆盖默认值），覆盖完整流程：切换 zh-CN 语言、读者注册/个人资料/退出登录、馆员登录/仪表盘、图书目录搜索、分类与图书增删改查、借书/续借/还书、逾期与罚款页面、管理员编辑/禁用读者、管理员清理数据，以及读者门户。测试会等待 API 响应，并在运行前后清理冒烟测试创建的图书/分类/借阅记录，同时忽略 `frontend/e2e-failure.png`（仅在失败时生成）。由于读者目前尚不支持删除，自助注册的冒烟测试读者账号会在结束时被禁用。

## 约定

- 基础路径 `/api/v1`；所有响应格式为 `{"code":0,"message":"OK","data":...}`。
- 分页从 1 开始；响应字段：`content/page/size/totalElements/totalPages`。
- 数据库列使用 `snake_case`，JSON 使用 `camelCase`；时间戳采用 `Asia/Shanghai` 时区的 ISO-8601 格式。
- 分支策略：`main` / `develop` / `feature/*`；提交信息遵循 Conventional Commits。

## 文档

- [API 参考](docs/API.md)
- [数据库结构](docs/DB_SCHEMA.sql)
- [进度日志](docs/PROGRESS.md)
- [路线图](docs/ROADMAP.md)

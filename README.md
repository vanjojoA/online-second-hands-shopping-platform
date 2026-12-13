# 校园二手交易平台后端 (Campus Second-hand Trading Platform)

基于 Spring Boot 4 开发的前后端分离校园二手交易系统，支持商品发布、多条件搜索、实时私信、举报审核等完整闭环。

## 🛠 技术栈
- **核心框架**：Java 17, Spring Boot 4
- **数据存储**：MySQL 8.0, Redis (缓存与限流)
- **持久层**：MyBatis-Plus
- **安全鉴权**：Spring Security (BCrypt), JWT
- **实时通讯**：WebSocket (STOMP)
- **部署**：Docker, 阿里云轻量应用服务器

## ✨ 核心功能
1. **用户模块**：学号注册、加密登录、JWT 鉴权、个人资料修改。
2. **商品模块**：多图上传、动态多条件搜索（关键字/价格区间/分类）、商品详情聚合展示。
3. **私信模块**：WebSocket 实时推送，离线消息 MySQL 持久化，历史记录拉取。
4. **平台治理**：用户举报、管理员审核商品、违规商品强制下架并发送系统通知。

## 🚀 本地运行指南
1. 克隆项目：`git clone https://github.com/...`
2. 修改 `application.properties` 中的数据库和 Redis 配置。
3. 打包：`mvn clean package`
4. 运行 Jar 包：`java -jar target/secondhand-platform-0.0.1-SNAPSHOT.jar`

## 📦 部署
已全面采用 Docker 容器化部署，配置 `Dockerfile`，支持一键构建镜像与运行。

## 商品筛选升级（已有 MySQL 库）

- 在运行后端前通过环境变量设置 `DB_PASSWORD` 和 `REDIS_PASSWORD`，不要将数据库密码写入配置文件或提交到 Git。此前提交过的数据库/Redis 凭据应先轮换。
- 部署前备份目标库，检查 `SHOW CREATE TABLE product`。V2 面向已有 `product` 表且尚无 `category_id`、`condition_level`、`original_price`、`trade_location` 和 `idx_product_browse` 的库。若已有同名字段或 Flyway 历史，先核对迁移记录和表结构。此脚本不创建项目基础表。
- 显式配置目标数据源和 Redis，使用环境变量注入账号密码。首次升级在受控环境设置 `PRODUCT_MIGRATE=true` 启动新版后端。Flyway 将未纳管的非空库标记为 V1，再执行 `src/main/resources/db/migration/V2__product_discovery.sql`。需要建迁移历史表、修改商品表及创建索引的权限。不要同时手动执行 SQL。
- 确认 `flyway_schema_history` 中版本 2 成功后，可以移除该开关（默认关闭）。新版后端依赖新增列，未迁移时商品查询会失败。先验证后端，再发布前端。如需回退应用，保留可空新列并恢复旧应用，避免删除已填写的数据。
- `GET /api/product/list` 支持 `keyword`、`categoryId`、`conditionLevel`、`tradeLocation`、`minPrice`、`maxPrice`、`sort`、`page`、`size`。排序可选 `latest`、`priceAsc`、`priceDesc`。分类和成色 ID 见 `agent-frontend/src/utils/catalog.js`。
- 测试可执行 `./mvnw -Dtest=ProductDiscoveryTest test`。集成用例仅在指定 `CATALOG_TEST_PORT` 时运行，要求本地一次性空库 `catalog_test` 和同名专用账号，通过 `CATALOG_TEST_PASSWORD` 注入密码。每次测试使用新的空库。

# 本地开发

在仓库根目录运行。支持 Linux Bash 与 Windows Git Bash（Docker Desktop Linux 容器）。准备 Docker Compose v2、OpenSSL、curl。首次构建需联网下载依赖。开发库只监听 127.0.0.1:55432，网页入口为 https://127.0.0.1:8443。

## Docker 启动

```bash
bash scripts/dev.sh up
```

脚本在容器内执行 Maven 打包和 npm ci、类型检查与构建，再启动 PostgreSQL 17、Java 21 和 Nginx。开发证书仅适用于本机，初次访问需在浏览器核实本地自签证书。用 `bash scripts/dev.sh down` 停止服务并保留数据库卷。重建前先停服务，避免替换运行中挂载的产物。

## IDE 热更新

安装 JDK 21、Maven 3.9、Node 22.12+（22 系列）。先停止 Compose 中的 API 和网页，再运行以下命令。

```bash
bash scripts/dev.sh db
bash scripts/dev.sh api
```

另一个终端执行 `cd frontend && npm ci && npm run dev`，访问 https://127.0.0.1:5173。也可从 IDE 启动 Application，指定 local 配置和 .local/dev.env 中的环境变量。Vite 代理 /api，浏览器不直接访问 8080。

## 检查与联调

```bash
mvn -B -f backend/pom.xml verify
(cd frontend && npm ci && npm test && npm run build && npx playwright install chromium)
bash scripts/dev.sh serve
npm --prefix frontend run e2e
bash scripts/dev.sh down
```

serve 复用上一步构建的文件。后端测试经 Testcontainers 创建独立数据库，JaCoCo 报告位于 backend/target/site/jacoco/index.html。浏览器测试默认连接本地 Compose，使用 IDE 时设置 BASE_URL=https://127.0.0.1:5173。仅对自己启动的测试环境执行会写数据的测试。

首次启动会在 .local 下生成数据库密码与证书，不得提交。保留数据库卷时请保留 dev.env。查看服务日志使用 `docker compose --env-file .local/dev.env logs`。local 禁用 Flyway，正式迁移由数据库负责人维护，正式环境不得复用开发库或密钥。

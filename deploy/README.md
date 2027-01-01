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
set -a; source .local/dev.env; set +a
npm --prefix frontend run e2e
bash scripts/dev.sh down
```

serve 复用上一步构建的文件。后端测试经 Testcontainers 创建独立数据库，JaCoCo 报告位于 backend/target/site/jacoco/index.html。浏览器测试默认连接本地 Compose，使用 IDE 时设置 BASE_URL=https://127.0.0.1:5173。仅对自己启动的测试环境执行会写数据的测试。

首次启动会在 .local 下生成数据库密码与证书，不得提交。保留数据库卷时请保留 dev.env。查看服务日志使用 `docker compose --env-file .local/dev.env logs`。local 禁用 Flyway，正式迁移由数据库负责人维护，正式环境不得复用开发库或密钥。

## M1-01 联调

启动后访问首页进入登录。仅 local 配置允许以下合成身份，它们共用本机首次启动随机生成的 DEV_PASSWORD。请从本地 .local/dev.env 读取，不要在聊天、截图、提交或 Issue 中粘贴口令。口令验证使用进程内 BCrypt 摘要，数据库不保存开发口令。

| 账号 | 初始角色 | 页面 |
| --- | --- | --- |
| dev-student | R2 | 我的账户 |
| dev-staff | R3 | 我的账户；本点授权映射待暂存模块接入 |
| dev-admin | R4 | 我的账户、角色管理、审计记录 |

开发数据写入独立的 m1_dev schema。重启保留角色及审计，初始化不会重置角色。演示时可用两个浏览器分别登录管理员和普通账号，在角色管理中调整普通账号权限，输入理由并确认。另一个浏览器刷新后应看到最新角色，管理员在审计记录中可查看变更。不能撤销最后一个有效管理员。登录连续五次错误后锁定 15 分钟，30 分钟空闲需重新登录。

执行浏览器测试前，在仓库根目录的 Bash 会话中执行 `set -a; source .local/dev.env; set +a`。测试需要初始角色，测试会授予再撤销 dev-student 的工作人员角色并留下审计。不要对共享环境运行。开发版本只用于本地联调，不作为正式校园认证或获批演示认证。未启用 local 时不加载合成身份，校园认证未接入将拒绝登录。

### 其他模块如何接入

- 前端使用 src/api.ts 的 request 和 src/session.ts 的 useSession，写操作应先由 GET /api/v1/auth/me 初始化会话与 X-CSRF-TOKEN。退出及重新登录后重新获取令牌。令牌过期时重新加载页面，不自动重放业务写入。
- 后端从 Spring Security 的 @AuthenticationPrincipal 取得当前 Principal。接入新路径时在 Security 中显式声明访问规则，额外用服务端对象的属主和授权点位判断范围。不要直接信任请求携带的用户 ID 或点位权限。
- 正式环境仅运行 db/migration 中的 Flyway 脚本。V1 建账户、角色、权限、审计和幂等表，仅初始化 R2～R4 角色。V2 建文件、寻物帖、招领帖、线索、图片关联、索引和公开查询视图。local 在 m1_dev 内执行相同的迁移，额外加载 local/R__accounts.sql 中的合成账户和登录计数。

### 从旧开发库切换

旧版 m1_dev 如果已有夹具表但没有 Flyway 历史，启动会拒绝接管。保留原卷，用不同的 Compose 项目名创建新库。以下命令适用于使用默认项目名的旧环境。

```bash
bash scripts/dev.sh down
export COMPOSE_PROJECT_NAME=campus-lostfound-m103
bash scripts/dev.sh up
```

后续启停同一个开发库时保留该环境变量。不要给旧夹具库自动设置 baseline，也不要对共享库执行清理。

### M1-03 联调与验收

迁移顺序、图片完整性、字段投影和测试范围见 [M1 数据库详细设计](../docs/design/m1-database.md)。

- 发布模块写入帖子后，列表和详情直接查询 public_item 视图。非公开字段只能写到专用列。图片关联写入前须先建目标记录，文件须为对应发布者或线索提交人的 ACTIVE、PUBLIC_IMAGE 文件。已有引用时先按文件接口约定处理冲突，不直接软删。
- GET /api/v1/public/items 支持 type、category、from、to、location、keyword、sort、page、pageSize。时间按遗失或发现时间过滤，含两端。关键词按公开描述字面匹配。默认 updatedAt,desc，可选 time,desc。页码从 1 开始，每页默认 20、最多 100 条。
- GET /api/v1/public/items/{id} 使用列表返回的 UUID。仅寻物帖发布者能取得编辑版本。M1 尚无接收事实，详情返回 NOT_RECEIVED。M2 接入暂存模块时须同步更新详情及列表可见性，过滤已处置物品。
- 在 Docker 运行时执行 `mvn -B -ntp -f backend/pom.xml clean verify`。MigrationTest 使用独立 PostgreSQL 17 验证空库迁移、重复启动、旧库保护及图片一致性。ApplicationTest 验证认证及公开查询权限。

### #92 私有证明材料（API v1.2）

- 按上文执行 `bash scripts/dev.sh init`、`bash scripts/dev.sh up`。密钥随机写入忽略的 `.local/dev.env`。Compose 在内部网络启动 `chrislusf/seaweedfs:4.17`，初始化 `campus-evidence` 私桶，数据卷 `dev-evidence`，不映射 S3 端口。独立启动 API 须配置 `EVIDENCE_ENDPOINT`、`EVIDENCE_BUCKET`、`EVIDENCE_ACCESS_KEY` 和 `EVIDENCE_SECRET_KEY` 指向预建私桶，否则上传返回 503。
- 用已登录 R2/R3/R4 的会话及新 CSRF 令牌提交 `POST /api/v1/files`，multipart 字段为 `purpose=EVIDENCE` 和单个 `file`（合成 PDF/JPEG/PNG，≤10 MiB，校验 MIME 与文件头）。201 取 `data.fileId`。本人带令牌 `DELETE /api/v1/files/{id}`：未引用 204 软删，已引用 409 `FILE_IN_USE`，他人或已删除 404。#94 接管前 `GET /api/v1/files/{id}/content` 固定 404。
- 核验模块在同一 PostgreSQL READ COMMITTED 事务中先核实目标与业务权限，再调用 `identity.EvidenceFiles.attach(ownerId, fileId, claimApplicationId, custodyRecordId, type, description)`，返回 `evidenceId`。属主取自服务端，申请与登记只传一个，禁止直接插引用绕过行锁。`local/R__evidence.sql` 仅为 `m1_dev` 夹具，不创建目标或授权；正式约束待数据库模块接入。`file_object.sha256_hex` 是原始字节的 64 位小写 SHA-256，供 #94/#96 校验。软删不清理原件，保留期及孤儿对象清理另定。
- 验证：Docker 运行时执行 `mvn -f backend/pom.xml -Dtest=EvidenceTest test`。Testcontainers 自建 PostgreSQL 17 和 SeaweedFS，使用随机密钥和端口，不依赖开发库。

## 文件接口联调（#123）

在隔离新库执行 V1、V2、V2.1、V3（寻物维护历史），local 再加载 R__accounts、R__evidence 和 R__evidence_access。不要同时启用旧的 `spring.sql.init` 材料夹具。核验范围表为合成投影。公开图保存在 API 容器的 api-tmp 卷，证明材料经私桶代理访问。重建容器时保留数据库与两类对象卷，勿单独重置其中一项。

由 FileController 统一处理操作 45～47。上传只接受单个用途和单个文件。读取及删除按服务端当前用途分派，公开图走 PostImages，线索图独立检查父帖发布人或工作人员。证明读取保留 [#94 的授权和审计](../docs/m2-evidence-access.md)，含 Range。删除按属主、用途和引用状态加锁复核。联调前核对 #104、#113、#101 的提交与此分支一致。

## M1 拾物登记与公开（#106、#22）

仅在隔离的合成数据环境使用 `local`。该环境将 `posts.found-auto-publish` 设为 `true`，其他环境默认为 `false`。需要演练关闭时，在 API 进程设置 `POSTS_FOUND_AUTO_PUBLISH=false` 后重启；Compose 需将变量传入 api 容器。开关只控制新登记，已有记录保持原状态。正式部署是否开放仍需确认 TBC-11。

1. 使用 R2 在体育馆登记无图的“黑色耳机”，在独有特征中填写“内侧有蓝色标记”。启用时，访客按“黑色耳机”能检索到详情，状态为未确认接收；按独有标记检索不到该条。关闭时，登记成功但访客不可见。
2. 将“蓝色标记”写进公开描述，或在独有特征填模拟完整学号，应返回 422。修正后再提交。不要使用真实个人信息。
3. 选择一张合成照片，再移除，核对文字仍保留。另建一条带图登记，匿名访问详情及文件均应返回 404。勾选图片确认不会令带图帖子公开。M1 暂无图片审核放行入口。

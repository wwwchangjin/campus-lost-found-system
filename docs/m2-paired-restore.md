# M2-05 · 数据库与私有材料成对恢复演练（#96）

对应 #30、AC-12-1/2、NFR-SEC-02/04、M2-T06、HLD-T10，按 [ADR-0001 的恢复标准](design/adr/0001-modular-monolith.md#对象存储选型与恢复验收) 验证现场核验路径。**只有同一份备份中的原引用、原内容、授权约束和审计全部通过，才判为恢复成功。** 数据库还原命令成功或有一条 `SUCCESS` 审计都不充分。

## 非作者复跑

1. 在已合入 #92、#94 的代码上运行 [PairedRestoreTest](../backend/src/test/java/edu/campus/lostfound/identity/PairedRestoreTest.java)。#92 提供上传、`EvidenceFiles.attach` 和上传时的 `sha256_hex`；#94 提供 `local/evidence-access.sql`、授权代理、审计及整对象校验。不能用占位的 404 路由验收。
2. 使用 JDK 21、Maven 3.9、可运行 Linux 容器的本机 Docker，确保 Testcontainers 能取到 `postgres:17-alpine`、`chrislusf/seaweedfs:4.17` 和清理容器。无需启动 Compose、准备本机数据库、提供桶密钥或安装 PostgreSQL 客户端。不要指定共享 Docker 主机或连接任何已有环境。
3. 在仓库根目录执行。第一条 Maven 命令只跑本演练，第二条用于合并后回归。

```powershell
git rev-parse --short HEAD
mvn -B -f backend/pom.xml -Dtest=PairedRestoreTest test
mvn -B -f backend/pom.xml verify
```

4. 查控制台的 `source-96:`、`restore-96:`、`Paired restore verified:` 和 `backend/target/surefire-reports/edu.campus.lostfound.identity.PairedRestoreTest.txt`。专项须为 1 项通过、0 失败、0 错误、0 跳过。向 M2-06 提交日期、复核人、提交号、两端版本、合成摘要、审计条数和测试汇总；失败时附阶段、预期和实际状态码。不要附原始日志、凭据、会话、对象键、库转储或材料。镜像或环境故障也是未完成，不可跳过后计为通过。

## 同一恢复点如何形成

1. **准备源端。** 两个新容器使用随机映射端口和临时 S3 凭据。源端和目标端都由 `TestBucket.create` 在业务前完成两次探针写入、回读及删除，探针不参与备份。源端 `local` 初始化 `m1_dev`。`dev-student` 经登录、CSRF 和 `POST /api/v1/files` 上传一份 32 字节的合成 PDF 签名字节样本（非个人材料），调用 #92 的关联方法绑定现场登记。只为 `dev-staff` 设置本点范围和该登记的 R3 授权。先经代理预览一次，记录原 `fileId`、证据、登记、服务点、存储键、类型、长度、摘要和原审计标识。
2. **在停写期导出。** 关闭唯一源应用及连接池，无其他业务写者。此后在源库容器内执行 `pg_dump -Fc -n m1_dev`，包括账号角色、文件与关联、登记与范围授权、审计、索引和约束。用独立 S3 客户端列桶，要求恰有该键，按原键 GET 备份实际字节，核对 Content-Type、长度、SHA-256，未签名 GET 必须为 403。归档和对象作为同一批仅存于测试进程内存；销毁两个源容器后才创建目标端。
3. **隔离还原。** 在全新 PostgreSQL 中执行 `pg_restore --single-transaction --exit-on-error`，任一工具非零退出即失败。在另一个 SeaweedFS 容器的空私有桶中按原键和类型 PUT 备份字节，再核对清单、内容和匿名拒绝。目标应用关闭 SQL 初始化和 Flyway，不补种账号，不调用上传或关联接口。比较恢复前后的业务引用和文件元数据、已验证的证据到文件外键、原审计记录，再用新会话走真实登录和安全过滤链。

## 恢复后的判据

所有请求都走 `GET /api/v1/files/{原 fileId}/content`。只对目标临时容器注入故障，工作人员跨步骤复用同一登录会话。

| 场景 | 预期响应及审计 |
| --- | --- |
| 原点、原授权预览和下载 | `inline`、`attachment` 各 200，字节等于上传样本，私有且不缓存，不重定向；每次新增一条匹配人员、文件、方式、时间及 `range=false` 的读取审计，旧记录仍在。 |
| 匿名、上传者、未授权管理员，或将登记移出范围、停用登记 | 分别返回 404 `NOT_FOUND`；还原登记状态后继续。 |
| 增加只拒绝新读取审计的 `CHECK ... NOT VALID` | 503 `AUDIT_FAILED`，无新成功记录；移除故障约束。 |
| 删除对象、截短一字节、以等长不同内容替换 | 三次均为 503 `DEPENDENCY_UNAVAILABLE`，不能误返其他材料。每次授权在存储 I/O 前已写审计，不能把它算作交付成功。 |
| 用同批备份字节修复原键，随后删除登记授权 | 先恢复 200，再以同一会话访问得到 404；撤权后不得增加成功读取审计。 |

所有失败响应必须没有材料、对象键、直链、跳转和文件响应头。`EVIDENCE_READ / FILE_OBJECT / SUCCESS` 统计的是**授权读取**：源端 1 条、目标正常读取 3 条、对象故障前授权 3 条，共 7 条，不是 7 次成功下载。任一步失败即停止，容器随测试关闭；排障后从空环境重新运行，不改库中原摘要或引用来迁就异常对象。

## 本地脱敏记录与限制

- 2026-12-27，JDK 21、Maven 3.9.11，基于 #92 的私桶就绪检查和 #94 的授权代理，测试代码提交 `1b9d5a2`。源端和目标端版本取自 `SHOW server_version`、`weed version`，而非镜像标签。
- 开发中曾复现等长错配仍返回 200，已改为以数据库中的原始摘要核对整个对象；旧测试联表 `status` 歧义已用 `file_object.status` 修正。首次只探测单次写入时曾出现 10 秒超时、上传 503，因此在真实卷上增加再次写入和回读检查，不调整业务请求超时。
- 在 `1b9d5a2` 上执行 `mvn -B -ntp -f backend/pom.xml clean verify`：全量 23 项通过，0 失败、0 错误、0 跳过；其中恢复专项 1 项通过（57.21 秒）。源端和目标端均为 PostgreSQL **17.12**、SeaweedFS **4.17**（`4a5243886`）。恢复的合成样本为 32 字节，SHA-256 `2563ccf2cbc12b3c85eea8eb91e6d6f118c9068e31a5e7596e289ab1ff2494c3`，共 7 条读取授权。未以本地 JaCoCo 作覆盖率声明。
- 仅验证 `local` 合成投影、单个私有对象和停写恢复；MockMvc 调用真实应用，不经过浏览器、TLS 或反向代理。未验证正式迁移、在线并发备份、历史版本、桶策略迁移、集群灾备或恢复时间目标。仍需数据库负责人和 M2-06 非作者复核。

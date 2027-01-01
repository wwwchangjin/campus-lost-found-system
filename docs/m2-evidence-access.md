# M2-05 · 证明材料逐次访问联调（#94）

依据 `origin/main` 3f6c9bb 的 API v1.2（`docs/design/api/openapi.json` #27、#46，`api-design.md` §1.6、§3.7、§3.12）。仅覆盖证明材料，不开放帖子配图、线索图片或申请写入。

**联审差异：** AC-12-3 提到短时链接。按 API v1.2 和 ADR-0001 验收应用代理，不颁发签名 URL，也不重定向到对象存储。工作台只保留 `fileId`，每次向同源应用带当前会话请求。旧路径既不是凭证，也不保证下一段能继续读取。

## 现场登记与成对恢复

`local` 使用独立空库、`m1_dev` 和私有桶，先加载 M1 账号与 #92 材料，再加载 `local/evidence-access.sql`。后者仅为合成投影，不是正式迁移，不新增或恢复任何账号授权。旧库若没有 #92 的 `sha256_hex`，不能用未验证的桶内容反填；改用带原始摘要的成对备份或重新准备隔离测试库。

1. `dev-student` 按 #92 上传合成 PDF，取响应 `data.fileId`。在隔离库 psql 中用 `\set file_id '上传返回的 UUID'` 赋值，执行以下一次性夹具。正式关联由业务端校验提交人、对象和用途，不让浏览器提交授权字段。

```sql
SET search_path TO m1_dev;
INSERT INTO evidence_custody(record_id,storage_location_id)
VALUES ('96000000-0000-4000-8000-000000000001','96000000-0000-4000-9000-000000000001');
INSERT INTO ownership_evidence(evidence_id,custody_record_id,file_id,type,submitted_at)
VALUES (gen_random_uuid(),'96000000-0000-4000-8000-000000000001',:'file_id','PDF',now());
INSERT INTO evidence_scope(account_id,storage_location_id)
SELECT account_id,'96000000-0000-4000-9000-000000000001' FROM user_account WHERE campus_identity_key='dev-staff';
INSERT INTO evidence_grant(account_id,custody_record_id,role_name)
SELECT account_id,'96000000-0000-4000-8000-000000000001','R3' FROM user_account WHERE campus_identity_key='dev-staff';
```

2. 换 `dev-staff` 会话访问 `GET /api/v1/files/{fileId}/content?disposition=inline`，再用 `attachment` 下载。核对 `audit_log` 中 `action='EVIDENCE_READ' AND target_type='FILE_OBJECT' AND target_id=:'file_id'` 新增两行，`actor_id` 为工作人员。`SUCCESS` 表示允许发起读取，不是下载完成回执。即使随后桶不可用，审计也应保留。
3. 修改登记点位、删除范围或撤掉该登记授权后，原会话重试相同路径（含 Range）不得取得内容。`dev-admin` 也需要自身的范围和 R4 登记授权。#96 需一起保存账号角色、范围、授权、登记投影、证据关联、文件元数据与原摘要、审计和对应私有对象；恢复后不能重跑上述插入。

## 接口与验证边界

- **#46** `GET /api/v1/files/{fileId}/content`：`disposition=inline|attachment`，默认 `attachment`。OpenAPI 对 **200 与 206 都只声明 `application/octet-stream`**，故预览也不改为 PDF 或图片 MIME；`inline` 是 `Content-Disposition` 提示，不保证浏览器直接渲染。工作台不得在公开页面嵌入材料。响应 `Cache-Control: private, no-store`，没有对象地址。
- 单段 `Range: bytes=0-4` 返回 206、`Content-Range: bytes 0-4/<总长度>` 和合成 PDF 的 `%PDF-`；也支持开放尾端、后缀。无效、越界或多段请求在授权并审计后返回 416、`Content-Range: bytes */<总长度>` 和空正文（单段约定，416 待补入契约）。每个有效片段都从私有桶读取完整对象（上限 10 MiB），先比长度和原始 SHA-256 再切片；代价是小片段也消耗一次完整对象读取。对象缺失、长度或摘要不符均返回 `503 DEPENDENCY_UNAVAILABLE`。匿名、非核验角色、无授权、失联或软删统一 404，不透露文件是否存在。
- **#27** `GET /api/v1/claims/{claimId}/evidences`：仅 R3/R4，`features.claims.enabled` 默认关闭（422 `RULE_DISABLED`），不影响现场读取。开启时要求有效 `evidence_claim` 指向有效登记，且当前账号满足同一授权条件；越点 403 `OUT_OF_SCOPE`，无有效申请 404。清单在同一数据库快照中先写 `EVIDENCE_LIST`（目标 `CLAIM_APPLICATION`、申请 ID），再按提交时间返回 `claimId` 与 `items`。仅含 `evidenceId/type/description/submittedAt/fileId`，保留纯文字证据，不返回已删文件。清单不授予后续内容访问权。
- 两条路由若审计写入失败均返回 `503 AUDIT_FAILED`、`data=null`，无内容、引用或直链。审计不记录材料正文、说明、存储键、摘要或原始请求头。

## 复验

在合入 #92（含 `file_object.sha256_hex`）后的 `backend` 下运行 `mvn -Dtest=EvidenceAccessTest test`，再运行 `mvn clean verify`。依赖 JDK 21、Docker、`postgres:17-alpine` 和 `chrislusf/seaweedfs:4.17`。独立 `EvidenceAccessTest` 通过 MockMvc、真实安全过滤器、登录与上传接口准备合成材料，使用隔离 Testcontainers；非浏览器渲染或正式迁移验收。

本地联调结果：使用 #92 `89694b9` 的上传摘要实现和表定义，`EvidenceAccessTest` 9 项通过、0 失败、0 跳过。验证了 200/206 的 MIME、两次读取两条审计、重复及后缀续传、同会话撤角色/范围/登记授权、跨点与软删拒绝、清单开关和字段白名单。PG 约束故障使清单、完整和分段读取均返回 `AUDIT_FAILED`；换成同长度且请求片段相同的另一份对象仍被拒绝，缺对象同样不返回内容。该结果不代替 #96 成对恢复实验或合并后 CI。

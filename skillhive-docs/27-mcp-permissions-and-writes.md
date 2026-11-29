# MCP 权限与新增写入实施方案

设计确认日期：2026-10-14。本文描述本次实现的权限契约；上线日期以更新日志为准。

v0.4.1（2026-10-15）扩展：知识库、目录管理和知识文件更新，新增权限不会自动授予旧凭证。

## 1. 调用方式

用户创建 Token，AI 客户端调用工具，SkillHive 每次校验身份、操作权限、资源范围与业务权限，通过后直接执行。
不设置待确认任务、网页确认链接或确认中心。客户端自行决定是否请求用户确认；客户端的批准声明不作为服务端权限依据。

远程入口继续使用 `/api/v1/mcp` Streamable HTTP，本地 `mcp/` 使用 stdio。两者最终调用同一组受限后端入口。
不增加 OAuth、设备码登录、ClawHub 或发现端点。

## 2. Token 类型与兼容

- 旧的只读 API Token 可继续使用读取工具，原权限语义不变。
- 旧的发布、删除、Token 管理凭证仍不能用于 MCP，不自动升级。
- 网页新建 Token 默认采用 MCP 授权，携带内部标记 `mcp:access`，必须显式选择操作与命名空间。读取选项即只读权限，不另设只读模式或 MCP 用途切换。
- `resource_grants_json` 保存命名空间 ID 快照，以及可选的知识库 ID 集合。资源 ID 不依赖显示名称。
- 知识库集合为空表示不允许任何知识库；未指定集合表示所选命名空间内、用户当前有权访问的知识库。
- 加入新的团队不会扩大原 Token 的范围。所选命名空间内新增知识库，只有未限定知识库集合的 Token 才能访问。
- Token 只保存哈希，明文仅创建时显示。到期、撤销、账号停用、退出团队、编辑或下载权限撤销影响后续调用。
- 写入 Token 默认 7 天、最长 30 天；修改到期时间也不得改成永不过期或超过 30 天。只读 Token 保持现有期限选项。
- Token 列表的「查看权限」按钮弹出访问范围面板，与创建 Token 共用八项操作布局，并展示已授予的命名空间和知识库；旧版 API 权限按原语义展示，缺失资源名称时保留授权 ID。

## 3. 操作权限

| 领域 | 读取 | 新增上传 | 文件修改与新版本 | 文件归档 | 知识库与目录管理 |
|---|---|---|---|---|---|
| 技能 | `skill:read` | `skill:upload` | — | `skill:delete` | — |
| 知识 | `knowledge:read` | `knowledge:upload` | `knowledge:update` | `knowledge:delete` | `knowledge:manage` |

权限独立授予，默认仅技能读取。读取沿用当前元数据、文件内容与下载权限规则，不重新定义已有 `read` 作用域。
知识文件新增 `knowledge:update`：修改标题、描述、目录及上传新版本。新增 `knowledge:manage`：知识库和目录的新建、修改、删除。旧 Token 不自动获得这两项权限。技能仍无修改工具；不提供文件永久清除或恢复版本工具。已归档知识文件的永久删除只在网页会话中提供（见 [API 设计 7.12](06-api-design.md#712-知识库-api)），MCP 不新增对应工具，`mcp/src/tools.test.ts` 断言全部授权下也没有此类工具。

知识库新建要求团队 OWNER/ADMIN，且 Token 未限定知识库 ID 集合；限定到已有知识库的凭证不能创建新库。知识库修改与归档也要求团队 OWNER/ADMIN；目录修改/删除和文件修改/新版本要求创建者或团队管理者，始终受当前成员编辑权限约束。

有效权限是 Token 操作权限、Token 资源范围、用户当前业务权限和对象生命周期规则的交集。
团队写入要求实际成员身份和编辑能力；平台管理员身份不能绕过团队成员边界。
公开技能上传还要求现有平台发布角色，但 MCP 上传不使用管理员自动发布能力，继续扫描和审核。

## 4. 工具与后端入口

现有读取工具保留，`tools/list` 根据读取范围提供；调用时重新校验，不依赖客户端缓存。

| 新工具 | 受限后端入口 | 效果 |
|---|---|---|
| `get_skill_download` | `GET /api/v1/skills/{namespace}/{slug}/resolve` | 解析已发布技能 ZIP 的固定版本地址 |
| `list_knowledge_downloads` | `GET /api/v1/knowledge/bases/{namespace}/{base}/download-manifest` | 返回目录子树的原件下载清单及分页游标 |
| `upload_skill` | `POST /api/v1/mcp/skills/{namespace}/uploads` | 上传新技能 ZIP；已有技能名冲突拒绝 |
| `upload_document` | `POST /api/v1/mcp/knowledge/{namespace}/{base}/uploads` | 上传新文件；同目录同名文件拒绝 |
| `delete_skill` | `DELETE /api/v1/mcp/skills/{namespace}/{slug}` | 归档技能，不永久删除存储文件 |
| `delete_document` | `DELETE /api/v1/mcp/knowledge/documents/{documentId}` | 按现有规则归档知识文件 |
| `create_knowledge_base` | `POST /api/v1/mcp/knowledge/bases` | 新建知识库 |
| `update_knowledge_base` / `delete_knowledge_base` | `PUT/DELETE /api/v1/mcp/knowledge/bases/{namespace}/{base}` | 修改信息 / 归档空库 |
| `create_knowledge_folder` | `POST /api/v1/mcp/knowledge/bases/{namespace}/{base}/folders` | 新建目录 |
| `update_knowledge_folder` / `delete_knowledge_folder` | `PUT/DELETE /api/v1/mcp/knowledge/bases/{namespace}/{base}/folders/{folderId}` | 修改或移动目录 / 删除空目录 |
| `update_document` | `PUT /api/v1/mcp/knowledge/documents/{documentId}` | 完整替换标题、描述和目录 |
| `upload_document_version` | `POST /api/v1/mcp/knowledge/documents/{documentId}/versions` | 校验 `expectedVersion` 后上传新版本，保留历史 |

技能归档仅允许所有者或团队管理者，知识文件删除沿用文件所有权和团队管理规则。
存在同名多所有者技能时，删除返回不可用/不明确，不猜测目标。

MCP 专用 Token 禁止调用旧的发布、版本修改、永久删除、管理后台、成员管理与 Token 管理接口。
新入口即使被直接通过 REST 调用，也执行相同权限与参数校验；修改 HTTP 方法不会扩大授权。

## 5. 上传和失败处理

独立 [文件传输 CLI](../cli/README.md) 通过同一清单接口下载原件，并通过 `POST /api/v1/mcp/knowledge/{namespace}/{base}/uploads/file` 以 multipart 上传显式选中的文件。接口使用 `knowledge:upload`，复用团队编辑权限、知识库资源授权和原件大小规则。Token 和服务器不变时，相同目标、文件名和字节得到相同幂等键。

- MCP 内联上传工具通过 `fileName`、`contentBase64` 提交文件，单文件最多 10 MiB，只接收内联文件内容。
- 技能必须为合法 ZIP，复用现有路径、展开数量、解压大小、结构与安全检查。存在需处理的警告时拒绝，不自动确认。
- 技能新增在领域服务内检查已有对象；同命名空间发布通过数据库行锁串行检查，不能追加版本。
- 知识上传复用现有文件类型、大小、目录归属与对象存储流程；同名检查在知识库行锁内进行。
- 知识文件正式上传后立即发布，复用现有文本提取和可选摘要流程，不增加 RAG 或新的文件审核流程。
- 目录 ID 必须属于目标知识库，移动目录禁止形成循环，删除目录必须为空。归档知识库前须先归档全部文件；历史版本与存储文件保留。
- 内容更新先读取文件详情，再提交 `expectedVersion`；文档行锁内检查预期版本并新增版本。版本变化返回冲突，不覆盖历史内容。
- 元数据更新是完整替换，省略描述会清空，省略 `folderId`/`parentId` 会移至根目录；工具说明明确这些语义。

## 6. 幂等与审计

所有写入工具均要求 `idempotencyKey`（1–128 字符）。键绑定具体 Token、操作与规范化参数摘要。
相同请求重试返回原结果；同键不同内容返回冲突。参数摘要包含目标、元数据与文件内容，不保存明文文件副本。
数据库记录与业务变更在同一事务中提交；失败回滚后可重试。记录保留 30 天，清理任务删除过期记录。

成功写入记录操作者、Token ID、操作、摘要、结果和请求上下文。知识文件读取/上传/删除继续保留现有业务审计。
不会记录 Token 明文或文件正文。工具错误不会回显无权资源的上游响应正文。

写入工具标记 `readOnlyHint=false`，删除工具标记 `destructiveHint=true`。这些信息供客户端展示，不替代授权。
远程根入口与受限写入入口均检查 Bearer Token、Origin、协议版本。上传与删除入口复用限流设施。

## 7. 查询范围

命名空间范围在搜索 SQL、个人列表和团队身份投影中应用。知识库范围在列表、跨库搜索、详情与版本访问中应用。
分页前过滤，同时过滤总数；文件内容、历史版本和显式对象 ID 请求也检查同一范围。
不对无权对象提供文件名、所属团队或版本内容。已有只读 Token 的行为保持兼容。

## 8. 验收

- 旧只读 Token 可用；旧读写 Token 仍不能进入 MCP。
- 八种权限独立生效；未授予工具不可调用。
- 管理员 Token 无法跨团队；显式 ID、目录和知识库参数不能混用越权。
- 搜索、列表、分页总数、详情、文件与版本范围一致。
- 新技能拒绝已有名称，新增知识文件拒绝同目录同名；内容更新独立授权并保留版本历史。
- 相同幂等键重试不重复写入，不同参数冲突，并发相同请求只有一次变更。
- 归档不永久删除文件；普通成员不能删除他人内容。
- 撤销、到期、账号停用、退出团队和编辑/下载撤销后，后续调用被拒绝。
- 超大文件、非法 base64、危险路径、恶意压缩包与非法 Origin 被拒绝。
- 远程与 stdio 工具名称、权限、副作用标记一致。

## 9. 本地实施验证

2026-10-14 完成前后端、远程 MCP 与 stdio 实现，并更新本地预览。尚未发布生产版本。

- `make test-backend-app`：1,715 项，零失败、零错误；现有 Redis 集群测试跳过 1 项。
- 前端完整单元测试、类型检查、lint、构建通过；权限查看面板调整后的 Token 回归 20 项通过。
- stdio 单元测试 28 项通过，类型检查和构建通过；使用真实 SDK 完成工具发现、新增上传、幂等重试与原文件读取。
- 隔离 PostgreSQL/Redis/扫描器容器内 58 项实际接口检查通过，包含远程 MCP 工具调用、独立权限、资源隔离、同名与幂等并发、权限撤销、归档保留版本、过期/停用/退出团队、非法输入和限流。
- 实际界面验证仅上传授权、命名空间及知识库选择、写入默认 7 天有效期；`make generate-api` 已按运行中的后端重新生成类型。

## 10. 知识库增删查改本地验收（2026-10-15，v0.4.1）

- 后端 `make test-backend-app` 共 1,749 项，零失败、零错误，既有 Redis 集群测试跳过 1 项。
- MCP 单元测试 32 项、Token 界面回归 21 项通过；类型检查、lint、网页与文档站构建通过。
- 隔离容器中使用官方 MCP SDK 完成远程 HTTP 与 stdio 共 50 项真实检查，覆盖知识库和目录管理、文件信息修改、新版本及历史读取、旧 Token 隔离、资源范围、并发版本冲突、并发幂等重试与吊销凭证。
- 使用运行中的本次后端执行 `make generate-api`，重新生成前端契约。测试命名空间和 Token 已清理，隔离容器已停止移除。
- 可复用的 [知识库 CRUD 回归脚本](../mcp/scripts/knowledge-crud-smoke.mjs) 通过环境变量接收测试账号，不保存或输出新建 Token。

上述为本地验证记录，不代表已上线；生产发布继续按仓库规定的 PR、Release、GitHub Actions 流程执行。

## 参考

- [GitHub MCP 工具配置](https://github.com/github/github-mcp-server/blob/main/docs/server-configuration.md)
- [GitHub MCP 权限过滤](https://github.com/github/github-mcp-server/blob/main/docs/scope-filtering.md)

借鉴凭证授权、工具范围和客户端确认分离的设计；SkillHive 的实际权限仍由自身后端强制执行。

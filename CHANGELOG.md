# 更新记录 / Changelog

这里记录版本改动；未发布的开发内容另列在“待发布 / Unreleased”章节。实际已上线的版本、日期和历史内容见 [站点更新日志](https://skillhive.team/changelog)，其源文件为 [releases.ts](web/src/features/changelog/releases.ts)。提交或本地验证不代表上线。

## 待发布 / Unreleased

暂无。 / None.

## v0.4.15 — 2026-11-29

> 已于 2026-11-29 23:14（北京时间）完成生产部署。三个镜像均对应提交 `a8bb24a`，数据库备份、容器健康检查和线上冒烟通过，Flyway 数据库版本为 V82。[部署记录](https://github.com/kun001/skillhive/actions/runs/46276966656)
> Production deployment completed at 23:14 China Standard Time on 2026-11-29. All three images matched commit `a8bb24a`. Database backup, container health and production smoke checks passed. The Flyway schema is at V82. [Deployment run](https://github.com/kun001/skillhive/actions/runs/46276966656)

- MCP 可解析技能包的固定版本下载地址，并分页返回知识库目录的原件下载清单。
- MCP resolves versioned skill package URLs and lists original knowledge files by folder in cursor order.
- 独立 CLI 支持下载技能包、增量拉取知识库目录和选定文件上传。
- A standalone CLI downloads skill packages, pulls knowledge folders incrementally and uploads explicitly selected files.

## v0.4.14 — 2026-11-29

> 已于 2026-11-29 18:08（北京时间）完成生产部署。三个镜像均对应提交 `51699a1`，数据库备份、容器健康检查和线上冒烟通过，Flyway 数据库版本为 V82。[部署记录](https://github.com/kun001/skillhive/actions/runs/46250553645)
> Production deployment completed at 18:08 China Standard Time on 2026-11-29. All three images matched commit `51699a1`. Database backup, container health and production smoke checks passed. The Flyway schema is at V82. [Deployment run](https://github.com/kun001/skillhive/actions/runs/46250553645)

- MCP 通过一次请求读取技能文件，缩短跨网络调用的等待时间。
- MCP reads skill files in one backend request to reduce network round trips.
- MCP 提供明确的限流原因、建议等待时间和知识文件正文提取状态。
- MCP reports rate limits, a suggested retry delay, and knowledge text extraction status.

## v0.4.12 — 2026-11-28

> 已于 2026-11-28 23:50（北京时间）完成 `v0.4.12` 生产部署。三个镜像来自同一提交，数据库备份、Flyway V80 至 V82 升级、容器健康检查和线上冒烟均通过。[部署记录](https://github.com/kun001/skillhive/actions/runs/46161676040)
> Production deployment of `v0.4.12` completed at 23:50 China Standard Time on 2026-11-28. All three images matched the release commit. Database backup, Flyway upgrade from V80 to V82, container health and production smoke checks passed. [Deployment run](https://github.com/kun001/skillhive/actions/runs/46161676040)

- 技能库统一展示可访问技能，支持按团队空间筛选。技能所有者可为访客链接选择仅展示入口或公开说明与技能包。
- The unified skill library shows accessible skills with team-space filters. Skill owners can share an entry or provide documentation and the skill package.
- 知识库批量操作栏保持位置，选择和打包时列表不再跳动。
- The knowledge bulk toolbar stays in place while selecting and packaging files.

## v0.4.11 — 2026-11-28

> 已于 2026-11-28 22:54（北京时间）完成 `v0.4.11` 生产部署。三个镜像来自同一提交，数据库备份验证通过，Flyway 从 V79 升到 V80，容器健康检查及线上冒烟通过。[部署记录](https://github.com/kun001/skillhive/actions/runs/46156753737)
> Production deployment of `v0.4.11` completed on 2026-11-28 at 22:54 China Standard Time. All three images matched the release commit. Database backup, Flyway migration from V79 to V80, container health and production smoke checks passed. [Deployment run](https://github.com/kun001/skillhive/actions/runs/46156753737)

- 技能支持可撤销的访客分享链接，访客可免登录预览说明并下载当前发布版本。
- Skills support revocable visitor links for previewing documentation and downloading the current published version without signing in.
- 知识库支持批量下载为 ZIP，并在列表表头提供本页全选复选框。
- Download selected knowledge files in one ZIP and select the current page using the table header checkbox.
- 技能发布页为命名空间、可见性和技能包文件标注必填提示。
- The skill publishing form marks the namespace, visibility, and skill package fields as required.

## v0.4.10 — 2026-11-26

> 已于 2026-11-26 16:58（北京时间）完成 `v0.4.10` 生产部署。数据库备份、容器健康检查及线上冒烟通过。
> Production deployment of `v0.4.10` completed on 2026-11-26 at 16:58 China Standard Time. Database backup, container health checks and production smoke checks passed.

- 知识库支持通过访客链接分享指定目录、根目录文件或单个文件，并可设置到期时间。
- Knowledge visitor links can share selected folders, root files or a single file, with optional expiration.
- 知识库首页默认显示自己所属的团队空间。管理员可批量归档文件，并删除已清理的团队空间。
- The Knowledge page defaults to the user's team spaces. Administrators can bulk-archive files and delete team spaces after clearing the required content.

## v0.4.9 — 2026-11-23

> 生产环境已于 2026-11-23 22:34（北京时间）完成 `v0.4.9` 部署。三个镜像提交一致，数据库备份、容器健康检查和线上冒烟通过。[部署记录](https://github.com/kun001/skillhive/actions/runs/45194836184)
> Production deployment of `v0.4.9` completed on 2026-11-23 at 22:34 China Standard Time. Image revisions, database backup, container health and production smoke checks passed. [Deployment run](https://github.com/kun001/skillhive/actions/runs/45194836184)

- 知识库支持逐层浏览目录，目录内搜索覆盖下级目录。桌面端可拖动侧栏，悬停显示目录全称。
- Browse folders one level at a time and search their descendants. On desktop, resize the sidebar and hover for full folder names.
- WPS 文字（.wps）支持上传、下载和版本管理。
- WPS Writer (.wps) files support uploads, downloads and version history.
- ZIP、RAR、7z 单个压缩包上限提高到 500 MiB。其他知识库文件上限为 100 MiB，上传仍受剩余存储配额约束。
- ZIP, RAR and 7z archives can be up to 500 MiB each. Other knowledge files can be up to 100 MiB each, and the remaining storage quota still applies.

## v0.4.8 — 2026-11-18

> 生产环境已于 2026-11-18 10:20（北京时间）切换到 `v0.4.8`。三个镜像提交一致，数据库备份、容器健康检查和部署冒烟检查均通过。[部署记录](https://github.com/kun001/skillhive/actions/runs/44221867861)
> Production switched to `v0.4.8` on 2026-11-18 at 10:20 China Standard Time. Image revisions, database backup, container health and deployment smoke checks passed. [Deployment run](https://github.com/kun001/skillhive/actions/runs/44221867861)

- 修复网页上传绕过同名校验的问题。同一文件夹内拒绝重复文件名（不区分大小写），提示使用上传新版本或重命名，保留原文件及历史版本。
- Prevent browser uploads from creating duplicate filenames within a folder, including concurrent uploads. Existing files and versions are preserved.
- 上传后保留全部类型视图；当前类型筛选会隐藏新文件时，回到全部类型，避免旧文件看起来消失。
- Keep the all-types view after uploads, widening an incompatible type filter instead of narrowing the list to newly uploaded file types.
- 移除知识库 HTML 交互预览、预览域配置及临时凭证接口。HTML/HTM 支持上传、版本管理和下载。
- Remove interactive knowledge HTML previews, preview-origin configuration, and temporary preview tickets. HTML/HTM supports uploads, version management, and downloads.

## v0.4.7 — 2026-11-17

> 生产环境已于 2026-11-17 17:10（北京时间）切换到 `v0.4.7`。数据库备份、容器健康检查和线上冒烟检查均通过。[部署记录](https://github.com/kun001/skillhive/actions/runs/44052611723)
> Production switched to `v0.4.7` on 2026-11-17 at 17:10 China Standard Time. Database backup, container health checks, and production smoke tests passed. [Deployment run](https://github.com/kun001/skillhive/actions/runs/44052611723)

- 知识库支持上传 SQL 文件、预览源码和下载原件。较小文件显示 SQL 语法高亮。
- Knowledge bases support SQL uploads, source previews, and original downloads. Smaller files use SQL syntax highlighting.
- Word 预览检测到内嵌方正仿宋缺字时，优先使用本机完整的仿宋字体，减少同一段正文的字体混排。
- Word previews prefer an installed FangSong font for affected text when the embedded Founder FangSong file is missing glyphs.
- 知识库支持上传 HTML 原型。部署方可配置独立 HTTPS 预览域，启用隔离的交互预览。
- Knowledge bases accept HTML prototypes. Deployments can configure a dedicated HTTPS preview origin to enable isolated interactive previews.

## v0.4.6 — 2026-11-17

> 已于 2026-11-17 部署到生产环境 https://skillhive.team（镜像 `v0.4.6`，Deploy production 运行成功并通过冒烟检查）。
> Deployed to production at https://skillhive.team on 2026-11-17 (image `v0.4.6`; the Deploy production run succeeded and passed smoke checks).

- 知识库文件夹的操作菜单不再被右侧文件列表挡住。菜单挂到页面独立的浮层里，嵌套文件夹、侧栏滚动和靠近窗口边缘时都会完整显示，并避开顶部导航。
- Knowledge-base folder menus are no longer covered by the file list. The menu is drawn in the page portal, so it stays visible for nested folders, a scrolling sidebar and viewport edges, and it stays clear of the top bar.
- Word 预览补上原先显示不出来的字。部分嵌入字体的字符表指向没有轮廓的空字形，浏览器会把这些字画成零宽度，或留出空白却不画出字形；预览仍保留版式，只有嵌入字体画不出来的字改用系统中文字体，字宽可能与原嵌入字体不同。
- Word preview shows characters that were invisible. Some embedded fonts map characters to empty glyphs, so the browser drew them with zero width or left a blank gap. The formatted preview remains; only glyphs the embedded font cannot draw use a system CJK font, so their advance may differ from the embedded face.
- 去掉 Office 预览上方的「全文预览」标题，文档内容和下载原文件保持不变。
- The “Full document preview” label above Office previews is removed. The document preview and original-file download stay.

## v0.4.5 — 2026-11-03

> 已于 2026-11-03 部署到生产环境 https://skillhive.team（镜像 `v0.4.5`，Deploy production 运行成功并通过冒烟检查）。
> Deployed to production at https://skillhive.team on 2026-11-03 (image `v0.4.5`; the Deploy production run succeeded and passed smoke checks).

- 发布技能包时，超过 1MB 的条目写入临时文件，不再把整个文件放进 JVM 堆。UTF-8 校验、文件头魔数和凭证扫描改为固定缓冲区或按行流式处理；上传对象存储和 `bundle.zip` 从该临时文件读取。临时文件在成功、校验失败和异常时都会删除。可用 `SKILLHUB_PUBLISH_MEMORY_ENTRY_THRESHOLD_BYTES` 调整阈值（0 表示非空文件都落盘，负数表示全部留在内存）。`SKILL.md` 仍会在解析元数据时读入内存。同时解包的声明大小合计限制不变。凭证扫描每行最多保留 64KB 窗口：跨越超过 64KB 才闭合的带引号密钥可能漏报，这是为固定内存上限做的取舍。
- Skill publish keeps entries larger than 1MB in a temporary file instead of on the JVM heap. UTF-8 checks, magic-byte checks and the credential scan stream with a fixed buffer or one bounded line at a time, and object storage plus `bundle.zip` are read from that file. Temporary files are deleted on success, validation failure and unexpected errors. `SKILLHUB_PUBLISH_MEMORY_ENTRY_THRESHOLD_BYTES` changes the threshold (0 spills every non-empty entry, a negative value keeps every entry in memory). `SKILL.md` is still loaded while its metadata is parsed. The concurrent unpack budget is unchanged. The credential scan keeps a 64KB window per line, so a quoted secret that only closes after more than 64KB on one line may be missed; this trade-off keeps memory bounded.

## v0.4.4 — 2026-11-03

> 已于 2026-11-03 部署到生产环境 https://skillhive.team（镜像 `v0.4.4`，Deploy production 运行成功并通过冒烟检查）。
> Deployed to production at https://skillhive.team on 2026-11-03 (image `v0.4.4`; the Deploy production run succeeded and passed smoke checks).

- 技能包单文件改为按类型限制：脚本和源码（`.py`、`.sh`、`.js`、`.ts`、`.java` 等）默认不超过 2MB，避免安全扫描把较大脚本解析进数 GB 内存；图片、PDF、Office、JSON、Markdown（含 `SKILL.md`）及其他非脚本文件默认不超过 100MB。整包仍为 100MB。Spring multipart 与 nginx / Ingress 请求体上限调整为 110MB，使接近 100MB 的数据文件能够到达应用。上传声明大小已超过剩余存储配额时，在整包解入内存前返回 413；同时解包的声明大小合计默认不超过 200MB，超出返回 429。版本对比在读取前检查文件大小，超过 1MB 的文本不再整文件载入内存。可用 `SKILLHUB_PUBLISH_MAX_SCRIPT_FILE_SIZE`、`SKILLHUB_PUBLISH_MAX_DATA_FILE_SIZE`、`SKILLHUB_PUBLISH_EXTRACTION_BUDGET_BYTES` 调整。旧的 `SKILLHUB_PUBLISH_MAX_SINGLE_FILE_SIZE` 若仍设置，只覆盖数据文件上限。
- Skill package entries are now limited by type. Scripts and source files (`.py`, `.sh`, `.js`, `.ts`, `.java` and similar) default to 2MB so the security scanner does not parse a large script into gigabytes of RAM. Images, PDF, Office, JSON, Markdown (including `SKILL.md`) and other non-script files default to 100MB. The whole package stays at 100MB. Spring multipart and the nginx / Ingress body limit are 110MB so a near-100MB data file can reach the app. An upload whose declared size already exceeds the remaining storage quota is rejected with 413 before the archive is unpacked into memory. Concurrent unpacking is capped at 200MB of declared bytes and returns 429 above that. Version compare checks file size before reading and no longer loads text files over 1MB into memory. Tune with `SKILLHUB_PUBLISH_MAX_SCRIPT_FILE_SIZE`, `SKILLHUB_PUBLISH_MAX_DATA_FILE_SIZE` and `SKILLHUB_PUBLISH_EXTRACTION_BUDGET_BYTES`. If `SKILLHUB_PUBLISH_MAX_SINGLE_FILE_SIZE` is still set, it overrides only the data-file ceiling.

## v0.4.3 — 2026-11-02

- 技能包单文件上限由 10MB 调整为 15MB（网页上传与 API 发布一致），整包 100MB 不变。
- 新增用户存储配额：每个用户上传的技能包文件和知识库文件（含历史版本、配图和已删除但尚未永久删除的文件）合计默认不超过 100MB，超出时上传前直接拒绝（413），提示配额、已用和本次大小，不写入任何内容。`SUPER_ADMIN`、`SKILL_ADMIN`、`USER_ADMIN` 与系统账号不受限制。可用 `SKILLHUB_USER_STORAGE_QUOTA_BYTES` 调整（0 或负数为不限制），`SKILLHUB_USER_STORAGE_QUOTA_EXEMPT_ROLES` 调整豁免角色；`GET /api/v1/me/storage-quota` 返回当前用量。无需数据库迁移；已超出的用户保留现有数据，但不能再上传新内容。
- 新增永久删除已删除（归档）的知识库文件：文件上传者、团队所有者/管理员或超级管理员可调用 `DELETE /api/web/knowledge/documents/{id}/purge?confirm=true` 删除单个文件，或用 `DELETE /api/web/knowledge/bases/{namespace}/{base}/archived-documents?confirm=true` 每次最多清理 100 个；`GET /api/web/knowledge/bases/{namespace}/{base}/archived-documents` 列出可清理的文件及占用空间。只对已删除的文件生效，必须显式 `confirm=true`，有频率限制并写审计。所有版本、Markdown 配图、提取文本和摘要一并删除，仍被其他版本引用的存储对象保留；占用的配额在提交后立即释放，存储删除失败会自动重试。网页知识库页面新增「已归档文件」入口：列出文件的版本数、占用空间和更新时间，显示个人存储用量/配额，可单个或批量永久删除（二次确认，批量剩余时可继续清理）。仅限网页登录调用，API Token 与 MCP 不提供永久删除。无需数据库迁移。
- The per-file limit for skill packages is now 15MB instead of 10MB (web upload and API publishing alike); the 100MB package limit is unchanged.
- Per-user storage quota: the skill package files and knowledge files a user uploads (including older versions, images and deleted files that have not been permanently deleted) are limited to 100MB in total by default. Uploads over the quota are rejected up front with 413 and a message showing the quota, the space used and the upload size; nothing is written. `SUPER_ADMIN`, `SKILL_ADMIN`, `USER_ADMIN` and system accounts are exempt. `SKILLHUB_USER_STORAGE_QUOTA_BYTES` changes the quota (0 or a negative value means unlimited) and `SKILLHUB_USER_STORAGE_QUOTA_EXEMPT_ROLES` the exempt roles; `GET /api/v1/me/storage-quota` returns current usage. No database migration is needed; users already over the quota keep their data but cannot upload more.
- Deleted (archived) knowledge files can now be permanently deleted. The uploader, a team owner or admin, or a super admin can call `DELETE /api/web/knowledge/documents/{id}/purge?confirm=true` for one file, or `DELETE /api/web/knowledge/bases/{namespace}/{base}/archived-documents?confirm=true` for up to 100 at a time; `GET /api/web/knowledge/bases/{namespace}/{base}/archived-documents` lists purgeable files and the space they use. Only deleted files qualify, `confirm=true` is mandatory, and calls are rate limited and audited. Every version, Markdown image, extracted text and summary is removed; storage objects still referenced by another version are kept. The quota is released as soon as the purge commits, and failed storage deletes are retried automatically. Knowledge base pages get an Archived files panel that lists each file's versions, stored size and last update, shows your storage usage and quota, and permanently deletes files one at a time or in batches (with a confirmation, and a prompt to continue while files remain). Web sessions only: API tokens and MCP cannot purge. No database migration is needed.

## v0.4.2 — 2026-11-02

- 技能包发布的文件数上限由 100 提高到 500（网页上传与 API 发布一致）；单文件 10MB、整包 100MB 的限制不变，仍可用 `SKILLHUB_PUBLISH_MAX_FILE_COUNT` 调整。
- Skill packages can now contain up to 500 files instead of 100 (web upload and API publishing alike). The 10MB per-file and 100MB per-package limits are unchanged; `SKILLHUB_PUBLISH_MAX_FILE_COUNT` still overrides the limit.

## v0.4.1 — 2026-10-15

- MCP 补齐知识库和目录的新建、修改、删除，以及文件信息修改和新版本上传；新增独立的 `knowledge:update`、`knowledge:manage` 授权，旧 Token 不自动扩权。版本上传校验预期版本并保留历史，知识库删除仅归档空库，写入继续支持幂等与审计。
- MCP adds knowledge base and folder management, file metadata updates and version uploads, with independent `knowledge:update` and `knowledge:manage` grants. Existing tokens retain their permissions. Version uploads check the expected current version and preserve history; only empty bases can be archived. Mutations remain idempotent and audited.

## v0.4.0 — 2026-10-15

### 中文

- 产品重新定位为“团队 Agent 的私有上下文中心”，首页重新设计：Agent 调用演示、团队与 Agent 之间的上下文流向图、治理与审计、与网盘和 RAG 平台的对比，以及可直接复制的 MCP 配置。README 与文档站同步新定位，详见 [产品定位](skillhive-docs/28-product-positioning.md)。
- 网页默认使用深色主题；已手动选择浅色的浏览器保持原选择。
- 知识库文件自动提取 Markdown 文本：Word、PowerPoint、Excel、PDF 和文本文件在服务端转换，扫描件和不支持的格式跳过；已有文件升级后自动补齐。MCP `read_document` 默认返回 Markdown，可用 `format=original` 取原文件。
- 可选的大模型摘要：配置 OpenAI 兼容接口后为每个文件生成摘要和关键词（默认关闭，启用后文件文本会发送给该模型）。
- 跨知识库搜索覆盖标题、描述、摘要与正文，中文按二元切分建全文索引，结果附摘要和正文命中片段。
- 新增团队说明书：团队空间页可查看和编辑，Agent 通过 MCP `get_team_guide` 读取。详见 [Agent 上下文能力路线图](skillhive-docs/29-agent-context-roadmap.md)。

### English

- SkillHive is now positioned as the private context center for your team's agents. The homepage is redesigned with an agent transcript demo, a context flow diagram between the team and its agents, governance and audit, a comparison with drives and RAG platforms, and a copyable MCP configuration. The README and docs site follow the new positioning; see [product positioning](skillhive-docs/28-product-positioning.md).
- The web app now defaults to the dark theme; browsers that already chose light keep their choice.
- Knowledge files get agent-readable Markdown: Word, PowerPoint, Excel, PDF and text files are extracted on the server, scans and unsupported formats are skipped, and existing files are backfilled after upgrade. MCP `read_document` returns Markdown by default; `format=original` returns the file.
- Optional model summaries: with an OpenAI-compatible endpoint configured, each file gets a summary and keywords (off by default; enabling it sends file text to that model).
- Cross knowledge base search covers titles, descriptions, summaries and text, with a CJK bigram full-text index and matching excerpts in results.
- Team guides: viewable and editable on the team space page, and readable by agents through MCP `get_team_guide`. See the [agent context roadmap](skillhive-docs/29-agent-context-roadmap.md).

## v0.3.0 — 2026-10-14

### 中文

- MCP 新增技能与知识文件上传及归档工具，读取、上传、删除分别授权，可限定团队空间和知识库。
- 写入默认 7 天、最长 30 天有效期，逐次检查成员和业务权限；幂等重试不重复创建，同名内容不覆盖，删除保留历史版本与文件并记录审计。
- Token 页面新增完整权限查看面板，统一 MCP 文案，完善文件夹上传和 Markdown / MDX 配图提示。

### English

- MCP adds skill and knowledge file uploads and archiving, with separate read, upload and delete grants restricted to selected spaces and knowledge bases.
- Write tokens default to seven days and expire within thirty days. Every call checks membership and business permissions; idempotent retries prevent duplicates, existing names cannot be overwritten, and archiving retains history and files with audit records.
- The Tokens page adds a full permissions panel, consistent MCP copy and clearer folder upload and Markdown / MDX image guidance.

See [MCP permissions and writes](skillhive-docs/27-mcp-permissions-and-writes.md) and the [site changelog](https://skillhive.team/changelog).

## v0.2.0 — 2026-10-13

本版本包含 MDX 受控预览、文件夹上传和远程 MCP。线上部署情况以站点更新日志为准。

### 中文

- **支持 MDX 文件**：知识库可上传、下载和管理 `.mdx` 版本；网页支持受控 Markdown、提示、折叠、标签页、步骤、卡片与图注组件，可切换源码；PNG/JPEG/GIF/WebP 配图沿用版本与下载权限。不执行 JavaScript、导入模块或任意 JSX，自定义语法显示为源码占位。
- **文件夹上传保留层级**：选择文件夹后保留顶层目录和子目录，确认目标位置、文件数量及目录预览后才开始上传；浏览器无法上传空目录。
- **同名目录与失败重试**：不自动合并目标位置已有的同名目录；部分失败时保留成功文件和已创建目录，可在当前弹窗重试失败文件。
- **新增远程只读 MCP**：后端提供 `/api/v1/mcp` Streamable HTTP 入口，Agent 可用实例地址和个人只读 Token 连接；本地 stdio 接入继续可用。
- **复制 MCP 配置**：个人中心的 Token 页面提供连接地址和配置复制；创建只读 Token 后可复制包含该 Token 的配置。
- **权限逐次校验**：只接受 `skill:read` 和 / 或 `knowledge:read`，按作用域提供工具；团队成员、可见版本和下载权限在每次读取时检查，平台管理员 Token 也不能绕过团队读取权限。成员、下载权限或 Token 撤销后，后续调用立即生效。

### English

Deployed on 2026-10-13 as v0.2.0.

- **MDX support**: upload, download and manage `.mdx` versions in knowledge bases. Controlled previews support Markdown, callouts, accordions, tabs, steps, cards and figures with a source toggle. Local raster images retain version and download permission checks. JavaScript, imports and arbitrary JSX are never executed; unsupported syntax remains inert source.
- **Folder uploads preserve the hierarchy**: keep the selected top folder and subdirectories. Review the destination, file count and directory preview before confirming the upload. Empty directories cannot be uploaded through the browser.
- **Name collisions and retries**: existing folders with the same name are not merged. Successful files and created folders are retained after partial failures; retry failed files in the same dialog.
- **Remote read-only MCP**: the backend provides `/api/v1/mcp` over Streamable HTTP. Agents connect using the instance URL and a personal read-only token. Local stdio access remains available.
- **Copy MCP configuration**: the Tokens page provides the connection URL and a copy action. After creating a read-only token, copy a configuration containing that token.
- **Permissions checked on every read**: accept only `skill:read` and/or `knowledge:read` and expose tools by scope. Every read checks membership, version visibility and download permission, including platform administrator tokens. Revocation affects subsequent calls.

配置与使用方式见 [MCP 服务说明](mcp/README.md)；上传行为与限制见 [文件夹上传与 MDX](skillhive-docs/folder-upload-mdx.md)；组件、配图与安全边界见 [MDX 受控预览](skillhive-docs/mdx-preview.md)。

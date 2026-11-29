# SkillHive 文件传输 CLI

CLI 用于把技能包或知识库原件下载到本地，以及把指定的本地文件上传到知识库。安装需要 Node.js 22 或更高版本。知识库传输要求服务器包含下载清单和原件上传接口。

在仓库根目录安装。

```sh
npm install --global ./cli
skillhive --help
```

在 SkillHive「个人中心 → Token 凭证」选择需要的团队、知识库和操作权限。在运行 CLI 的终端中设置 `SKILLHIVE_TOKEN`。多人共用机器时，按个人权限分别使用各自的 Token。CLI 从环境变量读取凭据。

`SKILLHIVE_URL` 默认为 `https://skillhive.team`。自部署实例请设为 HTTPS 站点根地址，本机开发环境可使用 `http://127.0.0.1:8084` 这样的回环地址。

| 操作 | Token 权限 |
| --- | --- |
| 下载技能 ZIP | `skill:read`，以及对应技能的下载权限 |
| 拉取知识库原件 | `knowledge:read`，以及团队下载权限 |
| 上传知识库原件 | 在对应知识库范围内授予 `knowledge:upload`，并具备团队编辑权限 |
| 用 `--folder` 按名称定位目录 | `knowledge:read`。仅授予上传权限时可用 `--folder-id` |

## 下载技能 ZIP

```sh
skillhive skill pull ops/weekly-report --version 1.2.0 --output ./weekly-report.zip
```

省略 `--version` 时使用当前可下载的已发布版本。文件以 ZIP 保存，若目标文件已存在，CLI 会报告冲突。

## 增量拉取知识库

```sh
skillhive knowledge pull ops/handbook --folder '项目/本周' --output ./handbook-this-week
```

省略 `--folder` 时拉取整库。指定目录后会递归取其文件，路径从该目录开始。可用 `--folder-id 42` 按目录 ID 定位。

初次拉取后，本地目录的 `.skillhive-transfer.json` 记录文件版本和 SHA-256。再次运行时会跳过未变的文件，更新内容未经本地编辑的已有副本。遇到未跟踪或编辑过的同名文件时会报告冲突。远端删除或重命名后，本地旧副本仍保留。每个本地目录对应一个拉取来源。

如果进程被强制终止，确认该目录没有其他拉取任务后，可清理 `.skillhive-transfer.lock` 和遗留的 `.part` 临时文件。已完成但尚未写入记录的同名文件会在下次拉取时报告冲突，可先移走本地副本再重试。

## 上传选定文件

```sh
skillhive knowledge push ops/handbook --folder '项目/本周' ./会议纪要.md ./已审数据.xlsx
```

命令逐个上传列出的常规文件。上传成功后按知识库规则发布，同目录重名时服务端拒绝。用同一 Token 重新提交相同文件及目标时，服务端在幂等记录有效期内返回原结果。上传使用 multipart 并沿用知识库文件类型、大小、配额及权限规则。

添加 `--json` 可在脚本中读取每个文件的处理结果。出现冲突或失败时命令返回非零退出码，已完成的文件保留。

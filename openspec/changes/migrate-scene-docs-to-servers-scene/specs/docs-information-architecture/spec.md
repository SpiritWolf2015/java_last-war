## MODIFIED Requirements

### Requirement: docs SHALL 有唯一总入口与 5 类目录，且 ss 知识库 SHALL 收敛为单一入口

`docs/README.md` SHALL 是唯一总入口并列出 `architecture/` / `runbooks/` / `topics/` / `cppToJava/` / `legacy/` 五类与三态图例；场景服知识库 SHALL 由 `cppToJava/servers/scene/` 的 `00-索引.md` 统一导航并作为唯一事实来源，`battle/SceneServerAnalysis/` 旧路径 SHALL 只保留 `MIGRATION.md` 迁移提示页；原 `servers/ss/` 目录名 SHALL 改为 `scene/`，但 token `ss`、`SERVER_ROOTS` 与脚本 `--server ss` 参数 SHALL 保持不变；混在场景服资料里的纯 CentralServer 逻辑 SHALL 分流到 `servers/central/`，跨服公共主题 SHALL 分流到 `servers/common/`；归档 `openspec/changes/archive/` 的历史文字引用 SHALL NOT 因迁移被修改。

#### Scenario: S1 总入口与 ss 单一入口可解析

- **WHEN** 检查 `docs/README.md`、5 类目录、`servers/scene/00-索引.md` 与 `SceneServerAnalysis/MIGRATION.md`，并跑 `check_docs.py`
- **THEN** 总入口 SHALL 链接到每一类索引，scene 入口页 SHALL 指向全部主文档与 details 事实来源，迁移提示页 SHALL 说明旧路径已不再是事实来源并指向新目录，归档目录 SHALL 无改动，且门禁 S1 锚点 SHALL 指向 `servers/scene/00-索引.md`

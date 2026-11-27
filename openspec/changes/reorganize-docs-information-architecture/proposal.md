# Proposal：按读者与生命周期重整 docs 信息架构

## Why

`docs/` 现有 221 篇 md / 47 个目录 / 约 8.4 万行，实测问题：

1. **无唯一总入口**：根目录 7 个文件全是一次性任务报告（`*_SUMMARY` / `*_OVERVIEW` /
   `FINAL_PROJECT_STATUS` / `FUNCTIONALITY_ANALYSIS` / `QUICK_START_GUIDE`），
   各子树的 `00-索引` 互不统属。
2. **命名 5 种维度混用**：`phase2.3/phase3/phase4`（按阶段）、`login/robot/network`
   （按服务器/主题）、`battle`（按特殊保留）、`servers`（按新规则）、
   以及 `cacheAndDB`/`dev-workflow`/`fileEncode`/`libVersion`/`logger`/`nacos`/
   `thread` 的大小写与连字符混用、多个单文件目录。
3. **双轨固化**：`cppToJava/battle/SceneServerAnalysis/`（9 + details 64 = 73 篇）
   与新的 `cppToJava/servers/`（10 篇）并存，且现行规则
   （`servers/00-索引:20,32-33`、`.codebuddy/rules/移植文档沉淀规则.md` token 表）
   写死「`ss` 不搬进 `servers/ss/`」，理由是「归档 openspec change 引用会失效」。
4. **历史与现行混居**：`docs/cppToJava/phase*` / `docs/all-in-one/` 早期文档保留
   早期 Spring Boot 形态，只能靠文首「2026-11-25 现状说明」打补丁（实测 26 篇），
   CODEBUDDY.md 明确 SHALL NOT 照抄其中的 `application*.yml` / `spring-boot:run` /
   8081–8085 端口。

**翻案实证**：全库 `SceneServerAnalysis` 命中 290 行 / 180 文件，其中
**可点击 markdown 链接 0 行**、完整路径 57 行、仅提及名字 233 行；
`openspec/changes/archive/` 占 234 行（历史文字记录，按「只增不改留档」本就
SHALL NOT 修改），活动 change 仅 1 行。必须同步的是**现行配置**
（`.codebuddy/` 29 行 + `CODEBUDDY.md`/`README.md`/`scripts` 3 行 + `docs/` 21 行）。
因此「归档引用失效」不构成结构演进的阻断理由；正确做法是
**归档冻结 + 旧路径留迁移提示页 + 同步现行配置**。

## What Changes

用户 2026-11-27 裁定：① 批 1 走「入口页 + 提示页」，不物理搬迁 73 篇；
② 批 2 移进 `docs/legacy/`，但老文档内容整理迁移消化到新文档后**该删除的就删除**，
只留有维护价值的；③ 分类法接受 5 类。按项目惯例开本 change 承载，
且规范 SHALL 挂到 `check_all.py` / `openspec/config.yaml` 强制执行点。

- 新增 `docs/README.md` 唯一总入口 + 5 类目录结构（见 design.md）。
- 新增 `scripts/ci/check_docs.py`（索引登记 / 死链 / 命名 / legacy 冻结 / front matter）
  并接入 `check_all.py`；同步 `openspec/config.yaml` 的 context 与 rules。
- `ss` 落点收敛为「单一入口页 + 旧路径迁移提示页」，归档一字不改。
- 历史文档先消化、再删除或降级进 `docs/legacy/`。
- 现行规则里「`ss` 不搬进 servers/ss/」「归档引用阻断迁移」的条款 SHALL 订正。

## Capabilities

### New Capabilities

- `docs-information-architecture`：定义总入口、5 类目录、front matter 状态、
  legacy 冻结、ss 单一入口与门禁强制点（S1–S4）。

### Modified Capabilities

无。

## Impact

- 文档：221 篇 md 中的历史 81 篇需逐篇判定「消化 / 降级 / 删除」；
  现行 131 篇按 5 类归位（多数只移动、不改内容）。
- 现行配置：`.codebuddy/rules/移植文档沉淀规则.md`、`doc-syncer.md`、
  两个 `scene-server-*` skill、`search_cpp_server.py`、`CODEBUDDY.md`、
  `README.md`、`docs/cppToJava/servers/00-索引.md` 的硬编码路径与条款。
- CI：`scripts/ci/check_all.py` 增第 10 步；`openspec/config.yaml` 增 context/rules。
- 归档 `openspec/changes/archive/` SHALL NOT 修改。
- C++ / Unity 目录只读，SHALL NOT 写入；协议线格式不涉及。

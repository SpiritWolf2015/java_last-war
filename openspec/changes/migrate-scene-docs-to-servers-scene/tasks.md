# Tasks：迁移 SceneServerAnalysis 文档到 servers 按服知识库

## 1. 实测与方案（已完成）

- [x] 1.1 实测 `SceneServerAnalysis/` 83 个文件、`servers/scene/` 2 个文件的现状
- [x] 1.2 实测行尾分布（MIXED 5 / CRLF 42 / LF 36）与全库引用面
- [x] 1.3 逐篇判定 8 篇跨服文档归属（4 central + 4 common），产出 design.md 分流清单
- [x] 1.4 用 AskUserQuestion 确认三项边界：仅目录改名保留 token ss、旧目录留提示页、按内容逐篇筛
- [x] 1.5 用 `openspec new change` 建立本 change 骨架

## 2. 物理迁移

- [x] 2.1 `git mv docs/cppToJava/servers/ss docs/cppToJava/servers/scene`
- [x] 2.2 `git mv` 9 篇主文档 + 65 篇 details + `01-SSBattle.h接口字典.md` 到 `servers/scene/`
- [x] 2.3 `git mv` 4 篇纯 CS/Central 文档到 `servers/central/details/`
- [x] 2.4 `git mv` 4 篇跨服公共文档到 `servers/common/details/`
- [x] 2.5 重写 `battle/SceneServerAnalysis/MIGRATION.md` 为指向新目录的提示页（只留此一篇）
- [x] 2.6 用 Python 按字节修正文档内路径引用（保持各文件真实行尾），归档不改

## 3. 索引重建

- [x] 3.1 重写 `servers/scene/00-索引.md`：唯一事实来源入口，登记全部主文档与 details
- [x] 3.2 更新 `servers/scene/details/00-索引与写作约定.md`：标注 8 篇已分流及新位置
- [x] 3.3 在 `servers/central/00-索引.md` 末尾追加 4 篇 details 登记
- [x] 3.4 在 `servers/common/00-索引.md` 末尾追加 4 篇 details 登记
- [x] 3.5 更新 `servers/00-服务器知识库索引与写作约定.md`：token→目录映射改为 scene、事实来源改为新目录
- [x] 3.6 更新 `docs/cppToJava/00-索引.md`、`docs/README.md`、`docs/topics/00-索引.md`、`README.md`、`CODEBUDDY.md`

## 4. 执行点同步（归档不改）

- [x] 4.1 `.codebuddy/rules/移植文档沉淀规则.md`、`.codebuddy/rules/线程归属与零额外加锁规则.md`
- [x] 4.2 `.codebuddy/agents/doc-syncer.md`
- [x] 4.3 两个 scene-server skill 的 SKILL.md / references / scripts
- [x] 4.4 `.codebuddy/workflows/porting-survey.js` 与 `.codebuddy/scripts/search_cpp_server.py`
- [x] 4.5 `openspec/config.yaml`、`openspec/specs/docs-information-architecture/spec.md`、`openspec/architecture-principles.md`
- [x] 4.6 `scripts/ci/check_docs.py` 的 S1 锚点、`scripts/ci/docs_baseline.txt` 存量快照重映射

## 5. 验证与提交

- [x] 5.1 `python scripts/ci/check_docs.py` → violations=0，S1 锚点正确，基线无 STALE
- [x] 5.2 `python scripts/ci/check_all.py` → 12 步全绿
- [x] 5.3 `openspec validate --changes --specs` → 通过
- [x] 5.4 全库 grep 实证：现行配置中旧路径零命中（归档与 MIGRATION.md 说明文字除外）
- [x] 5.5 `git status --short` 复核无 Java 源码改动，本地 commit（不 push）

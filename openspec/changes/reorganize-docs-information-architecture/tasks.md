# Tasks：reorganize-docs-information-architecture（实施阶段）

用户 2026-11-27 裁定：批 1 走「入口页 + 提示页」；批 2 移 `docs/legacy/` 且
消化后删除无维护价值文档；分类接受 5 类；SHALL 开 change 承载并挂
`check_all.py` / `openspec/config.yaml` 强制点。每批独立验证、独立本地 commit
（不 push），change 保持 ACTIVE 待用户手动 push 后归档。

## 0. 立规矩（批 0）

- [ ] 0.1 新增 `docs/README.md` 唯一总入口：5 类骨架 + `current/legacy/deprecated`
  三态图例 + 各类索引链接。
- [ ] 0.2 定 front matter 规范（`status` / `owner` / `token` / `updated`），
  新写或改到的文件必填，存量渐进；写进 `docs/README.md`。
- [ ] 0.3 新增 `scripts/ci/check_docs.py`（跨平台 Python，独立文件）：
  索引登记 / 死链 / 命名 / `legacy/` 冻结 / front matter 五项检查。
- [ ] 0.4 接入 `scripts/ci/check_all.py` 为第 10 步；`openspec/config.yaml` 的
  context 与 rules 注入文档约束（A10 / 规范强制点）。
- [ ] 0.5 补 `check_docs.py` 的自测（迷你 docs 树 fixture）：新增未登记索引、
  死链、legacy 新增、front matter 缺失四类违规 SHALL 被拦下。

### Scenario → 命名验收项/测试映射

| Scenario | 命名验收项 | 门禁 |
|---|---|---|
| S1 总入口与 5 类 | 0.1 / 3.2 | `check_docs.py#indexAndLayout` |
| S2 front matter 与索引登记 | 0.2 / 0.3 | `check_docs.py#frontmatterAndIndex` |
| S3 legacy 冻结与死链 | 0.3 / 2.3 | `check_docs.py#legacyFreezeAndLinks` |
| S4 真红拒绝门禁回退 | 4.2 真红 | `check_docs.py` 四个破坏点 |

## 1. 双轨收敛（批 1：入口页 + 提示页）

- [ ] 1.1 新增 `docs/cppToJava/servers/ss/00-索引.md` 单一入口页，指向
  `battle/SceneServerAnalysis/`（含 9 篇主文档 + 61 篇 details + `08` 对照表）。
- [ ] 1.2 在 `SceneServerAnalysis/` 加 `MIGRATION.md` 迁移提示页，说明
  「单一事实来源不变、导航入口归 servers/」。
- [ ] 1.3 同步现行配置约 34 行硬编码路径：`移植文档沉淀规则.md` token 表、
  `servers/00-索引.md:20,32-33` 条款、`doc-syncer.md`、
  `scene-server-cpp-java-migration/SKILL.md`、
  `scene-server-details-archivist/SKILL.md`、`search_cpp_server.py`、
  `CODEBUDDY.md`、`README.md`。
- [ ] 1.4 规则层订正：「归档历史引用 SHALL NOT 作为结构演进的阻断理由」；
  归档 `openspec/changes/archive/` SHALL 一字不改（实证 234 行历史文字）。

## 2. 历史消化与删除（批 2，用户裁定：该删就删）

- [ ] 2.1 **用户确认 21 篇删除清单**（design.md 已列全，含 2 篇需重点复核：
  `cpp/cppSrc/SSBattle.h接口分析.md`、`libVersion/VERSION_COMPATIBILITY.md`）。
- [ ] 2.2 逐篇复核 60 篇「有引用」历史文档，把有独特价值的内容
  （现行架构/端口/线程模型/启动时序/协议要点/C++ 语义结论）消化进
  `architecture/` / `runbooks/` / `topics/` / `cppToJava/servers/<token>/`。
- [ ] 2.3 更新所有指向被消化文档的引用（现行配置 + `docs/` 内交叉引用），
  SHALL NOT 留死链；归档引用保持原样。
- [ ] 2.4 `git rm` 21 篇（或多于 21 篇，以用户确认为准）无维护价值文档，
  SHALL NOT 移进 `legacy/`。
- [ ] 2.5 剩余有维护价值的历史文档移入 `docs/legacy/`，统一 front matter
  `status: legacy` + 过期横幅，SHALL NOT 作为设计依据。
- [ ] 2.6 `legacy/` 冻结由 `check_docs.py` 强制（新增即失败）。

## 3. 分类归位（批 3：5 类）

- [ ] 3.1 现行 131 篇按 `architecture/` / `runbooks/` / `topics/` /
  `cppToJava/` / `legacy/` 归位；多数只移动不改内容。
- [ ] 3.2 单文件目录（`cpp/cppSrc`、`fileEncode`、`libVersion`、`logger`、
  `nacos` 等）全部收进 `topics/`；文件名统一 `NN-主题-子主题.md`
  （沿用 `details/00-索引与写作约定.md` 的层级编号，SHALL NOT 另发明）。
- [ ] 3.3 每类建 `00-索引.md`，`docs/README.md` 汇总全部索引。

## 4. 全量回归与真红（批 4）

- [ ] 4.1 `python scripts/ci/check_all.py`（10 步）+ `openspec validate --changes`
  / `--specs` + `git diff --check` + 死链检查 0 违规 + legacy 冻结 0 新增。
- [ ] 4.2 真红：`check_docs.py` 四个破坏点（删索引登记 / 造死链 /
  legacy 新增 / front matter 缺失）SHALL 各自 FAIL，恢复后 GREEN。
- [ ] 4.3 逐批本地 commit（不 push），tasks 勾选并写入验证证据与 commit hash。

## 5. 【待确认】

- [ ] 5.1 21 篇删除清单的最终确认与 2 篇重点复核结论，SHALL 由用户拍板，
  AI SHALL NOT 凭引用计数自行删除。
- [ ] 5.2 无 C++ 语义变更，归档说明注明「不同步对应服务器知识库」。

## 验证步骤

```bash
python scripts/ci/check_docs.py
python scripts/ci/check_all.py
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 归档 `openspec/changes/archive/` SHALL NOT 修改（历史只增不改）。
- C++（`cpp_lastwar`）、Unity（`unity_lastwar`）、Linux 内核目录
  （`E:/learn/projects/linux/github/linux`）全程只读，SHALL NOT 写入。
- 新增脚本 SHALL 用跨平台 Python（脚本选型长期规则），SHALL NOT 用
  平台专用 shell；外部命令用列表形式、不经过 shell。
- 规范 SHALL 挂 `check_all.py` 第 10 步与 `openspec/config.yaml` context/rules，
  SHALL NOT 只留在文档里。
- 删除文件属不可逆动作，SHALL 在用户确认清单后执行；逐批本地 commit、
  不 push。

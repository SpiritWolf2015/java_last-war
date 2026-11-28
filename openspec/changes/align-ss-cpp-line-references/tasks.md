# Tasks：align-ss-cpp-line-references（文档订正阶段）

按 2026-11-28 实测的 C++ 原件行号，订正 ss 知识库两篇现行文档里成体系的行号漂移与
一处写反的校验顺序语义。`.openspec.yaml` 设 `skip_specs: true`（纯文档订正，无 spec 级
行为变更）。每阶段独立验证、独立本地 commit（不 push），change 保持 ACTIVE 待用户手动
push 后归档。C++（`cpp_lastwar`）与 Unity（`unity_lastwar`）只读；`.proto` 零改动。

## 0. 前置实证复核（已完成，只读）

- [x] 0.1 实测 `CSUserMgr_GCGuideMsg.cpp`（140 行）：map `:62-67`、已在战 `:69-73`、
  logic cfg `:75-79`、选路 `:80-84`、非 Free `:85-88`、Guide1 `:93-99`、
  Guide2 `:101-122`、AddBattleNum `:131`、8225 空实现 `:136-140`。
- [x] 0.2 实测 `CSBattleMgr_AskHandler.cpp`（371 行）：匹配 `:35-60`（成功 `:38-45`、
  失败 `:47-59` / 回包 `:56`）、房间 `:301-360`（选路 `:304`、取号 `:348`、
  Start `:352`、+1 `:353`、erase `:355`、失败 `:360`）；`:366` 属 `OnBattleRoomAbort`。
- [x] 0.3 实证校验顺序：已在战 `:69-73` 先于选路 `:80`，选路先于非 Free `:85-88`；
  `details/02:206` 原写「选路先于已在战」是反的。
- [x] 0.4 定位 ss 文档漂移清单：`details/02` 的 `:51-52 / :134 / :136 / :204-206 /
  :314-315` 与 `details/00-索引与写作约定.md:423`。
- [x] 0.5 模拟 `check_docs.py --changed <两文件>`：报 `FRONTMATTER_MISSING` × 2，
  索引登记与本地链接检查通过；实测 `details/02` 纯 LF、`00-索引` 纯 CRLF。
- [x] 0.6 复核归档目录与 change 名无冲突；活动列表已清空（两个旧 change 已归档）。
- [x] 0.7 全量扫描补充：确认同批偏移行号还出现在 `details/02` 的
  `:69-70 / :88 / :132-133 / :139-142 / :241 / :313 / :317 / :392 / :394-395 / :397`
  与 `00-索引` 的 `:255 / :428 / :429 / :437`，按用户「同批全订正」一并覆盖
  （见 design.md「全量扫描补充」）；其它 C++ / Java 文件行号不在本轮范围。

## 1. 订正 `details/02`（由 doc-syncer 执行，token=`ss`）

- [x] 1.1 按 design.md 实证表订正 `:51-52`（三入口 `GetMiniBattleNumSS()` 调用点：
  匹配 `:38` / 房间 `:304` / 引导 `:80`）、`:134`、`:136` 的旧行号。
- [x] 1.2 订正 `:204-206`（5.3 选路失败收敛表）：匹配失败回包改为 `:47-59`（回包
  `:56`），房间失败 `:291` → `:360`、erase `:286` → `:355`，引导失败 `:74-76` →
  `:80-84`；**并把 `:206` 的校验顺序改为实测结论**（已在战 `:69-73` → 选路 `:80-84`
  → 非 Free `:85-88`），SHALL NOT 保留「选路先于已在战」的反向描述。
- [x] 1.3 订正 `:314-315`（源码定位表）：房间 `:253-292` → `:301-360`、引导
  `:73 / :74-76 / :87-89 / :107-109 / :118` → `:80 / :80-84 / :93-99 / :101-122 / :131`，
  SHALL NOT 把 `:366`（`OnBattleRoomAbort`）混入选路失败分支。

## 2. 订正 `details/00-索引与写作约定.md`（由 doc-syncer 执行）

- [x] 2.1 订正 `:423` 的三入口调用点行号（匹配 `:31` → `:38`、房间 `:255` → `:304`、
  引导 `:73` → `:80`），保持该文档纯 CRLF 行尾。

## 3. 门禁配套与订正记录（由 doc-syncer 执行）

- [x] 3.1 两个改动文档补 front matter：`status: current` / `owner: lastwar-docs` /
  `token: ss` / `updated: 2026-11-28`；`details/02` 保持纯 LF、`00-索引` 保持纯 CRLF，
  均 UTF-8 无 BOM。
- [x] 3.2 两文档各追加「行号订正记录（2026-11-28）」小节，登记订正依据
  （C++ 原件绝对路径 + 实测行号）与前后对照，便于追溯；SHALL NOT 改写这两篇的其它
  结论，SHALL NOT 改 `docs_baseline.txt` / `docs_legacy_allowlist.txt`。
- [x] 3.3 复核 `check_docs.py` 的 `NOT_INDEXED` / `DEAD_LINK` / `NAMING` 三项不因改动
  新增违规（模拟结果显示这三项原本通过）。

## 4. 全量验证与门禁

- [x] 4.1 `python scripts/ci/check_docs.py` 直接跑（非 `--changed` 模拟）确认
  `violations=0`；`python scripts/ci/check_all.py` 10 步 ALL CHECKS PASSED。
- [x] 4.2 `openspec validate --changes` / `--specs` / `git diff --check`；两文档编码
  （UTF-8 无 BOM）与行尾（纯 LF / 纯 CRLF）复核；`.proto` 与归档目录零改动。
- [x] 4.3 逐条对比 design.md 实证表与订正后的文档，确认每个旧行号都被替换、
  无遗漏、无残留 `CSUserMgr_GCGuideMsg.cpp:73` / `:74-76` / `:77` 等同批旧值。

## 5. doc-syncer 复核、本地 commit 与收尾

- [x] 5.1 派 `doc-syncer`（`subagent_type: doc-syncer`），prompt SHALL 给出
  server token=`ss`、知识库目录 `docs/cppToJava/battle/SceneServerAnalysis/`、
  活动 change 目录、design.md 实证行号表、订正清单与 front matter / 行尾要求；
  主 agent 复核产出（git status + 逐行 diff + C++ 行号抽检）后提交。
- [x] 5.2 逐阶段本地 commit（不 push）：阶段 0-3（change 产物）、阶段 4-5
  （文档订正 + 验证证据）各自独立 commit；tasks.md 勾选并写入验证证据与 commit hash。
- [ ] 5.3 change 保持 ACTIVE，待用户手动 push 后按同一流程归档；【待确认】三项
  （旧行号来源、其余 73 篇未全库核对、不涉真机）保留未勾选，SHALL NOT 写成已闭环。

## 验证步骤

```bash
# docs 门禁（直接跑，含 self-test）
python scripts/ci/check_docs.py

# 全量
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"
python scripts/ci/check_all.py
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 只改 2 篇 ss 知识库 md；SHALL NOT 改 Java / proto / C++ / Unity / openspec 归档目录
  / `scripts/ci/` 清单。
- C++ 与 Unity 只读，引用一律绝对路径；协议线格式冻结。
- 纯文档订正，无 spec 级行为变更，`skip_specs: true` 零 delta 合法。
- 归档历史文字 SHALL NOT 因导航收敛或本订正被修改。

## 实施结果与验证证据（2026-11-28 实测）

- **逐处替换**：`doc-syncer` 用按字节读写脚本逐行内替换 + 每处 `assert count==1`，
  两篇文档共 66 处替换（A 53 / B 13）全部成功，覆盖 design.md「全量扫描补充」的
  全部同批引用；`:206` 校验顺序语义改正为「已在战 `:69-73` 先于选路 `:80-84`
  先于非 Free `:85-88`」，`:204` 匹配失败分支由 `:38-45`（成功分支）改为
  `:47-59`（回包 `:56`）。
- **门禁配套**：两文档补 front matter（`status: current` / `owner: lastwar-docs` /
  `token: ss` / `updated: 2026-11-28`），各追加「行号订正记录（2026-11-28）」小节
  （映射表 + 校验顺序 + 【待确认】3 条 + C++ 绝对路径）。
- **行尾 / 编码**：A 纯 LF（CR=0 / LF=729）、B 纯 CRLF（CR=815 / LF=815），
  均 UTF-8 无 BOM、无混合行尾；未整文件规范化（diff 相等块比 0.935 / 0.967）。
- **旧值残留**：正文区（订正记录之前）精确正则扫描 16 个旧行号模式全部 0 命中；
  订正记录里保留的旧值是前后对照，不计残留。
- **`python scripts/ci/check_docs.py`**：self-test 10 CASE 全 OK，
  `docs: baseline=103 legacy_allowed=5 violations=0`；
  `NOT_INDEXED` / `DEAD_LINK` / `NAMING` 零违规。
- **C++ 只读复核**：doc-syncer 以 `search_cpp_server.py --server cs` 与 Read 逐项
  复核两个 C++ 文件的全部实测行号，SCANNED FILES 非 0；主 agent 抽查
  `CSBattleMgr_AskHandler.cpp` 的 `:35/:38/:42-45/:47-59/:301/:304/:348-360` 与
  `CSUserMgr_GCGuideMsg.cpp` 的 `:69-73/:80-84/:85-88/:93-99/:101-122/:131`
  全部命中。
- **本地 commit（不 push）**：`ffed9c5c` 建 change 产物；本 commit 承载
  design/tasks 的范围补充、两篇文档订正与验证证据。
- **5.3 保留未勾**：change 保持 ACTIVE，待用户手动 push 后按同一流程归档；
  【待确认】3 条（旧行号来源未实证、其余 73 篇未全库核对、不涉真机）
  SHALL NOT 写成已闭环。

# Proposal：订正 ss 知识库引导战 / 房间建战入口的 C++ 行号引用

## Why

`docs/cppToJava/battle/SceneServerAnalysis/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`
与 `docs/cppToJava/battle/SceneServerAnalysis/details/00-索引与写作约定.md` 里，引导战
`AskCreateGuideBattle`、匹配 / 房间建战入口引用的 `CSUserMgr_GCGuideMsg.cpp` 与
`CSBattleMgr_AskHandler.cpp` 行号，是一套整体偏移的旧行号。2026-11-28 实施并归档
`port-cs-guide-battle-creation-entry` 时逐行实测 C++ 原件，发现：

- `CSUserMgr_GCGuideMsg.cpp`（实测 140 行）：选路 `GetMiniBattleNumSS()` 在 `:80`、
  失败回 `eEC_NullSceneServer` 在 `:80-84`、「已在战」校验在 `:69-73`、非 Free 校验在
  `:85-88`、Guide1 `:93-99`、Guide2 `:101-122`、`AddBattleNum(1)` `:131`。
  文档却记 `:73` / `:74-76` / `:77` / `:87-89` / `:107-109` / `:118`。
- `CSBattleMgr_AskHandler.cpp`（实测 371 行）：匹配 `OnBattleMached` `:35-60`、
  房间 `OnBattleRoomStart` `:301-360`（选路 `:304`、GenerateBattleID `:348`、
  失败 `return eEC_InvalidSSID` `:360`）、GenerateBattleID 匹配 `:42` / 房间 `:348`。
  文档却记 `:31` / `:253-292` / `:255` / `:291`。
- 更严重的是**语义写反**：`details/02:206` 写「`GetMiniBattleNumSS()` 在 `:73` 先于
  `:77` 的『用户已在战斗中』校验执行」。实测是「已在战」`:69-73` **先于**选路 `:80`，
  选路 `:80` **先于**非 Free `:85-88`，校验顺序结论相反，会误导后续移植的校验链实现。
- `details/02:204` 把匹配失败回 `eEC_NullSceneServer` 标成 `:38-45`，而实测 `:38-45`
  是**成功分支**，失败回包在 `:47-59`（回包 `:56`）。

这 73 篇是 ss 知识库的唯一事实来源、原地保留。错误行号与反了的校验顺序会让下次移植
重复考古、甚至照抄错的顺序，故 SHALL 按实证订正。

## What Changes

- 订正 `details/02` 中同一批 `CSUserMgr_GCGuideMsg.cpp` / `CSBattleMgr_AskHandler.cpp`
  行号引用（`:51-52`、`:134`、`:136`、`:204-206`、`:314-315`），并把 `:206` 的校验顺序
  改为实测结论。
- 订正 `details/00-索引与写作约定.md:423` 的同一套偏移行号。
- 两个被改动文档按 `docs-information-architecture` 补 front matter
  （`status: current` / `owner` / `token: ss` / `updated: 2026-11-28`），并各自追加
  「行号订正记录（2026-11-28）」小节登记订正依据与前后对照。
- 保持两文档原有行尾（`details/02` 纯 LF、`00-索引与写作约定.md` 纯 CRLF）与 UTF-8 无 BOM。

本 change **只改文档**：SHALL NOT 改 Java 代码、SHALL NOT 改 proto、SHALL NOT 写
C++ / Unity（只读）、SHALL NOT 改 `openspec/changes/archive/` 历史文字、SHALL NOT 改
`scripts/ci/docs_baseline.txt` / `docs_legacy_allowlist.txt`。

## Capabilities

无新增 capability。纯文档订正，无 spec 级行为变更，`.openspec.yaml` 设
`skip_specs: true`，零 delta 合法。

## Impact

- 受影响文档：2 篇 ss 知识库 md（见 What Changes）。
- 门禁：`scripts/ci/check_docs.py`（front matter / 索引登记 / 死链 / 命名）、
  `scripts/ci/check_all.py` 10 步、`openspec validate --changes` / `--specs`、
  `git diff --check`、编码与行尾复核。
- 按 `.codebuddy/rules/移植文档沉淀规则.md`：server token=`ss`，知识库目录
  `docs/cppToJava/battle/SceneServerAnalysis/`（73 篇原地保留，单一导航入口
  `servers/ss/00-索引.md`）；收尾 SHALL 派 `doc-syncer` 复核并回写，主 agent 复核后提交。
- change 实施完成后保持 ACTIVE，待用户手动 push 后按同一流程归档。

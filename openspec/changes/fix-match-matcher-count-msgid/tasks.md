# Tasks（匹配人数刷新消息 ID）

> 用户 2026-12-05 裁定：3 个独立 change、连续做完、不中途打断，可拆多个本地 commit，
> 最后各自归档；仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实测 C++/Java proto、两个匹配列表、客户端 case 130 与
      `TeamMatchSearchingWindow`（见 design 立项实测表）。
- [x] 0.2 用户裁定本轮拆分与 proto 范围（只补 `BattleMatcherCount` 的 default）。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 给 `common/src/main/proto/GSToGC.proto` 的 `BattleMatcherCount.msgid`
      补 `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`。
- [x] 1.2 `MatchListVsAI` / `MatchRoomNomal` 的 `BATTLE_MATCHER_COUNT_MSG_ID` 与
      `setMsgid` 改为 130，据实订正注释；`count` / `maxcount` 语义与下发时机不变。
- [x] 1.3 补定向测试与源码锁（回退到 0 即 FAIL）。

## 2. 收尾与归档

- [x] 2.1 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` 全绿。
- [x] 2.2 按 `cs` / `proto` token 派 `doc-syncer` 回写知识库，主 agent 复核后提交；
      据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 2.3 `openspec archive fix-match-matcher-count-msgid -y` 同步主 spec，
      归档产物本地 commit（不 push）。

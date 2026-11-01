## Why

上一轮 `align-cpp-recreate-match-on-orphan` 给「孤儿匹配战清除」补了玩家状态回收，
其中离线玩家分支同时调了 `MatchMgr.teamStopMatch(player)` 与 `MatchMgr.userRemoveTeam(player)`，
并在 delta spec 里承诺「该玩家 SHALL NOT 残留任何匹配队伍归属」。

本轮实测验证推翻了这个承诺的可行性：

1. **`MatchTeam` 确实仍在 `getAllTeamMap()` 里**（这点是对的）：`allTeamMap` 只在
   `userCreateTeam`（`MatchMgr.java:109` put、`:111` 失败回滚 remove）与 `userRemoveTeam` 解散时
   （`:167` remove）变动，**建战路径完全不动它**，所以孤儿清除时能查到玩家所属队伍。
2. **但 `userRemoveTeam` 必然被前置校验拒绝**：它要求 `BattleType == Match && BattleState == Wait`
   （`MatchMgr.java:155`，C++ `CMatchMgr.cpp:57-58`），而孤儿路径上玩家要么还在 `Play`、
   要么已被 `clear(2)` 成 `Free/Free` ⇒ 恒返回 false 并打一条 warn。
   **C++ 同样如此**：`OnFinish` 的步骤 ③ 已对所有玩家 `Clear(2)`（`CSBattle.cpp:249`），
   之后 `ReCreateMatch` 才调 `UserRemoveTeam`，同样被拒——靠 `:460`/`:461` 两条
   `Assert(type==Free && state==Free)` 印证终态就是 `Clear` 后的状态。
3. **`MatchTeam.removeOneUser` 也不可靠**：它首行 `if (inMatch) return false;`（`MatchTeam.java:169`），
   而匹配完成后队伍通常仍带 `inMatch` ⇒ 同样失败。

结论：离线玩家的「队伍归属」在 C++ 与 Java 两侧都是**尽力而为**，唯一确定生效的是状态清空。
因此本 change 做两件事：去掉那个恒定无效的 `userRemoveTeam` 调用（避免误导性 warn），
并把 spec 里那条不可实现的承诺改成可验证的表述。

## What Changes

- `BattleManager.recycleMatchPlayers` 的离线分支：只保留 `teamStopMatch`（尽力把队伍摘出匹配列表），
  **移除 `userRemoveTeam`**，并在注释中写明它为什么必然被拒（含 C++ 证据）。
- 修正 `orphan-battle-player-recycle` 的需求表述：离线玩家的队伍归属改为「尽力解除；
  队伍仍在匹配列表中时以战斗状态清空为准」，不再承诺必然无残留。
- 不改在线分支（回 `Match/Wait` 的行为不变，这条是真正生效的）。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `orphan-battle-player-recycle`：离线玩家的匹配队伍归属由「SHALL NOT 残留」改为
  「尽力解除，以战斗状态清空为准」——原表述在本系统与 C++ 中均不可实现。

## Impact

- **架构原则 A6**：行为与 C++ 实际语义（而非字面调用序列）保持一致。
- **受影响文件**：`central-server/.../battle/BattleManager.java`（删 1 行调用 + 补注释）；
  spec `openspec/specs/orphan-battle-player-recycle/spec.md`。
- **无行为回退**：离线玩家最终仍是 `Free/Free`（`clear(2)`），与 C++ 终态一致；
  只是不再产生一条恒定的拒绝 warn。
- **不涉及 C++ 语义以外的移植**；归档前按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`。

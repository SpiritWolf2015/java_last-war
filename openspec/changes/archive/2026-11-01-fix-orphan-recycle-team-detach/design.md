## Context

`align-cpp-recreate-match-on-orphan` 落地后，离线分支同时调用 `MatchMgr.teamStopMatch` 与
`MatchMgr.userRemoveTeam`，并在 spec 承诺「离线玩家 SHALL NOT 残留任何匹配队伍归属」。
本轮验证该承诺：

| 结论 | 证据 |
|---|---|
| `MatchTeam` 仍在 `getAllTeamMap()` | `MatchMgr.java:61` 的 `allTeamMap` 只在 `userCreateTeam`（`:109` put / `:111` 回滚 remove）与 `userRemoveTeam` 解散（`:167` remove）时变动；建战路径不触碰它 |
| `userRemoveTeam` 必然被拒 | `MatchMgr.java:155` 要求 `BattleType == Match && BattleState == Wait`（C++ `CMatchMgr.cpp:57-58`）；孤儿路径上玩家在 `Play` 或已被 `clear(2)` ⇒ 恒 false + warn |
| C++ 同样无效 | `OnFinish` 步骤 ③ 已对所有玩家 `Clear(2)`（`CSBattle.cpp:249`），之后 `ReCreateMatch` 才调 `UserRemoveTeam`；C++ 用 `:460`/`:461` 两条 Assert 印证终态是 `Free/Free` |
| `removeOneUser` 也不可靠 | `MatchTeam.java:169` 首行 `if (inMatch) return false;`，匹配完成后队伍通常仍带 `inMatch` |

## Goals / Non-Goals

**Goals:**

- 去掉恒定无效、只产生误导 warn 的 `userRemoveTeam` 调用。
- 把不可实现的 spec 承诺改成可验证的表述。

**Non-Goals:**

- 不为了让「解除队伍归属」必然成功而改造 `MatchTeam.inMatch` 语义（那是匹配域的独立议题）。
- 不改在线分支与状态清空行为。

## Decisions

**决策 1：移除 `userRemoveTeam`，保留 `teamStopMatch`。**
`teamStopMatch` 是「尽力把队伍摘出匹配列表」的合理动作且可能成功；`userRemoveTeam` 在本路径上
100% 被前置校验拒绝，保留它只会刷 warn 并让人误以为归属已解除。C++ 的实际终态也是 `Clear` 后的状态。

**决策 2：spec 改为「尽力解除 + 以状态清空为准」，而不是想办法强行解除。**
强行解除需要动 `inMatch` 与匹配列表的所有权语义，收益（一个当前几乎不发生的孤儿路径上的队伍残留）
远小于风险（改坏正常匹配流程）。按「缺依赖显式失败、不做静默降级」之外的另一条：
**不承诺做不到的事**，把口径写准。

## Risks / Trade-offs

- **[风险] 离线玩家理论上仍留在队伍里**：
  → 缓解：其战斗状态已 `clear(2)` 为 `Free/Free`，再次匹配时由匹配域的既有校验处理；
  且该场景只在多 SS + 对账差集非空时出现，当前几乎不发生。
- **[权衡] spec 放宽**：从「必然无残留」降为「尽力」——换来的是可验证、且与 C++ 实际行为一致。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只修正离线分支的一个无效调用与对应 spec 表述 |
| 2 | 扩展而非修改（OCP） | 触及 | 以 MODIFIED 修正既有需求，不新增能力 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 不触及 | — |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | — |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 与 C++ **实际行为**（而非字面调用序列）一致；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | — |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. `BattleManager` 离线分支移除 `userRemoveTeam`，补注释。
2. spec MODIFIED 同步。
3. 回归 + 归档 + 回写文档。
4. 回滚：回退 commit 即可。

## Open Questions

- 是否要让匹配域提供一个「强制移除队员（忽略 inMatch）」的能力，使离线玩家的归属必然解除？
  本 change 不实现；若将来多 SS 上线后确实观察到队伍残留，再评估。

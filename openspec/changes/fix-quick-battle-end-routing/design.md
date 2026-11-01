## Context

归档 `port-cpp-battle-finish-rules` 时，tasks 3.3「补 `AskQuickBattleEnd`（16412）GM 快速结束入口」
被记为已完成，但复核发现**只实现了处理方法、没有接消息路由**——该方法从网络不可达。

实施前实证：全库 `scene-server/src` 检索 `AskQuickBattleEnd | 16412`，除方法自身外零引用：
`VirtualThreadBattleMessageProcessor` 无 16412 分支、`ReportGCMsgHandler` 无 16412 分支。

C++ 原件：`SSBattleMgr_GCMsg.cpp:285-295` 的 `OnMsgFromGC_AskQuickBattleEnd` 由消息分发进入，
胜者 = 发起者英雄阵营，结束类型 `eBattleEnd_Guide_AskGoHall`。

## Goals / Non-Goals

**Goals:**

- 让 16412 从 Gate 入口真正可达，走到 `finishBattleById`。
- 补两条定向路由测试（Gate 入口 + battle 线程分发）锁住链路。

**Non-Goals:**

- 不改 C++ 结束规则本身（`battle-finish-rules` 的规则语义不变）。
- 不改动已存在的 `handleQuickBattleEnd` 业务实现（胜方 = 发起者英雄阵营已在其中）。

## Decisions

**决策 1：照既有战斗消息的接法补两层路由。**
其它战斗消息（如 16395）的接法是 `ReportGCMsgHandler` 分支 → `submitPlayerMessageByUser` →
`VirtualThreadBattleMessageProcessor` case → handler。16412 缺的正是这一段，照此补齐即可，不引入新机制。

**决策 2：两端都用 proto 枚举值而不是字面量 16412。**
注意枚举名是 `eMsgToSSFromGS_AskQuickBattleEnd`（不是 `eMsgToGSToSSFromGC_` 前缀）——本次实现时
先按 `GC` 前缀写错导致编译失败，已订正；`ReportGCMsgHandler` 里仍保留 `MSG_ID_ASK_QUICK_BATTLE_END = 16412`
常量与其它常量风格一致。

**决策 3：补测试而不是只补实现。**
这个缺陷正是因为「方法写了、没人调」而长期存在；只有入口级测试能防止再次退化。

## Risks / Trade-offs

- **[风险] 枚举命名不统一易写错**：`GCToSS.proto:38` 用的是 `eMsgToSSFromGS_` 前缀，
  而绝大多数战斗消息是 `eMsgToGSToSSFromGC_` 前缀。已通过编译与测试暴露并订正。
- **[风险] 快速结束入口开放后的误触**：属于 GM / 客户端主动结束路径，与 C++ 一致；
  若需要权限收敛属独立议题。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只补 16412 的路由 |
| 2 | 扩展而非修改（OCP） | 触及 | 只加分支与测试，不改既有处理逻辑 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 触及 | handler 只做解析 + 单行委托 |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | — |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 触及 | 16412 的归属唯一：`ReportGCMsgHandler` → battle 线程 → `handleQuickBattleEnd` |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 对齐 `SSBattleMgr_GCMsg.cpp:285-295`；无 C++ 语义变更，按规则第 4 节注明不同步 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议与消息 ID 不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. `ReportGCMsgHandler`：加常量 + case + `handleQuickBattleEnd(nsid, bytes, ctx)`。
2. `VirtualThreadBattleMessageProcessor`：加 case 调 `handleQuickBattleEnd(playerId)`。
3. 两条定向测试。
4. 全模块回归 + 归档。
5. 回滚：回退 commit 即可。

## Open Questions

- 快速结束是否需要权限/开关收敛（当前与 C++ 一致，任何客户端都可发）？

# Activate CentralServer battle full chain

## Why

前序归档 change `2026-11-26-wire-central-battlemanager-dependencies` 已完成
`BattleManager` 依赖接线与跨线程写入的 command 收口，并在其 `design.md` / `tasks.md`
的「越界登记」里明确：建战 / 结算 / 回滚全流程仍未激活，SHALL 另开 change。

2026-11-26 全库二次实证表明缺口不止于 `BattleManager`：匹配达成回调未注册、
SS 实例注册表恒空、battleId 发号器未共享单实例、进程级对象工厂全库零调用，
以及 `BattleManager` / `BattleSettlementService` 自身的业务依赖仍全为 null。
激活的是从未在生产跑过的「登录 → 匹配 → 建战 → 选英雄 → 加载 → 移动 / 技能 → 结算」
链路，属高风险行为变更，SHALL 单独评估、单独真机验证，SHALL NOT 与已归档的接线 change 混批。

按用户 2026-11-26 裁定，本轮**只建登记态 change**：把实证盘点与设计口径落盘，
不写任何 Java 代码，保持 ACTIVE 待后续排期。

## 实证证据（2026-11-26，全库二次盘点）

| 类别 | 实证位置 | 现状 |
|---|---|---|
| `MatchmakingService` 7 个字段零注入 | `:60` / `:70-72` / `:434-438` | `battleIdGenerator` 使 `createBattle` 首句 NPE；`matchMgr` 使 `init()` 不注册 `setMatchedHandler`；`userStatusService` / `mapLogicCfgManager` / `centralServerConnector` / `sceneServerRegistry` / `heroOwnershipService` 全为 null |
| `defaultGateServerId` 默认 0 | `MatchmakingService.java:47` / `:644` / `:675` | 配置真值为 `common/src/main/resources/ServerConfig.xml:25 <gate.server.id>1</gate.server.id>`，`SsAskRegisteHandler.BASE_GS_ID=1` 硬编码呼应 |
| `BattleManager` 6 个业务依赖零注入 | `BattleManager.java:28-49` | `config` / `userService` / `battleSettlementService` / `battleIdGenerator` / `sceneServerRegistry` / `matchMgr` 全为 null，结算 / 回滚 / 回收即使被调用也空转 |
| `CentralMiscConfiguration` 零调用 | 全库 Grep 仅命中类声明自身 | 死工厂，含 `sceneServerRegistry()` `:49` / `heroOwnershipService()` `:77` / `matchMgr()` `:90` |
| `SsAskRegisteHandler.sceneServerRegistry` 零注入 | `SsAskRegisteHandler.java:27` / `:61` | SS 注册永不写表 → `hasInstances()` 恒 false → 建战恒走 legacy `trySendMsg` 分支 |
| `BattleSettlementService` 4 个字段零注入 | `BattleSettlementService.java:64-70` | `userStatusService` / `questManager` / `battleAchievementFacade` / `battleRewardProperties` 全为 null |
| `BattleIdGenerator` 未共享 | `CentralRuntimeBootstrap.java:214` | 只 `new` 一次注入对账服务；`MatchmakingService` / `BattleManager` 的字段仍 null，违反 A7 单点发号 |
| 未构造对象 | `JdbcUserHeroRepository` / `MatchAiFillWaitConfig` / `BattleSettlementService` / `BattleRewardProperties` | 生产装配零构造 |

运行日志佐证（前序 change 0 章复核）：`logs/central-server*.log` 里
`BATTLE_FLOW` / `BATTLE_FINISH` / `Async state timeout` / `Cleaning up expired battle`
全部 0 命中，`BattleManager destroyed` 有命中（进程启动过但建战 / 结算流程从未激活）。

## What Changes

- 登记建战全链路激活的完整缺口清单与实施顺序（分阶段任务），不产生代码变更。
- 明确 2026-11-26 用户裁定的实施口径：删除零调用死工厂、C++ 语义对齐纳入本 change
  （SHALL NOT 另开 change）。
- 明确本 change 在「登记态」阶段 `skip_specs: true`；进入实施阶段 SHALL 先移除
  `skip_specs: true` 并补齐 C++ 语义对齐的 spec delta，再动 Java 代码。
- 不改变任何现有 spec 契约、不新增 Java / 配置 / 知识库文档内容。

## Capabilities

登记态无新增 capability（`skip_specs: true`，零 delta）。实施阶段 SHALL 为
「匹配节拍对齐」与「GSID 单一来源」补 spec delta，详见 `design.md`
「实施阶段前置动作」。

## Impact

- 仅新增 `openspec/changes/activate-battle-full-chain/` 四个产物文件；
  生产代码、配置、测试零改动。
- 涉及的架构原则：A2（无 Spring / 编译期图）、A4（无静默降级）、A6（无死代码）、
  A7（battleId 单点发号）、A9（C++ 原件只读）、A10（一文件一主体 / 禁 lambda）。
- 有意偏差：本轮不做 C++ 考古、不写真机联调结论，按 `design.md` 的【待确认】登记；
  理由是用户裁定「只建登记态 change」，实施阶段再补。此偏差列在 Impact 而非静默略过。
- 真机 robot-client 全流程联调 AI 无法代跑，SHALL 留【待确认】并由人工执行。

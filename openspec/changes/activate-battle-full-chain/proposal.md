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
不写任何 Java 代码，保持 ACTIVE 待后续排期；2026-11-27 用户裁定进入实施阶段，
按 `tasks.md` 分阶段落地，每阶段独立验证、独立本地 commit（不 push）。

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

- 登记建战全链路激活的完整缺口清单与实施顺序（分阶段任务）；2026-11-26 登记态阶段
  不产生代码变更，2026-11-27 起按用户裁定进入实施阶段，按 `tasks.md` 逐阶段落地。
- 明确 2026-11-26 用户裁定的实施口径：删除零调用死工厂、C++ 语义对齐纳入本 change
  （SHALL NOT 另开 change）。
- `skip_specs: true` 已在实施阶段前置动作移除；本 change 以两条 spec delta
  （匹配节拍对齐、GSID 单一来源）承载 C++ 语义对齐结论，每个 Scenario 在 `tasks.md`
  有对应命名验收项与语义锁测试。
- 激活「登录 → 匹配 → 建战 → 选英雄 → 加载 → 移动 / 技能 → 结算」链路：补齐进程级对象
  构造、字段注入、battleId 单点发号与 GSID 单一来源，并按 C++ 实证收敛匹配节拍。
- C++ 实证结论（2026-11-27）：`c_matcherDelay = 100` 且 C++ 只有单个匹配判定定时器；
  GSID 基准在 C++ 是 `CSKernelCfg.xml` 的 `GSBaseIndex`（30000）单一配置来源，
  Java 单 Gate 部署下对应 `ServerConfig.xml` 的 `gate.server.id`（1）；两者数值差异属
  部署形态差异，Java 内部链路自洽（详见 `design.md`「C++ 语义实证结论」）。
- 真机 robot-client 全流程联调 AI 无法代跑，保留 `tasks.md` 8.1 未勾选与【待确认】；
  SHALL NOT 写成「全链路已激活」。

## Capabilities

实施阶段新增两条 capability（登记态 `skip_specs: true` 已移除）：

- `specs/match-cadence-alignment/spec.md`：匹配节拍对齐 requirement（S1 / S2）。
- `specs/gsid-single-source/spec.md`：GSID 单一来源 requirement（S3 / S4）。

每个 Scenario SHALL 在 `tasks.md` 有对应命名验收项与语义锁测试（见「Scenario →
命名验收项/测试映射」），SHALL NOT 留下无测试的 Scenario。

## Impact

- 登记态仅新增 `openspec/changes/activate-battle-full-chain/` 四个产物文件；
  2026-11-27 起进入实施阶段，改动落在 `central-server`（装配 / service / battle /
  handler / config / global）、`openspec/changes/activate-battle-full-chain/specs/`、
  `central-server/src/test` 与 `docs/cppToJava/servers/central/`。
- 涉及的架构原则：A2（无 Spring / 编译期图）、A4（无静默降级）、A5（路由唯一归属）、
  A6（无死代码）、A7（battleId 单点发号）、A8（线格式 / 配置单一来源）、
  A9（C++ 原件只读）、A10（一文件一主体 / 禁 lambda）。
- 有意偏差：C++ 考古结论（节拍 100ms、GSID 基准单一来源）已纳入本 change 的 spec delta
  与 `design.md`，不另开 change；`ProcessMatchingTask`（C++ 无对应的自造队列）与
  `CentralBattleConfiguration`（零调用死工厂）按 A6 另开 change 登记，本轮不静默扩范围。
  按 `openspec/config.yaml` 的 Impact 规则在此显式列出。
- 真机 robot-client 全流程联调 AI 无法代跑，SHALL 留 `tasks.md` 8.1 未勾选与【待确认】，
  由人工执行；SHALL NOT 写成「全链路已激活」。

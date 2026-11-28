# Proposal：补齐 CS 引导战建战入口（GUIDE1 / GUIDE2）

## Why

`align-battle-id-generator-single-owner` 把 `BattleIdGenerator` 从 `AtomicLong` 降级为普通
`long`，依据是「所有生产发号路径收口到全局 actor 单线程」。该 change 的 tasks.md 6.1 与
`audit-guide-battle-cs-entry-id-ownership` 的评估结论都留了同一个前置条件：**未来补引导战
CS 建战入口时，SHALL 复核所有发号入口仍收口到全局 actor**，否则普通 `long` 前自增非原子，
会发出重复的跨进程 battleId。

C++ 原件里引导战确实由 CS 建战、且与匹配 / 房间共用同一个 `GenerateBattleID()`；Java
`central-server` 至今没有这条入口。本 change 按评估结论 2.1~2.8 把入口补齐，并把 6.1 的
【待确认】转成可判定、可回归的语义锁。

评估阶段另有一处实证缺口，本 change 一并补齐：客户端的 `AskGuideBattle`(8240) 需经
GateServer 的 `ReportGCMsg`(8195) 包装转发到 CS，而 GS 的 `@GcForward` 白名单与
`GateServerDeserializerConfig` 都没有 8240，当前请求根本到不了 CS。

## What Changes

本 change 是**实施型**（无 `skip_specs`），按 C++ `CCSBattleMgr::AskCreateGuideBattle` 完整
复刻建战链，SHALL NOT 改动任何 `.proto` 字段与 msgId（A8）：

1. GS 侧：`CentralMessageForwarder` 的 `@GcForward` 补 8240；`GateServerDeserializerConfig`
   补 `GCToCS.AskCSCreateGuideBattle` 的反序列化器，使 8240 可被解析并转发。
2. CS 入口：`ReportGCMsgHandler` 增 `othermsgid == 8240` 分支，只做反序列化与身份解析，
   把建战封装成具名 `Runnable` 命令经 `commandSink` 投递全局 actor（照
   `SyncAllBattleInfoHandler` → `SyncAllBattleInfoCommand` 范例）。
3. CS 建战服务：新增 `GuideBattleCreationService`，对齐 C++ 校验链（mapId / 已在战 /
   `GetMapLogicCfg` / `GetMiniBattleNumSS` / `BattleType == Free`）、`ntype` 的 First /
   Second 两分支、Guide2 按 `PlayerModel` 补 AI、`battleIdGenerator.next()`、
   `CSToSS.CreateBattle`（`battletype=Guide1|Guide2`）下发、`BattleBaseInfo` /
   `BattleSeatPosInfo` 下发、玩家状态推进与 SS 承载计数、失败回 `AskRet`。
4. 语义锁与行为测试：`GuideBattleEntryContractTest` / `GuideBattleCreationServiceTest` /
   `GuideBattleForwardingContractTest`，断言生产 `next()` 调用点收口全局 actor、入口无
   直接取号、GS 白名单与反序列化器就绪、协议冻结、两分支与校验链行为。
5. 文档：按 `.codebuddy/rules/移植文档沉淀规则.md` 以 token=`cs` 回写
   `docs/cppToJava/servers/central/`（tasks 全勾选后、归档前派 `doc-syncer`）。

## Capabilities

- `cs-guide-battle-creation-entry`（新增）：引导战 CS 建战入口的可观察行为。

## Impact

- 触及约束：A2（编译期 DI 图 / 显式装配，无 `getInstance()` / 容器反查）、A5（消息路由
  唯一归属，8240 只经 GS 8195 一条入口）、A6（完整复刻 C++、不留死代码）、A7（battleId
  单点发号，复用同一 `BattleIdGenerator`）、A8（协议线格式冻结）、A9（C++ / Unity 只读）、
  A10（一文件一主体、禁 lambda / 匿名类 / 方法引用 / enum-switch）。
- **与评估 change 字面 2.1/2.2 的偏差（只增不改，评估归档文字不动）**：评估写的是
  「在 `CentralServerDeserializerConfig` 补 8240 反序列化器 + 新建 `@MessageHandler(8240)`」。
  实证发现 8240 是 GC 消息、经 GS 用 `ReportGCMsg`(8195) 包装转发，CS 两个 Netty 端口
  收到的外层 msgId 恒为 8195、从不直接收 8240；按字面新建 handler 会永不触发（死代码），
  且 `checkMissingDeserializers()` 会强推无意义的 8240 反序列化器。故反序列化器落在
  **gate-server** 的 `GateServerDeserializerConfig`，CS 入口落在 `ReportGCMsgHandler` 的
  `othermsgid` 分支。理由与实证详见 `design.md`。
- 结构变更（新增类、新增 `configure` 方法、修改 `@GcForward` 注解值、`implements`）按
  停服更新发布，SHALL NOT 走 JVM 热更 patch（A10 / `JVM热更友好编码规范.md`）。
- 2.6 的 `NotifySSGuideBattleEnd`(16434)、`UpdateGuideBattleStep`(8231)、
  `CSGuideBattle::CaculateResult` / `GuideAward` 奖励，以及 3.1 Unity 真机全流程，Java /
  C++ 消费口径为零或不闭环，保留【待确认】，SHALL NOT 写成「已闭环」。
- C++（`cpp_lastwar`）与 Unity（`unity_lastwar`）只读，引用一律绝对路径。

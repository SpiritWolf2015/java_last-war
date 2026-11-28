# Tasks：audit-guide-battle-cs-entry-id-ownership（评估阶段）

本 change 只读评估 `align-battle-id-generator-single-owner` tasks.md 6.1 的
【待确认】项（`.openspec.yaml` 设 `skip_specs: true`），SHALL NOT 补代码、
SHALL NOT 改协议、SHALL NOT 动 `BattleIdGenerator`。第 0-1 章为本轮已完成的
评估工作，第 2 章为后续实施待用户裁定，第 3 章为真机【待确认】。

## 0. C++ 与 Java 只读实证（本轮完成）

- [x] 0.1 考古 C++ 引导战消息注册（`CSBattleMgr.cpp:456-457`）、声明
  （`CSBattleMgr.h:48/62/98`）、handler（`CSUserMgr_GCGuideMsg.cpp:19/29`）。
- [x] 0.2 考古 `AskCreateGuideBattle`（`CSUserMgr_GCGuideMsg.cpp:60-133`）：
  校验链、`GetMiniBattleNumSS()` 选路、Guide1 / Guide2 两分支、
  AI 补位、`m_cAllBattleMap` 插入、`AddBattleNum(1)`。
- [x] 0.3 实证匹配 `:42` / 房间 `:348` / 引导 `:97`、`:119` 四处共用
  `GenerateBattleID()`，C++ 无并发保护（CS 主线程串行）。
- [x] 0.4 复核协议已定义：`GCToCS.proto:42`（8240）、`:185`
  `AskCSCreateGuideBattle`；`CSToSS.proto:54`（16434）；`SSToCS.proto:47`（8231）。
- [x] 0.5 全库 Java 检索 `AskCSCreateGuideBattle` / `AskGuideBattle` / `8240`
  零命中；只有 `BattleType.java:15,17` 的 `Guide1` / `Guide2` 枚举。
- [x] 0.6 复核现有 command 通道：`CentralRuntimeBootstrap.java:297-300`
  注入 `commandSink` 给 3 个 handler；`SyncAllBattleInfoHandler` →
  `SyncAllBattleInfoCommand` → `ActorCommandSink.java:19` → `globalActor.submit`。

## 1. 评估结论（本轮完成）

- [x] 1.1 判定风险：新 handler 若在连接虚拟线程直调 `next()`，会与全局
  actor 的 100ms 匹配判定并发，普通 `long` 可能发重复 battleId。
- [x] 1.2 登记硬约束：复用同一个 `BattleIdGenerator`；handler 只做反序列化
  与校验，建战封装成具名 `Runnable` 命令经 `commandSink` 投递全局 actor；
  `next()` / `BattleManager` 写入 / `CreateBattle` 下发 SHALL 全在命令内。
- [x] 1.3 登记协议冻结（A8）与语义锁要求（生产 `next()` 调用点只出现在
  全局 actor 可达路径）。

## 2. 后续实施【待裁定，全部保留未勾选】

- [ ] 2.1 补 `AskCSCreateGuideBattle` 的 `@MessageDeserializer` 并在
  `CentralServerDeserializerConfig` 注册；复核 `checkMissingDeserializers()` 无
  `[CONFIG ERROR]`。
- [ ] 2.2 新增 `AskGuideBattleHandler`（`@MessageHandler`，msgId 8240）：
  只做反序列化 + mapId / ntype / 玩家状态 / 身份校验，SHALL NOT 直接取号或
  写战斗状态。
- [ ] 2.3 新增具名 `GuideBattleCommand implements Runnable`（一文件一主体、
  禁 lambda / 匿名类 / enum-switch，A10），由 `commandSink.accept(...)` 投递。
- [ ] 2.4 新增建战服务（对齐 C++ `AskCreateGuideBattle`）：map 校验、
  `BattleType` / 已在战检查、SS 最小负载选路、Guide1 / Guide2 两分支、
  Guide2 的 AI 补位、`battleIdGenerator.next()`、`CSToSS::CreateBattle` 下发。
- [ ] 2.5 补语义锁测试：源码检查生产 `next()` 调用点收口、新 handler 不含
  直接 `next()`；破坏点 SHALL 令测试 FAIL 并字节级恢复后 GREEN。
- [ ] 2.6 复核 `NotifySSGuideBattleEnd`（16434）在 SS 侧的消费口径，以及
  `UpGuideBattleStep`（8231）与 `CSGuideBattle::CaculateResult` 奖励配置对齐；
  零消费项留【待确认】，SHALL NOT 写成已闭环。
- [ ] 2.7 定向回归 + `mvn clean test` + `python scripts/ci/check_all.py` +
  `openspec validate` + `git diff --check`；逐阶段本地 commit（不 push）。
- [ ] 2.8 tasks 全部勾选后、归档前派 `doc-syncer`（token=`cs`）回写
  `docs/cppToJava/servers/central/`，主 agent 复核后提交（规则 1-3）。

### 后续实施结果（2026-11-28，只增不改）

第 2 章 2.1~2.8 已由独立实施型 change `port-cs-guide-battle-creation-entry`
（2026-11-28 已归档）落实。本评估 change 按 proposal「SHALL NOT 混批」保持 2.x
未勾选、不补代码：

- 2.1 / 2.2 **按实证否决字面**：8240 是 GC 消息，经 GS `GSToCS.ReportGCMsg`(8195)
  的 `othermsgid` 包装转发到 CS，CS 外层 msgId 恒为 8195、从不直接收 8240；
  按字面在 `CentralServerDeserializerConfig` 补反序列化器 / 新建
  `@MessageHandler(8240)` 会永不触发＝死代码。实际落点为 GS 侧
  `CentralMessageForwarder.@GcForward` 补 8240 +
  `GateServerDeserializerConfig` 补 `AskCSCreateGuideBattle` 反序列化器，
  CS 侧 `ReportGCMsgHandler` 按 `othermsgid==8240` 分发。偏差只在实施 change 登记，
  本文件 2.1 / 2.2 原文按「只增不改」不动。
- 2.3 / 2.4 / 2.5 / 2.7 / 2.8 已由该 change 的 `GuideBattleCommand`、
  `GuideBattleCreationService`、S1–S6 语义锁与行为测试、全量回归与真红、
  doc-syncer 回写 `cs` / `gs` 知识库完成。
- 2.6 零消费项（16434 / 8231 / `GuideAward`）与 3.1 Unity 真机全流程
  **仍保留【待确认】**，SHALL NOT 写成已闭环。

## 3. 真机联调【待确认】

- [ ] 3.1 Unity 真机引导战 GUIDE1 / GUIDE2 全流程（建战 → 选英雄 →
  加载 → 移动/技能 → 结算奖励）与运行日志实证；AI 无法代跑，保留未勾选，
  SHALL NOT 写成「全链路已验证」。

## 验证步骤（评估阶段，只读）

```bash
# C++ 侧只读检索（skill 脚本）
python .codebuddy/scripts/search_cpp_server.py AskCreateGuideBattle --server cs
# Java 侧缺口复核
grep -rn "AskCSCreateGuideBattle\|AskGuideBattle\|8240" --include=*.java .
openspec validate --changes
```

## 约束

- C++（`cpp_lastwar`）与 Unity（`unity_lastwar`）目录只读，SHALL NOT 写入；
  引用 C++ 一律绝对路径。
- 协议线格式冻结（A8）：SHALL NOT 改动 `GCToCS.proto` / `CSToSS.proto` /
  `SSToCS.proto` 的字段与 msgId。
- SHALL NOT 新建第二个 battleId 发号器、SHALL NOT 引入 `getInstance()` /
  容器反查 / 反射字段注入（A2 / A7）。
- 新增 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 /
  匿名类 / enum-switch（A10）；结构变更按停服更新发布。
- 无 C++ 语义变更以外的代码改动不适用；本 change 的 C++ 结论按
  `移植文档沉淀规则.md` 在实施/归档阶段回写 `cs` 知识库。

# Spec Delta

## ADDED Requirements

### Requirement: 引导战单位死亡 SHALL 按 C++ 条件下发 301 击杀表现

引导战内单位死亡 SHALL 仅在「死者是英雄且击杀者是英雄」或「死者是建筑 NPC」时组 `GSToGC.GuideKillsInfo`(301)，`guid` SHALL 为击杀者 objGuid、`npctype` SHALL 为死者对象类型编码，并 SHALL 下发给战斗内真人玩家；其它死亡情形 SHALL 零下发。

#### Scenario: S29 英雄击杀英雄与建筑击毁 SHALL 下发 301

- **WHEN** 引导战中英雄 A 击杀英雄 B，以及一枚建筑 NPC 被击毁
- **THEN** 两种情形 SHALL 各下发一条 `othermsgid=301` 的 `GuideKillsInfo`，`guid` 为击杀者 objGuid、`npctype` 为死者对象类型编码；下发目标 SHALL 为战斗内真人玩家集合

#### Scenario: S30 非引导战与不满足条件的死亡 SHALL NOT 下发 301

- **WHEN** 非引导战发生英雄击杀英雄，或引导战中士兵/野怪死亡、击杀者为 NPC 且死者为英雄
- **THEN** SHALL 零下发 `othermsgid=301` 的消息，既有死亡广播与复活通知 SHALL 不受影响

### Requirement: 8226 消费侧 SHALL 按 guid 依次下发 finish 与 waiting 双状态

`SSToCS.AskUserGoHall`(8226) SHALL 有且仅有一个 CS 侧认领者，按 `guid` 解析玩家后 SHALL 依次下发 `GSToGC.BattleStateChange{state=finish}` 与 `{state=waiting}`，并 SHALL 经具名命令投递全局 actor；`guid` 无效或未绑定 nsid SHALL 静默跳过且 SHALL NOT 下发。

#### Scenario: S31 有效 guid SHALL 下发两条连续状态

- **WHEN** 一条 `guid` 有效且能解析到 nsid 的 8226 消息到达 CS
- **THEN** SHALL 经既有 GS 转发消息（24581）依次下发两条 `othermsgid=10` 的 `BattleStateChange`，state 依次为 finish 与 waiting，且 SHALL NOT 产生第三条状态消息

#### Scenario: S32 非法 guid SHALL 静默跳过

- **WHEN** 8226 消息缺失 `guid`、`guid<=0`，或 `guid` 无法解析到 nsid
- **THEN** SHALL NOT 下发任何 `BattleStateChange`，SHALL NOT 抛异常到连接线程，SHALL NOT 写入任何运行态

### Requirement: 引导回大厅线格式 SHALL 按 C++ 数值组包且五个 proto SHALL 零改动

C++ / Unity `BattleState`（`waiting=1`、`finish=5`）与 Java `GSToGC.proto` 的 `BattleState` 数值错位时，8226 消费侧 SHALL 按 C++ / Unity 线格式数值组包，常量 SHALL 集中到 `XxxConsts`；五个 `.proto` 文件 SHALL 零改动，SHALL NOT 修改 Java 既有 `BattleStateChange` 广播的口径。

#### Scenario: S33 状态数值 SHALL 对齐 C++ 与 Unity 线格式

- **WHEN** 复核 8226 消费侧组包常量、C++ `ThirdFunc/ProtoFile/GSToGC.proto:882-890` 与 Unity `Assets/ProtobuMsg/GSToGC.cs:8128-8140`
- **THEN** finish SHALL 取数值 5、waiting SHALL 取数值 1，常量 SHALL 落在 `GuideProgressConsts` 而非业务类内；Java proto 的 `BattleState.finish_VALUE=4` SHALL NOT 被用于 8226 消费侧

#### Scenario: S34 协议冻结与既有广播 SHALL 保持

- **WHEN** 复核本 change 的 `.proto` 差异与 `BattleService.broadcastBattleStateChange` / `BattleReconnectAssembler.buildBattleStateChange` 源码
- **THEN** 五个 `.proto` SHALL 零改动，既有广播 SHALL 保持 Java proto 枚举口径不变；在任意 `.proto` 追加字段 SHALL 令语义锁测试 FAIL

### Requirement: 新增结束链 SHALL 归属唯一 owner 线程且死协议 SHALL NOT 照抄

301 判定与组包 SHALL 在 battle actor 线程内由 `@BattleScope` 编译期图构造的 service 承接，8226 消费 SHALL 归属全局 actor；SHALL NOT 由 `new` 产生战斗内层次实例，SHALL NOT 新增加锁 / 并发容器 / `volatile`，SHALL NOT 补 8226 发送侧、16434、16407、8225 空实现与 `CompSSGuideBattle` 零调用点。

#### Scenario: S35 战斗内 service SHALL 由编译期图构造且线程归属不变

- **WHEN** 复核新增 301 service 的构造点与 `UnitBroadcastListener.onDead` 的委托路径
- **THEN** 该 service SHALL 声明 `@BattleScope` 与恰好一个 `InBattleService` 契约、经 `@Inject` 构造器注入，SHALL NOT 出现在任何 `new` 表达式中；`onDead` SHALL 只做单行委托

#### Scenario: S36 零死代码与语义锁 SHALL 保持

- **WHEN** 复核生产源码对 8226 发送调用、16434、`AskUpdateGuideStep`(8225)、`GuideJumpToHall`(16407) 的引用并做真红注入
- **THEN** 生产源码 SHALL NOT 出现上述发送调用；把 301 判定上移出 battle actor、把 8226 状态下发留在连接线程、或给 `.proto` 追加字段 SHALL 分别令对应语义锁测试 FAIL

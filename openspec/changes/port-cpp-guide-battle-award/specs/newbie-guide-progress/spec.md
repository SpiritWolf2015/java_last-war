# Spec Delta

## ADDED Requirements

### Requirement: 引导战结算 SHALL 按战斗类型分流且 SHALL NOT 走泛型结算

`SSToCS.FinishBattle` 结算 SHALL 在 battleType=Guide1 时由引导专属结算承接，泛型结算的战绩、胜负、首胜、成就与任务分发 SHALL NOT 被执行；其它战斗类型 SHALL 继续既有泛型结算主链。

#### Scenario: S21 Guide1 SHALL 分流到专属结算

- **WHEN** 一场 battleType=Guide1 的战斗上报 FinishBattle，以及一场 battleType=Match 的战斗上报 FinishBattle
- **THEN** Guide1 SHALL 只调用引导专属结算且泛型结算 SHALL 零调用；Match SHALL 继续泛型结算主链，引导专属结算 SHALL 零调用

#### Scenario: S22 专属结算 SHALL 不需要结算界面

- **WHEN** Guide1 战斗结算完成
- **THEN** SHALL NOT 产生泛型战绩广播 / 成就分发 / 任务进度更新 / 首胜奖励；战斗状态清理与 FinishBattleResponse SHALL 照既有主链执行

### Requirement: 引导奖励 SHALL 按 mapId 取配置且已完成任务 SHALL 跳过

奖励配置 SHALL 从独立的 `CS_Award.xml` 按 mapId 查表，字段与 C++ `CSGuideAward` 一致；玩家已完成配置的 taskId 或教学已结束时 SHALL 跳过该玩家的奖励发放与进度推进。

#### Scenario: S23 配置 SHALL 按 mapId 加载七字段

- **WHEN** 加载 `CS_Award.xml`（`info mapid=1000`，`id=1001`、`cp=2540`、`exp=150`，其余为 0）
- **THEN** 按 mapId=1000 SHALL 取到 taskId=1001、gold=2540、exp=150 且 diamond / heroid / runeid / skinid 为 0 的配置；未登记的 mapId SHALL 取到全零配置而非抛异常

#### Scenario: S24 已完成任务 SHALL 跳过结算

- **WHEN** 玩家进度串已含配置 taskId=1001，或进度串已含 `ok` 时触发引导战结算
- **THEN** 两种情形 SHALL 各自跳过该玩家，SHALL NOT 改资源、SHALL NOT 下发 302、SHALL NOT 推进进度或重下发 300

### Requirement: 奖励 SHALL 逐项发放且仅在有可展示奖励时下发 302

`gold` / `diamond` / `exp` / `heroid` SHALL 逐项累加到玩家资源，非零的 gold / diamond / heroid SHALL 填入 `GSToGC.GuideAward.awardlist` 对应类型；仅当存在可展示奖励时 SHALL 经既有 GS 转发消息下发 `othermsgid=302`。

#### Scenario: S25 资源与 awardlist SHALL 逐项对齐

- **WHEN** mapId=1000 配置（gold=2540、exp=150、heroid=60001）对一名玩家结算
- **THEN** 玩家 gold SHALL 增加 2540、exp SHALL 增加 150、`gameuser_hero` SHALL 新增一条永久英雄 60001；`GuideAward` SHALL 含 `type_gold=1, idxn=2540` 与 `type_goodsid=3, idxn=60001`，且 SHALL NOT 含 diamond 条目

#### Scenario: S26 无可展示奖励 SHALL NOT 下发 302

- **WHEN** 配置只有 exp>0 而 gold / diamond / heroid 均为 0 时结算
- **THEN** exp SHALL 仍累加、SHALL NOT 下发任何 `othermsgid=302` 的消息；外层转发消息 id SHALL 保持既有 24581

### Requirement: 结算 SHALL 推进 taskId 并重下发教学进度且触发落库

`taskId>0` 时 SHALL 复用 F2 进度追加具名入口写入 taskId，重下发 F1 的 300 进度快照，并 SHALL 触发标脏进度串与玩家资源的落库。

#### Scenario: S27 结算后 SHALL 重下发 300 并写回

- **WHEN** 一次成功的引导战结算（taskId=1001）
- **THEN** 进度串 SHALL 追加 `,1001` 且 SHALL 下发一条 `othermsgid=300`、`allcomp=false`、`taskid=[1001]` 的消息；标脏进度串 SHALL 写回一次，玩家资源 SHALL 走既有用户更新入口

### Requirement: 引导结算 SHALL 归属全局 actor 且协议 SHALL 保持冻结与零死代码

引导结算的状态读写 SHALL 落在全局 actor 可达路径；五个 `.proto` 文件 SHALL 零改动，SHALL NOT 新增第二个 8195 / 8240 认领者，SHALL NOT 照抄 Java 侧无等价仓储的 `runeid` / `skinid` 分支或无消费点的资源同步下发，且 `cs-guide-battle-creation-entry` 的 S6【待确认】SHALL 保持未被代勾。

#### Scenario: S28 协议冻结与线程归属 SHALL 保持

- **WHEN** 复核本 change 改动清单、`.proto` 差异、生产源码对 16434 / `GuideAward` 发送调用以外零消费项的引用，以及引导结算状态读写调用点
- **THEN** 五个 `.proto` SHALL 零改动、结算状态读写 SHALL 落在既有全局 actor 命令链内、生产源码 SHALL NOT 出现 16434 / `AskUpdateGuideStep`(8225) 的发送调用；把结算状态读写上移到连接线程 SHALL 令语义锁测试 FAIL

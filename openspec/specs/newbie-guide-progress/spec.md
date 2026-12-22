# newbie-guide-progress Specification

## Purpose

定义新号教学进度的创建、持久化、登录下发与教学战斗中顶号保护的可判定契约，使客户端能获知应从哪个教学步骤开始，并保证教学战斗中的新号不会被另一次登录顶掉。

## Requirements

### Requirement: 新号 SHALL 建立独立的教学进度行且进度串 SHALL 对齐 C++ SUserGuideSteps 语义

新号创角 SHALL 建立一条以玩家 id 为主键、进度串为空的教学进度行；已完成任务 id SHALL 以逗号分隔、`ok` 标记表示教学整体结束，重复 taskId 或已结束状态 SHALL 拒绝追加，只有被标脏的进度串 SHALL 写回持久化。

#### Scenario: S1 新号建行与老号加载

- **WHEN** 新号首次登录，以及老号随后再次登录
- **THEN** 新号 SHALL 产生一条空进度串的独立进度行，老号 SHALL 加载到该行已保存的进度串；进度行 SHALL NOT 与玩家主表混为一张表

#### Scenario: S2 追加去重与结束标记

- **WHEN** 依次追加 taskId=1001、1002，随后重复追加 1001，再以结束标记追加 1003
- **THEN** 进度串 SHALL 依次为 `,1001`、`,1001,1002`、重复追加 SHALL 被拒绝且不改串、以结束标记追加后 SHALL 为 `,1001,1002,1003,ok`；含 `ok` 后任何追加 SHALL 被拒绝

#### Scenario: S3 仅标脏进度串 SHALL 落库

- **WHEN** 一次登录只读取进度串、另一次登录发生了追加
- **THEN** 只读路径 SHALL 不产生任何写回；发生追加的路径 SHALL 写回一次且清掉脏标记；写回 SHALL 以玩家 id 定位，参数 SHALL 绑定而非拼接

### Requirement: 登录 SHALL 下发教学进度快照且开发跳过分支 SHALL NOT 落库

登录完成 SHALL 经既有 GS→GC 转发消息下发 `othermsgid=300` 的教学进度消息；开发跳过开关开启或进度串含 `ok` 时 SHALL 下发 `allcomp=true`，否则 SHALL 把进度串按逗号拆出的正整数逐项填入 `taskid`，且 SHALL NOT 把开发跳过分支的状态写回持久化。

#### Scenario: S4 已完成或跳过开发开关 SHALL 下发 allcomp=true

- **WHEN** 进度串含 `ok` 的完成状态登录，或开发跳过开关开启时登录
- **THEN** 两次 SHALL 各下发一条 `othermsgid=300`、`allcomp=true` 且 `taskid` 为空的消息；转发外层消息 id SHALL 为既有 24581

#### Scenario: S5 未完成 SHALL 下发 taskid 列表

- **WHEN** 进度串为 `,1001,1002` 的玩家登录
- **THEN** SHALL 下发 `allcomp=false` 且 `taskid` 恰为 `[1001, 1002]` 的消息；空段与非数字段 SHALL 被跳过而非写入 0

#### Scenario: S6 开发跳过分支 SHALL NOT 改状态或落库

- **WHEN** 开发跳过开关开启且玩家进度串为空时登录
- **THEN** 内存进度串 SHALL 保持为空、脏标记 SHALL 保持 false、SHALL NOT 产生写回；关闭该开关后再次登录 SHALL 按真实进度串下发

### Requirement: 开发开关 SHALL 由总开关门控且缺失或非法值 SHALL 视为关闭

`SkipGuide` SHALL 只在 `Debug` 总开关开启时生效；配置文件缺失、节点缺失或值非法时 SHALL 记录告警并保持关闭，SHALL NOT 静默当作开启。

#### Scenario: S7 Debug 关闭 SHALL 强制关闭 SkipGuide

- **WHEN** 配置里 `Debug=0` 且 `SkipGuide=1`
- **THEN** 生效的跳过开关 SHALL 为关闭，登录 SHALL 按真实进度串下发而非 `allcomp=true`

#### Scenario: S8 缺失与非法值 SHALL 视为关闭

- **WHEN** 配置文件不存在、缺少 `SkipGuide` 节点，或值为既非 1/true 也非 0/false 的字符串
- **THEN** 三种情况 SHALL 各自记录一条告警并保持关闭，且 SHALL NOT 抛异常中断启动

### Requirement: 教学战斗中的新号登录 SHALL 被拒绝并回登录 AskRet

老玩家已在内存且 `battleId>0 && battleType=Guide1` 时，新一次登录 SHALL 被拒绝、SHALL 回 `AskRet(askid=8193, errorcode=GuideUserForbit)`，且 SHALL NOT 执行后续上线流程；其它战斗类型、非战斗状态与新号 SHALL 放行。

#### Scenario: S9 Guide1 中 SHALL 拒绝顶号

- **WHEN** 玩家 battleId>0 且 battleType=Guide1 时收到新的登录请求
- **THEN** SHALL 回 `askid=8193` 且错误码为顶号禁止的 `AskRet`，SHALL NOT 执行上线绑定、在线状态写入与登录成功下发

#### Scenario: S10 其它状态 SHALL 放行

- **WHEN** 玩家 battleId=0、battleType=Guide2 或 battleType=Match 时收到登录请求，以及新号首次登录
- **THEN** 四种情况 SHALL 各自继续既有上线流程，SHALL NOT 产生顶号禁止的 `AskRet`

### Requirement: 新增教学进度运行态 SHALL 归属全局 actor 且协议 SHALL 保持冻结与零死代码

教学进度运行态 SHALL 由全局 actor 单线程串行读写，SHALL NOT 加锁、用原子类或并发容器兜底；跨线程 SHALL 只经具名命令投递；五个 `.proto` 文件 SHALL 零改动，且 SHALL NOT 新增第二个 8195 或 8240 认领者、SHALL NOT 照抄 C++ 零调用点的引导协议。

#### Scenario: S11 状态访问 SHALL 落在全局 actor 可达路径

- **WHEN** 全库扫描教学进度运行态的读写调用点
- **THEN** 每个调用点 SHALL 落在全局 actor 可达路径（周期任务或经既有命令通道投递的具名命令体内），连接虚拟线程 SHALL 只做反序列化与身份解析；把读写上移到连接线程 SHALL 令语义锁测试 FAIL

#### Scenario: S12 协议冻结与零消费缺口 SHALL 留待确认

- **WHEN** 复核本 change 改动清单、`.proto` 差异与生产源码对 16434 / 8231 / `GuideAward` 的引用
- **THEN** 五个 `.proto` 文件 SHALL 零改动、生产源码 SHALL NOT 出现这些零消费协议的发送调用，全库 SHALL NOT 存在第二个 8195 或 8240 认领者；`cs-guide-battle-creation-entry` 的 S6【待确认】SHALL 保持未被本 change 代勾

### Requirement: 步骤完成请求 SHALL 从 GC 经 GS 唯一入口转发到 CS 且 SHALL NOT 产生永不触发的处理器

`GCToCS.GuideCSStepComp`(8242) SHALL 经 GateServer 的 `GSToCS.ReportGCMsg`(8195) 包装转发到 CentralServer，`ReportGCMsgHandler` SHALL 按 `othermsgid=8242` 分发；GS 转发白名单、GS 侧 8242 反序列化器与 CS 入口分发 SHALL 齐备，SHALL NOT 新建独立的 `@MessageHandler(8242)`。

#### Scenario: S13 GS 转发与 CS 入口链路 SHALL 完整就绪

- **WHEN** 检查 `CentralMessageForwarder` 的 `@GcForward.msgIds`、`GateServerDeserializerConfig` 的 8242 反序列化器、`ReportGCMsgHandler` 的 8242 分发分支，并复核启动自检
- **THEN** 三者 SHALL 齐备、`checkMissingDeserializers()` SHALL 无 `[CONFIG ERROR]`，且全库 SHALL NOT 存在独立 `@MessageHandler(8242)`；移除任一项 SHALL 令语义锁测试 FAIL

### Requirement: 步骤完成 SHALL 复用 F1 具名入口且重复或已结束 SHALL 回登录建战 AskRet

步骤完成 SHALL 以 `guidepart` 为 taskId、`bcomp` 为结束标记复用 F1 的进度追加具名入口并标脏；已存在 taskId 或教学已结束时 SHALL 拒绝追加、SHALL 回 `GSToGC.AskRet(askid=8240, errorcode=ExistGuideTaskId)` 且 SHALL NOT 触发写回。

#### Scenario: S14 首次完成 SHALL 追加并标脏

- **WHEN** 进度串为空的玩家上报 `guidepart=1001, bcomp=false`
- **THEN** 进度串 SHALL 变为 `,1001` 且被标脏；`bcomp=true` 上报 `guidepart=1002` 时 SHALL 变为 `,1001,1002,ok`

#### Scenario: S15 重复或已结束 SHALL 拒绝并回 AskRet(8240)

- **WHEN** 进度串已含 1001 时重复上报 1001，以及进度串已含 `ok` 时上报任意 taskId
- **THEN** 两种情形 SHALL 各自回一条 `askid=8240` 且错误码为 `ExistGuideTaskId` 的 `AskRet`，进度串与脏标记 SHALL 不变，SHALL NOT 产生写回

#### Scenario: S16 失败路径 SHALL NOT 触发落库

- **WHEN** 一次被拒绝的步骤完成请求与一次成功的步骤完成请求先后到达
- **THEN** 前者 SHALL 零写回；后者 SHALL 标脏，写回 SHALL 由 8231 消费侧触发且每次只写一次

### Requirement: 8231 消费侧 SHALL 按 guid 触发标脏进度串落库且发送侧 SHALL 留待确认

`SSToCS.UpGuideBattleStep`(8231) SHALL 有唯一 CS 侧认领者与反序列化器；handler SHALL 只按 `guid` 解析身份并投递具名命令，命令体 SHALL 触发 F1 `flushChanged(guid)` 把标脏进度串写回；`taskid` / `num` 字段 SHALL NOT 自造语义；C++ SS 侧零发送点 SHALL 留【待确认】。

#### Scenario: S17 8231 SHALL 触发一次具名写回

- **WHEN** 8242 已把某玩家进度串标脏，随后收到 `guid=该玩家` 的 8231 消息，再重复收到一次
- **THEN** 第一次 SHALL 产生一次以玩家 id 定位的写回并清掉脏标记，第二次 SHALL 零写回；写回内容 SHALL 为标脏后的进度串

#### Scenario: S18 反序列化与路由唯一归属 SHALL 齐备

- **WHEN** 检查 `CentralServerDeserializerConfig` 的 8231 条目与全库 `@MessageHandler(8231)` 认领者
- **THEN** 反序列化器 SHALL 齐备且认领者恰好一个（peer=SS）；启动自检 SHALL 无 `[CONFIG ERROR]`；新增第二个认领者 SHALL 令语义锁测试 FAIL

### Requirement: 新增步骤完成链路 SHALL 归属全局 actor 且协议 SHALL 保持冻结与零死代码

8242 与 8231 的状态读写 SHALL 落在全局 actor 可达路径，连接虚拟线程 SHALL 只做反序列化与身份解析；五个 `.proto` 文件 SHALL 零改动，SHALL NOT 新增第二个 8195 / 8240 认领者、SHALL NOT 照抄 C++ 零调用点的引导协议或补 8231 的 SS 侧发送点。

#### Scenario: S19 状态访问 SHALL 落在全局 actor 可达路径

- **WHEN** 全库扫描步骤完成与进度落库的状态读写调用点
- **THEN** 每个调用点 SHALL 落在经既有命令通道投递的具名命令体内；把读写上移到连接线程 SHALL 令语义锁测试 FAIL

#### Scenario: S20 协议冻结与零消费缺口 SHALL 留待确认

- **WHEN** 复核本 change 改动清单、`.proto` 差异、生产源码对 16434 / `GuideAward` / `AskUpdateGuideStep`(8225) 的引用，以及 8231 的 SS 侧发送点
- **THEN** 五个 `.proto` SHALL 零改动、生产源码 SHALL NOT 出现这些零消费项的发送调用、SS 侧 SHALL NOT 出现 8231 发送调用；`cs-guide-battle-creation-entry` 的 S6【待确认】SHALL 保持未被代勾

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

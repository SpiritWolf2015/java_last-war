# Spec Delta

## ADDED Requirements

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

# Proposal：移植引导步骤完成与进度落库（F2）

## Why

F1 已让新号能创建、加载并收到教学进度（`GuideCSStepInfo`(300)），但进度**只能读不能推进**：评估 change `audit-newbie-guide-battle-flow` 的 G3（`GuideCSStepComp` 8242 步骤完成 / 去重 / 回 `eEc_ExistGuideTaskId`）与 G6 消费侧（`UpGuideBattleStep` 8231 → `DBPoster_UpdateUser`）在 Java 生产代码零消费，GS 转发白名单、反序列化器与 CS 分发分支均未登记。客户端完成一个教学步骤后既无法把 taskId 写入进度串，也没有触发落库的消费链。按用户裁定「按 C++ 完整复刻」与 F2 分段，本 change 补齐这条读写闭环。

## What Changes

本 change 是**实施型**，SHALL 完整复刻 C++ 原件以下语义（绝对路径 + 实测行号见 `design.md`）：

1. **8242 步骤完成**：对齐 `CSUserMgr.cpp:268-270` 消息注册、
   `CSUserMgr_GCGuideMsg.cpp:40-58` `OnMsgFromGC_AskCompCSGuideStep`
   （`UpdateGuideInfo(pMsg->guidepart(), pMsg->bcomp())`；返回 true 即已存在/已结束时回
   `PostMsgToGC_AskRetMsg(8240, eEc_ExistGuideTaskId)` 并 return 该码）；
   `GCToCS.proto:39/388-393` `GuideCSStepComp{guidepart:2, bcomp:3}`。
2. **转发链**：8242 是 GC 消息，SHALL 经 GS `GSToCS.ReportGCMsg`(8195) 包装 →
   CS `ReportGCMsgHandler.othermsgid` 分发（照 F1 的 8240 形态）；GS `@GcForward`
   白名单与 `GateServerDeserializerConfig` 反序列化器 SHALL 齐备，
   SHALL NOT 新建独立 `@MessageHandler(8242)`。
3. **8231 消费侧**：对齐 `CSUserMgr.cpp:315-316` 注册、
   `CSUserMgr_SSMsg.cpp:93-111` `OnMsgFromSS_AskUpdateBattleTaskSetps`
   （按 `guid` 取用户 → `DBPoster_UpdateUser(pcUser)`）；
   `SSToCS.proto:42/63-69` `UpGuideBattleStep{guid:2, taskid:3, num:4}`。
   Java 侧等价落库 SHALL 为 F1 `GuideStepDao.flushChanged(userId)`；C++ handler 未消费的
   `taskid` / `num` 字段 SHALL NOT 自造语义。
4. **线程与装配**：两条新链路的状态读写 SHALL 经具名 `Runnable` 命令投递全局 actor，
   与既有 `GuideBattleCommand` / `GuideLoginCommand` 同形态；既有 F1 代码行为 SHALL NOT 回退。

**SHALL NOT**：不改 `.proto` 字段与 msgId；不动 F1 已归档主 spec 的既有 5 个 requirement；
不补 8231 的 SS 侧发送点（C++ 侧亦零命中，留【待确认】）；不补结算奖励（F3）、
结束回大厅（F4）、死协议销项（F5）；不照抄 `AskUpdateGuideStep`(8225) 空实现。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `newbie-guide-progress`：ADDED 4 个 requirement，覆盖 8242 转发链与去重回包、
  8231 消费侧落库、全局 actor 归属与协议冻结；既有 5 个 requirement 的 requirement 级
  行为 SHALL NOT 改变（本 change 不改其正文，不生成 MODIFIED 块）。

## Impact

- 代码：`gate-server` 改 `CentralMessageForwarder.java` / `GateServerDeserializerConfig.java`；
  `central-server` 新增 4 个 `.java`（service / handler / 2 个 command）、改
  `ReportGCMsgHandler.java` / `CentralServerDeserializerConfig.java` /
  `GuideProgressConsts.java` / `CentralRuntimeBootstrap.java`；新增定向测试。
- 协议：五个 `.proto` 零改动（A8）；8242 经 8195、8231 经既有 `@MessageHandler` 注册，
  按 `(namespace, msgId)` 唯一归属（A5），`checkMissingDeserializers()` SHALL 无 `[CONFIG ERROR]`。
- 数据：不新增表；复用 F1 `gameuser_guide` 表与 `GuideStepDao` 具名入口，
  SQL 参数一律占位符绑定。
- 文档：本 change 产生 C++ 语义结论，归档前 SHALL 按 `.codebuddy/rules/移植文档沉淀规则.md`
  以 token=`cs` 回写 `docs/cppToJava/servers/central/`，并登记 `00-索引.md`。
- 架构原则：A1（线程边界）、A2（编译期 DI 图 / 无 Spring）、A5（路由唯一归属）、
  A6（完整复刻且无死代码）、A8（线格式冻结）、A9（外部源码只读）、A10（一文件一主体 /
  禁语法糖 / J1–J9 / 源文件规模）**触及**；A3 / A4 / A7 不涉及。
  新增类、改 `configure` / `implements` 属 A10 P1/P6 结构变更，本 change SHALL 按
  **停服更新**发布，SHALL NOT 走热更 patch。无刻意偏离原则之处。

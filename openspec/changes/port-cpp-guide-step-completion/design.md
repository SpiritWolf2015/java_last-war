# Design：引导步骤完成与进度落库（F2）

## Context

见 `proposal.md`「Why」与评估 change `audit-newbie-guide-battle-flow/design.md` 的 G3 / G6、
F1 已归档 change `openspec/changes/archive/2026-12-22-port-cpp-newbie-guide-progress/design.md`。

- F1 已落地：`GuideStepDao`（`ProcessDao`，具名入口 `loadSteps` / `appendTask` /
  `completedTaskIds` / `isGuideEnd` / `flushChanged`）、`GuideLoginService`（300 下发）、
  `GuideLoginCommand`、`GuideProgressConsts`、`ReportGCMsgHandler` 8193 分支的命令投递、
  `CentralRuntimeBootstrap` 显式装配。
- 8242 现状：`central-server/.../handler/ReportGCMsgHandler.java:113-131` 的 `othermsgid`
  分发只到 8240；`gate-server/.../handler/CentralMessageForwarder.java:24-40` 的
  `@GcForward.msgIds` 不含 8242；`GateServerDeserializerConfig.java` 无
  `GuideCSStepComp` 反序列化器（`:243-244` 的 `AskGuideStepCompDeserializer` 是
  `GCToSS.AskSSGuideStepComp`(16540)，不是 8242）。
- 8231 现状：`central-server/.../config/CentralServerDeserializerConfig.java` 全文件无
  8231 / `UpGuideBattleStep`；全库 `@MessageHandler(8231)` 与生产消费点零命中。
- 命令通道：`bootstrap/CentralRuntimeBootstrap.java:308-323` 取出
  `graphEntry.getActorCommandSink()` 后显式注入；`handler/ReportGCMsgHandler.java:160-193`
  四个匹配分支与 F1 登录分支均为 `commandSink.accept(new XxxCommand(...))`。
- dispatch 门禁 `scripts/ci/check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES` 只含
  `submitCommand` / `offerCommand` / `executeInBattle` 等，不含 `commandSink.accept`；
  F1 新增调用点已实测 `violations=0`，本 change 同形态不必扩
  `cross_thread_dispatch_allowlist.txt`（该基线只减不增）。

## Goals / Non-Goals

**Goals:**

1. 按 C++ 完整复刻 G3（8242 转发 / 步骤完成 / 去重回包）与 G6 消费侧
   （8231 反序列化 / handler / 触发落库），与 F1 的进度状态串成读写闭环。
2. 新链路 SHALL 归属全局 actor 单线程，SHALL NOT 扩 `thread_ownership_allowlist.txt`；
   新 `.java` SHALL 满足 A10 与 J1–J9，业务后缀类声明恰好一个层次契约。
3. 每条 spec scenario 有具名测试或语义锁，真红可复现；归档前按 token=`cs` 回写知识库。

**Non-Goals:**

- SHALL NOT 补 8231 的 SS 侧发送点（C++ 侧亦零命中，属评估 change【待确认】1）；
  SHALL NOT 补 `AskUpdateGuideStep`(8225) 空实现、`NotifySSGuideBattleEnd`(16434)、
  `GuideAward`(302) 等零消费项（F5 处置）。
- SHALL NOT 改 `.proto` 字段与 msgId、SHALL NOT 新建独立 `@MessageHandler(8242)`、
  SHALL NOT 新建第二个 8195 / 8240 认领者。
- SHALL NOT 动 F1 主 spec 既有 5 个 requirement 的正文，SHALL NOT 代勾
  `cs-guide-battle-creation-entry` S6【待确认】。
- SHALL NOT 顺手重构 `UserStatusService` 既有自造登录形态或 F1 已落地的转发链。

## Decisions

### D1 F2 边界：只补 G3 与 G6 消费侧

- **决定**：按评估 change 的 F2 定义，8242 与 8231 消费侧一并做完（两者共同构成
  「标脏 → 落库」闭环，拆开会产生无法验证的半链）；8231 发送侧留【待确认】。
- **备选（否决）**：把 8231 发送侧一并补上。C++ SS 侧零发送点，补了就是永不触发的
  死代码（A6），且_evaluate_ change 已明确留待确认。

### D2 8242 路由：经 8195 唯一入口，SHALL NOT 新建独立 handler

- **决定**：`CentralMessageForwarder.@GcForward.msgIds` 增 8242；
  `GateServerDeserializerConfig` 增 `GuideCSStepComp` 反序列化器；
  `ReportGCMsgHandler` 增 `othermsgid==8242` 分支。CS 外层 msgId 恒为 8195，
  从不直接收 8242。
- **理由**：A5 路由唯一归属、A6 无死代码；`port-cs-guide-battle-creation-entry` 已用
  同样方法否决过「新建 `@MessageHandler(8240)`」字面方案。
- **备选（否决）**：新建 `@MessageHandler(8242)`。会永不触发且强推一个无意义的 CS 侧
  反序列化器。

### D3 步骤完成语义：复用 F1 具名入口，8242 SHALL NOT 立即落库

- **决定**：`GuideStepCompService`（`ProcessService`）在具名
  `GuideStepCompCommand` 命令体内调 `guideStepDao.appendTask(userId, guidepart, bcomp)`；
  返回 false（已存在 / 已结束）时回 `GSToGC.AskRet(askid=8240, errorcode=ERR_EXIST_GUIDE_TASK_ID)`，
  SHALL NOT 触发写回。成功只标脏，落库由 8231 消费侧触发。
- **理由**：C++ `UpdateGuideInfo`（`CSUserDBDataStruct.h:367-388`）只置 `bIsChange=true`；
  真正生成 `update gameuser_guide ...` 是 `GetCurtGuideInfo`（`:389-398`），
  而 `DBPoster_UpdateUser` 的调用点在 8231 handler（`CSUserMgr_SSMsg.cpp:109`）。
- **备选（否决）**：8242 直接 `flushChanged`。会与 C++ 时序不符，且让 8231 消费侧
  变成空操作。

### D4 8231 消费侧：按 guid 触发 `flushChanged`，SHALL NOT 消费 taskid / num

- **决定**：新增 `UpGuideBattleStepHandler`（`@MessageHandler`，msgId=8231，peer=SS，
  `SimpleMessageHandler`）+ `CentralServerDeserializerConfig` 的
  `SSToCS.UpGuideBattleStep` 反序列化器；handler 只解析 `guid` 并投递具名
  `UpGuideBattleStepCommand`，命令体内 `guideStepDao.flushChanged(guid)`。
  `taskid` / `num` 字段在 C++ handler 未被读取，SHALL NOT 自造语义。
- **理由**：A6 完整复刻且无死代码；J7 状态写经 dao 具名入口；
  `.codebuddy/rules/线程归属与零额外加锁规则.md` 规则 2 跨线程只经命令通道。
- **备选（否决）**：把 `taskid` / `num` 也写进进度串。C++ 无此行为，属 Java 自造规则。

### D5 回包 askid 与错误码口径

- **决定**：C++ `OnMsgFromGC_AskCompCSGuideStep` 回的是
  `PostMsgToGC_AskRetMsg(eMsgToGSToCSFromGC_AskGuideBattle=8240, eEc_ExistGuideTaskId)`
  —— askid **不是** 8242。本 change SHALL 逐字照抄 8240；错误码沿用 Java 小整数口径
  新增 `GuideProgressConsts.ERR_EXIST_GUIDE_TASK_ID = 10`（F1 已用 9 作
  `ERR_GUIDE_USER_FORBIT`），与 C++ 负值逐一对齐留【待确认】。
- **理由**：A8 冻结客户端可观察的 askid；`port-cs-guide-battle-creation-entry` D4 的
  【待确认】口径沿用。

### D6 装配与线程口径沿用 F1

- **决定**：`CentralRuntimeBootstrap` 显式 `new` 出 `GuideStepCompService` 并
  `configure(guideStepDao, ...)`，图初始化后把 `commandSink` 与 service 注入
  `ReportGCMsgHandler`（扩展 `configureGuideBattle` 或新增 `configureGuideStepComp`）；
  `UpGuideBattleStepHandler` 加入 `List<SimpleMessageHandler> handlers` 并注入
  `commandSink` 与 `GuideStepDao`。SHALL NOT `getInstance()` / 容器反查 / Spring 注解 /
  裸虚拟线程。新 `.java` 各一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch。
- **理由**：A2 与 F1 同一装配形态；`CentralServerDeserializerConfig` 由既有
  `MessageDeserializerScanner` 扫描，新增条目即自动生效。

### D7 既有 S6 语义锁 SHALL 随消费侧落地精确化，SHALL NOT 直接删断言

- **决定**：`GuideBattleEntryContractTest.s6_protocolShallStayFrozenAndGapsShallRemainPending` 与
  `GuideLoginContractTest.s12_protocolShallStayFrozenAndGapsShallRemainPending` 原本断言 CS/GS 生产源码零命中 `UpdateGuideBattleStep`（8231 留【待确认】）。F2 补齐消费侧后
  该判据 SHALL 精确化为「SS 侧零发送 + CS 侧恰好一个认领者 + CS 侧无发送调用」，
  16434 / `GuideAward` 的待确认断言与协议冻结断言 SHALL 保持不动。
- **理由**：这是 8231 从【待确认】转为消费侧已实施的必然结果；按「不降低门禁强度」原则
  用更细的判据替代笼统零命中，而不是删除断言。归档 change 的 design.md / tasks.md
  文字按「只增不改」冻结不动，主 spec `cs-guide-battle-creation-entry` 的 S6 正文亦不动。
- **备选（否决）**：删掉 S6 里 8231 的断言。会让零消费协议回归无门禁，属降低门禁强度。

---

## C++ 与 Java 实证（本 design 的事实底座）

### C++（前缀 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 事实 | 位置 |
|---|---|
| 8242 消息注册 `eMsgToGSToCSFromGC_CompCSGuideStepId` → `OnMsgFromGC_AskCompCSGuideStep` | `CentralServer/CSBattleMgr/CSUserMgr.cpp:268-270` |
| 8242 handler：`CheckAndGetUserByNetInfo` → 解析 `GuideCSStepComp` → `mGuideSteps.UpdateGuideInfo(guidepart, bcomp)`；true 回 `PostMsgToGC_AskRetMsg(8240, eEc_ExistGuideTaskId)` 并 return 该码 | `CentralServer/CSBattleMgr/CSUserMgr_GCGuideMsg.cpp:40-58` |
| `UpdateGuideInfo(taskId, b)`：`CheckGuideTaskId` 拒绝 → `bIsChange=true` → 追加 `,taskId`，`b=true` 再追加 `,ok` | `CentralServer/CSBattleMgr/CSUserDBDataStruct.h:367-388` |
| `GetCurtGuideInfo` 的 `bIsChange` 门控生成 `update gameuser_guide ...` 并清标记 | `CentralServer/CSBattleMgr/CSUserDBDataStruct.h:389-398`；调用点 `CSUserDbDataMgr.cpp:172` |
| 8231 消息注册 `eMsgToCSFromSS_UpdateGuideBattleStep` → `OnMsgFromSS_AskUpdateBattleTaskSetps` | `CentralServer/CSBattleMgr/CSUserMgr.cpp:315-316` |
| 8231 handler：解析 `UpGuideBattleStep` → 取 `guid` → `GetUserByGuid` → `DBPoster_UpdateUser(pcUser)`；`taskid` / `num` 未读取 | `CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp:93-111` |
| `GuideCSStepComp{msgnum=8242, guidepart:2, bcomp:3}` | `ThirdFunc/ProtoFile/GCToCS.proto:39/383-391` |
| `UpGuideBattleStep{mgsid=8231, guid:2, taskid:3, num:4}` | `ThirdFunc/ProtoFile/SSToCS.proto:42/58-69` |
| 8231 在 SS 侧第一方源码零发送点（仅 CS 侧注册与消费） | 全库 `grep -rn "UpGuideBattleStep" SceneServer/` 零命中 |

### Java（路径以 `java_last-war/` 为根）

| 事实 | 位置 |
|---|---|
| `@GcForward.msgIds` 现有 12 项，含 8240 不含 8242 | `gate-server/.../handler/CentralMessageForwarder.java:24-40` |
| GS 反序列化器配置形态（`AskGuideStepCompDeserializer` 是 16540，不是 8242） | `gate-server/.../config/GateServerDeserializerConfig.java:241-250` |
| `ReportGCMsgHandler.othermsgid` 分发链与 8240 分支 | `central-server/.../handler/ReportGCMsgHandler.java:27-43/113-131/196-220` |
| `GuideBattleCreationService.sendAskRet` / `sendToClient` 形态 | `central-server/.../service/GuideBattleCreationService.java:342-372` |
| F1 `GuideStepDao.appendTask` / `flushChanged` 具名入口 | `central-server/.../user/guide/GuideStepDao.java` |
| F1 `GuideLoginService.sendAskRet` 私有下发形态 | `central-server/.../service/GuideLoginService.java:96-106` |
| F1 常量集中类（J1） | `central-server/.../service/GuideProgressConsts.java` |
| CS 反序列化配置（7 个 `@MessageDeserializer`，无 8231） | `central-server/.../config/CentralServerDeserializerConfig.java` |
| SS→CS handler 形态（`@MessageHandler` + `configure(...)` + 具名命令投递） | `central-server/.../handler/SyncAllBattleInfoHandler.java`、`FinishBattleHandler.java` |
| 启动壳 handlers 列表与 commandSink 注入 | `central-server/.../bootstrap/CentralRuntimeBootstrap.java:290-323` |
| `checkMissingDeserializers()` 启动自检要求每个注册 msgId 有反序列化器 | `common/.../MessageHandlerManager.java:308-343` |

---

## 新增 / 改动文件清单（每个 `.java` 恰好一个顶层类型，A10）

| 文件（目录） | 顶层类型 / 契约 | 落点理由 |
|---|---|---|
| `central-server/.../service/GuideStepCompService.java` | `GuideStepCompService` / `ProcessService` | 非 tick 业务编排：追加进度 + 去重回包；只传 id 键给 dao，不调实体 setter（J7） |
| `central-server/.../handler/GuideStepCompCommand.java` | `GuideStepCompCommand` / `implements Runnable` | 跨线程具名命令，照 F1 `GuideLoginCommand`；命令类不进 DI 构造点 |
| `central-server/.../handler/UpGuideBattleStepHandler.java` | `UpGuideBattleStepHandler` / `SimpleMessageHandler` | 8231 唯一认领者（peer=SS），框架 handler 按 J2 豁免契约；只做反序列化与投递 |
| `central-server/.../handler/UpGuideBattleStepCommand.java` | `UpGuideBattleStepCommand` / `implements Runnable` | 命令体内触发 `flushChanged(guid)` |
| `central-server/.../service/GuideProgressConsts.java` | `GuideProgressConsts`（追加常量） | J1 常量集中：`MSG_ID_COMP_CS_GUIDE_STEP=8242`、`MSG_ID_UPDATE_GUIDE_BATTLE_STEP=8231`、`ASK_ID_GUIDE_BATTLE=8240`、`ERR_EXIST_GUIDE_TASK_ID=10` |
| `gate-server/.../handler/CentralMessageForwarder.java` | `CentralMessageForwarder` | `@GcForward.msgIds` 增 8242，SHALL NOT 改 `getMessageId()` |
| `gate-server/.../config/GateServerDeserializerConfig.java` | `GateServerDeserializerConfig` | 增 `GuideCSStepComp` 反序列化器（module="gate-server"） |
| `central-server/.../config/CentralServerDeserializerConfig.java` | `CentralServerDeserializerConfig` | 增 `SSToCS.UpGuideBattleStep` 反序列化器（module="central-server"） |
| `central-server/.../handler/ReportGCMsgHandler.java` | `ReportGCMsgHandler` | 增 8242 分支与 `configureGuideStepComp(...)`，SHALL NOT 改 `getMessageId()`(8195) |
| `central-server/src/test/.../GuideBattleEntryContractTest.java`、`service/GuideLoginContractTest.java` | 两个语义锁测试类 | S6 / S12 语义锁精确化（D7），16434 / `GuideAward` 待确认断言不动 |
| `central-server/.../bootstrap/CentralRuntimeBootstrap.java` | `CentralRuntimeBootstrap` | 显式 new + configure、handlers 列表增 8231 handler |
| `central-server/src/test/.../service/GuideStepCompServiceTest.java` | 测试 | S14 / S15 / S16 行为测试 |
| `central-server/src/test/.../handler/UpGuideBattleStepHandlerTest.java` | 测试 | S17 / S18 反序列化与命令投递测试 |
| `central-server/src/test/.../service/GuideStepCompletionContractTest.java` | 语义锁 | S13 / S19 / S20 源码级真红 |

依赖方向 SHALL 为 controller（`ReportGCMsgHandler` / `UpGuideBattleStepHandler` / 两个 Command）
→ service（`GuideStepCompService`）→ dao（`GuideStepDao`）→ pojo（`GuideStepState`），
单向、无跨层穿透；三套契约族互斥，不混用。

## Risks / Trade-offs

- [8242 askid 用 8240 看起来像错值] → D5 已实证 C++ 原件如此，SHALL 逐字照抄，
  在测试与 design 里注明，SHALL NOT 自作主张改成 8242。
- [8242 只标脏不落库，若 8231 永不到达会丢进度] → 这正是 C++ 的时序；
  8231 发送侧属【待确认】，本 change SHALL NOT 用「8242 顺手落库」绕过。
- [`bcomp` 与 C++ `UpdateGuideInfo` 的 `b` 参数含义] → 实测为「是否追加 `,ok`」，
  F1 `appendTask(userId, taskId, markEnd)` 的 `markEnd` 与之逐字对应。
- [新增 8231 handler 触发 `checkMissingDeserializers()`] → 反序列化器与 handler 同批落地，
  验证任务 SHALL 复核启动自检无 `[CONFIG ERROR]`。
- [错误码负值口径] → 沿用 `GuideProgressConsts` 小整数口径，与 C++ `EFBAllErrorCode`
  逐一对齐留【待确认】，SHALL NOT 直接塞负值。
- [真机未验证被写成闭环] → Unity 真机全流程属评估 change 3.1，保留未勾选。

## Migration Plan

新增类与既有 handler / 配置分支扩展，按**停服更新**发布（A10 结构变更：新增方法 /
字段 / `implements` 属 P1/P6，SHALL NOT 走热更 patch）。不改表结构与既有协议；
回滚 = 回退本段本地 commit（未 push）。8231 handler 上线后若 SS 侧尚无发送方，
`flushChanged` 对未标脏玩家是 no-op，SHALL NOT 影响既有登录与建战链。

## Open Questions /【待确认】

1. **【待确认】** 8231 在 SS 侧的发送点（C++ 侧亦零命中），未证实前 SHALL NOT 补发送侧；
   真机 / Unity 客户端交叉验证后再定。
2. **【待确认】** `eEc_ExistGuideTaskId` 负值 vs Java 小整数 `ERR_EXIST_GUIDE_TASK_ID=10`
   逐一对齐（沿用 `port-cs-guide-battle-creation-entry` D4）。
3. **【待确认】** Unity 客户端对 `GuideCSStepComp`(8242) 的发送时机与 `bcomp` 取值，
   协议契约以 `ThirdFunc/ProtoFile/GCToCS.proto` 为准。
4. **【待确认】** 真机「步骤完成 → 8231 → 落库 → 重登下发新进度」全流程与运行日志实证；
   AI 无法代跑，保留未勾选。

## Architecture Principles Compliance

| # | 原则 | 本 change | 落实位置 |
|---|---|---|---|
| 1 | SRP | 触及 | 转发 / 编排 / 命令 / handler 各司一职 |
| 2 | OCP | 触及 | 经既有 `othermsgid` 分发、`@GcForward` 与反序列化配置声明式扩展 |
| 3 | LSP | 不涉及 | 不新增继承关系 |
| 4 | DIP | 触及 | 依赖经 `configure(...)` 显式注入 |
| 5 | ISP | 触及 | 沿用 `Runnable` / `Consumer<Runnable>` / `SimpleMessageHandler` 窄接口 |
| 6 | LoD | 触及 | service 经 dao 具名入口访问状态，SHALL NOT 穿透内部 Map |
| 7 | CARP | 触及 | 组合注入而非继承复用 |
| 8 | A1 BattleSession 边界 | 不涉及 | 不触碰 `BattleSession` |
| 9 | A2 编译期 DI / 无 Spring | 触及 | D6 显式 new + configure；SHALL NOT `getInstance()` / 容器反查 / Spring 注解 |
| 10 | A3 VirtualExecutors | 不涉及 | SHALL NOT 新建虚拟线程，复用全局 actor 命令队列 |
| 11 | A4 Nacos 无兜底 | 不涉及 | 不改服务发现 |
| 12 | A5 路由唯一归属 | 触及（重点） | D2；8242 经 8195、8231 唯一 `@MessageHandler`，歧义报错 |
| 13 | A6 完整复刻 / 无死代码 | 触及（重点） | D1/D3/D4/D5；SHALL NOT 补 8231 发送侧、8225 空实现、16434 / `GuideAward` |
| 14 | A7 实体 GUID | 不涉及 | 不产生 battle 内 objguid |
| 15 | A8 线格式冻结 | 触及（重点） | 五个 `.proto` 零改动；`NetUtils.sendMsg` 既有帧格式 |
| 16 | A9 外部源码只读 | 触及（重点） | C++ / Unity 仅 Read / Grep；引用绝对路径 + 实测行号 |
| 17 | A10 一文件一主体 | 触及（重点） | 4 个新 `.java` 各一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / 任何 switch |
| 18 | A10 结构变更 / patch | 触及 | 新增类、改 `configure` / `implements` 属 P1/P6，停服更新发布 |
| 19 | A10 四层卫生 J1–J9 | 触及（重点） | 常量进 `GuideProgressConsts`（J1）；业务后缀类恰好一个契约（J2/J3）；无 `transient`（J4）；pojo 不持上层窄接口字段（J5）；实体只存 id 键（J6）；状态写走 dao 具名入口（J7）；无业务 `*Utils`（J8）；无 `BattleSession` 字段（J9） |
| 20 | 源文件规模 | 触及 | 每类远低于 2000 / 每方法远低于 200 有效行，SHALL NOT 加进 `java_size_allowlist.txt` |

补充门禁（规则级）：`.codebuddy/rules/线程归属与零额外加锁规则.md`（`check_all.py` step 3，
SHALL NOT 扩基线）、`.codebuddy/rules/JVM热更友好编码规范.md`（step 5/6）、
`.codebuddy/rules/Java源文件规模规范.md`（step 12）、`移植文档沉淀规则.md`（归档前 doc-syncer，
token=`cs`）。

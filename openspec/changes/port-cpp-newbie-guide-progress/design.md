# Design：新号新手教学进度链（F1）

## Context

见 `proposal.md`「Why」与评估 change `audit-newbie-guide-battle-flow/design.md` 的 G1 / G2 / G7 与
D1–D5。补充本设计所需的实测约束：

- C++ 原件只读（`C:/lastWar/Server_2015021/cpp_lastwar/`），引用绝对路径 + 实测行号；
  Unity 侧未做交叉验证，协议真相以 `ThirdFunc/ProtoFile/*.proto` 为准。
- 既有能力：`cs-guide-battle-creation-entry`（4 requirements，S6 冻结四个 `.proto` 且把
  16434 / 8231 / `GuideAward` 留【待确认】）、`guide-specialization-carrier`。本 change SHALL NOT
  修改其 requirement，SHALL NOT 代勾 S6。
- 登录现状：`central-server/.../handler/ReportGCMsgHandler.java:101-102` 按 `othermsgid=8193`
  直接调 `UserStatusService.handleUserLogin(...)`（连接虚拟线程）；
  `service/UserStatusService.java:96-154` 是早期自造的简化登录（`new User()` + 同步
  `statusRepository.save` + `sendLoginSuccess`），其 5 个 `ConcurrentHashMap` 已登记在
  `scripts/ci/thread_ownership_allowlist.txt:22`（`process|ConcurrentHashMap` 基线）。
- 命令通道：`bootstrap/CentralRuntimeBootstrap.java:308-312` 取出
  `graphEntry.getActorCommandSink()` 后显式注入；`handler/ReportGCMsgHandler.java:160-193`
  四个匹配分支、`guide` 分支 `:202-220` 均为 `commandSink.accept(new XxxCommand(...))`；
  `bootstrap/ActorCommandSink.java` → `globalActor.submit(new RunnableCommand(command))`。
- 下发形态：`service/GuideBattleCreationService.java:355-372` `sendToClient(...)` 组
  `CSToGS.OrderPostToGC(24581)`；`service/CentralMatchConsts.java` 集中放常量（J1 先例）。
- 持久化：`central-server/src/main/resources/schema.sql` 为 MySQL 语法建表脚本；
  `repository/AbstractJdbcRepository.java:229-245` 提供 `query` / `queryOne` / `queryScalar` /
  `update`（占位符绑定）；`service/persistence/AsyncPersistenceManager.java:63` 只 `submit(User)`。
- 配置读取：`common/config/cs/CfgXml.java` 提供 `loadRoot` / `textOf` / `boolOf` / `intOf`；
  `config/cs/CsUserCfgManager.java:26` 是 `ProcessDao` 型配置管理器先例。

## Goals / Non-Goals

**Goals:**

1. 按 C++ 完整复刻 G1（新号引导行 + `SUserGuideSteps` 语义 + 落库）、G2（登录下发 300 +
   `bSkipGuide`）、G7（顶号保护），且与既有 8240 建战入口衔接成可验证的一段。
2. 新增运行态 SHALL 归属全局 actor 单线程，SHALL NOT 扩 `thread_ownership_allowlist.txt`；
   新 `.java` SHALL 满足 A10 与 J1–J9，且声明恰好一个层次契约。
3. 每条 spec scenario 有具名测试或语义锁，真红可复现；归档前按 token=`cs` 回写知识库。

**Non-Goals:**

- SHALL NOT 补 `GuideCSStepComp`(8242)（F2）、结算奖励（F3）、结束回大厅（F4）、死协议销项（F5）。
- SHALL NOT 顺手重构 `UserStatusService.handleUserLogin` 的既有自造登录形态与线程模型；
  该偏差在评估 change 已登记为越界发现，另开 change 处置。
- SHALL NOT 改 `.proto` 字段与 msgId、SHALL NOT 新建第二个 8195 / 8240 认领者。
- SHALL NOT 把新号 GUID 生成 / `InsertNewUserToMysql` 整条链改成 C++ 异步落库形态；本 change
  只在既有登录完成后补「引导行初始化 + 进度下发」的增量。

## Decisions

### D1 F1 边界：不并入 G3，只做「状态 + 下发 + 保护」

- **决定**：`audit-newbie-guide-battle-flow/design.md` 的 F1 描述里 G3 标为「可并入」，本 change
  **不并入**；8242 步骤完成与 GS 转发白名单留 F2。
- **理由**：G3 涉及 `@GcForward` 白名单、`GateServerDeserializerConfig` 反序列化器与
  `ReportGCMsgHandler` 新分支，是独立评审面；F1 的目标只是让新号能拿到教学进度、进而触发已有
  8240 建战入口。按项目分批节奏，一块一段、独立回归、独立本地 commit。
- **备选（否决）**：并入 G3 一次做完「进度读写闭环」。会把 `gate-server` 与
  `checkMissingDeserializers()` 拉进本段，回归失败时难定位。

### D2 线程归属：新增状态走具名命令，既有登录形态不动

- **决定**：
  1. 新增 `GuideStepState` / `GuideStepDao` 的运行态 SHALL 为**进程级作用域、全局 actor owner
     线程**，用普通 `Map`，SHALL NOT 加锁 / `volatile` / `Atomic*` / 并发容器；
  2. 登录完成后由 `ReportGCMsgHandler` 追加 `commandSink.accept(new GuideLoginCommand(...))`，
     命令体内做引导行初始化 / 进度加载 / 300 下发 / 标脏写回，与 C++ `CSUser::OnOnline`
     在 CS 主线程串行同构；
  3. G7 顶号判定 SHALL 在 `handleAskLogin` 入口、既有 `handleUserLogin` **之前**执行，只读既有
     `UserStatusService.getUserInfoObject(...).getBattleInfo()`（连接虚拟线程读既有已登记基线），
     **不新写任何状态**；命中即回 `AskRet(askid=8193)` 并 return，SHALL NOT 执行上线。
- **理由**：C++ `CheckIfInGuideBattle` 在 `UserAskLogin` 内部、早于 `OnOnline`；若把判定放进命令
  体内，登录已执行完，语义就错了。`.codebuddy/rules/线程归属与零额外加锁规则.md` 规则 1/2/4：
  越界写入 SHALL 走 command 通道，SHALL NOT 扩基线或加锁。既有 `UserStatusService` 基线按
  「只减不增」不动，本 change 也不触其并发容器字段。
- **备选（否决）**：把 8193 整条登录分支也改成命令投递。会顺手重构既有登录线程模型，超出 F1 边界，
  且需同步销 `thread_ownership_allowlist.txt:22`，属另一个 change。

### D3 状态与持久化落点：pojo / dao 分层 + 独立 `gameuser_guide` 表

- **决定**：
  - `GuideStepState`（`ProcessPojo`）：Lombok `@Getter` / `@Setter` 纯数据，字段仅
    `String csContinueGuide` 与 `boolean changed`，SHALL NOT 声明任何手写方法（4.1.1 判据）。
  - `GuideStepDao`（`ProcessDao`）：普通 `Map<Long, GuideStepState>` + **具名更新入口**
    `loadSteps(userId)`（无行时惰性补行，兼顾新号建行） / `appendTask(userId, taskId, markEnd)` /
    `completedTaskIds(userId)` / `isGuideEnd(userId)` / `flushChanged(userId)`；
    `,` / `ok` 解析、去重、标脏与 `GetCurtGuideInfo` 的 SQL 生成全在 dao 内，
    service SHALL NOT 调实体 setter（J7）。
  - 持久化复用 `AbstractJdbcRepository` 家族能力或独立 `JdbcTemplate`，参数一律占位符绑定；
    `schema.sql` 追加 `gameuser_guide(obj_id, obj_cs_guide_com_steps, obj_ss_battle_steps)`，
    列名对齐 `conf/dbsql/fball_gamedb.sql:64-69`。
- **理由**：4.2 四层契约 + J6/J7；C++ `SUserGuideSteps` 的逻辑方法（`ifGuideEnd` /
  `CheckGuideTaskId` / `UpdateGuideInfo` / `GetCurtGuideInfo`）按 4.1.1「带逻辑的方法迁到
  service / dao」落到 dao 具名入口。按 A6 完整复刻，独立表而非往 `players` 塞列。
- **备选（否决）**：把进度串作为 `User` 新字段存 `players` 表。与 C++ 三张表联查
  （`CSUserMgr_UserAskDBAsyn.cpp:64-67`）和 `INSERT gameuser_guide` 语义不符，且会给
  `AbstractJdbcRepository` 的实体列映射引入新耦合。

### D4 下发形态：300 经既有 24581 转发，常量集中到 `GuideProgressConsts`

- **决定**：`GuideLoginService`（`ProcessService`）组 `GSToGC.GuideCSStepInfo`
  （`msgid=eMsgToGCFromGS_GuideResp`、`allcomp`、`repeated taskid`），经
  `CSToGS.OrderPostToGC.UserNetInfo(gcnid=nsid)` + `othermsgid=300` + `NetUtils.sendMsg(channel,
  24581, order)` 下发，照 `GuideBattleCreationService.sendToClient` 与
  `UserStatusService.sendUserBaseInfo` 的既有形态。`GUIDE_SIGN=","` / `GUIDE_END_MARK="ok"` /
  `ASK_ID_LOGIN=8193` / `MSG_ID_GUIDE_RESP=300` / `MSG_ID_ORDER_POST_TO_GC=24581` /
  `ERR_GUIDE_USER_FORBIT` 全放 `service/GuideProgressConsts.java`（J1）。
- **理由**：A8 线格式冻结、A5 唯一归属；`GSToGC.GuideCSStepInfo` 生成类已存在
  （`GSToGC.java:11984`，`eMsgToGCFromGS_GuideResp_VALUE=300`），SHALL NOT 改 proto。
- **备选（否决）**：新建 `@MessageHandler(300)` 直接下发。300 是 GS→GC 消息，CS 侧外层 msgId
  是 24581，会成永不触发的死代码（与 `port-cs-guide-battle-creation-entry` 否决 8240 字面方案同理）。

### D5 开发开关：新增 `DevUnlockCfg.xml` + `DevUnlockCfgManager`

- **决定**：新增资源 `central-server/src/main/resources/CSConfig/DevUnlockCfg.xml`（对齐
  `cpp_lastwar/conf/CSConfig/DevUnlockCfg.xml` 的 `<DevUnlockCfg>` 节点与 5 个开关），
  `config/cs/DevUnlockCfgManager.java`（`ProcessDao`）用 `CfgXml.loadRoot` 读一次，
  `Debug=0` 时强制 `SkipGuide=false`（`CSUserCfgMgr.cpp:424-433`）；缺失 / 非法值记告警并保持
  off（同文件 `:350-357`、`:370-376`）。路径常量放 `config/cs/CsConfigConsts.java`（J1）。
- **理由**：A2「配置只在构造期从 XML 读取」；`bSkipGuide` 是 C++ 真实生产分支
  （`CSUserGuideFunc.cpp:20-25`），SHALL 完整复刻而非省略。
- **备选（否决）**：复用 `ServerConfig.xml` 加 `<SkipGuide>` 键。C++ 开关在独立
  `DevUnlockCfg.xml` 且 CS / SS 各自读取，混进 `ServerConfig.xml` 会破坏配置来源单一真值。

### D6 装配：显式 new + configure，与既有引导战入口同形态

- **决定**：`bootstrap/CentralRuntimeBootstrap.java` 在既有
  `guideBattleCreationService.configure(...)` 附近显式 `new` 出
  `DevUnlockCfgManager` / `GuideStepDao` / `GuideLoginService` 并 `configure(...)` 注入，
  图初始化后把 `commandSink` 与 `guideLoginService` 显式注入 `ReportGCMsgHandler`
  （扩展既有 `configureGuideBattle` 或新增 `configureGuideLogin`，SHALL NOT 改 `getMessageId()`）。
  SHALL NOT `getInstance()` / 容器反查 / Spring 注解 / 反射字段注入。
- **理由**：A2 与 `禁止手写进程级单例.md`；`GuideBattleCreationService` 是同一装配形态先例；
  `ReportGCMsgHandler` 由 `config/CentralHandlerConfiguration.java` 工厂构造，既有
  `configure` 注入链可直接扩展。
- **备选（否决）**：把新类塞进 `CentralProcessGraphEntry` 的 Dagger 图。进程级构造点改动会牵动
  `check_di_contract_coverage.py` 的 `@Provides` / `@BindsInstance` 锚点与图装配时序，超出 F1 面；
  且规则 4.2 只要求 DI 图构造对象声明契约，手写启动壳显式装配同样合法（A2 例外条款）。

### D7 协议冻结与零死代码

- **决定**：五个 `.proto` 零改动；SHALL NOT 新增 16434 / 8231 / `GuideAward` 发送调用、
  SHALL NOT 补 `AskUpdateGuideStep`(8225) 空实现或 `CompSSGuideBattle`；`cs-guide-battle-creation-entry`
  S6 的【待确认】由 F5 决定销项，本 change SHALL NOT 代勾。
- **理由**：A6 / A8；评估 change D1 与 G8 已实证这些是 C++ 零调用点死协议。

---

## C++ 与 Java 实证（本 design 的事实底座）

### C++（绝对路径前缀 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 事实 | 位置 |
|---|---|
| 新号 `CombineGUID()` / `new CCSUser` / `OnOnline(..., true, true)` / `InsertNewUserToMysql` | `CentralServer/CSBattleMgr/CSUserMgr_AskHandler.cpp:17-138`（`:92-126`） |
| `INSERT gameuser_guide(obj_id) values(...)` 与 `INSERT gameuser` / `gameuser_runne` | `CentralServer/CSBattleMgr/CSUserMgr.cpp:660-703`（`:696`） |
| `gameuser_guide` 表结构：`obj_id` 主键、`obj_cs_guide_com_steps` / `obj_ss_battle_steps` varchar(128) | `conf/dbsql/fball_gamedb.sql:61-69` |
| 老玩家三表联查并按字段名取 `obj_cs_guide_com_steps` | `CentralServer/CSBattleMgr/CSUserMgr_UserAskDBAsyn.cpp:64-67/135`；`CSUserMgr_SynUserAskDBCallBack.cpp:189`；`CSUserMgr_RedisSynCallback.cpp:69/205/226` |
| `SUserGuideSteps`：`GUIDE_SIGN=","`、`ok` 结束、`ifGuideEnd` / `CheckGuideTaskId` / `UpdateGuideInfo(taskId,b)` / `GetCurtGuideInfo`（`bIsChange` 门控生成 update SQL 并清标记） | `CentralServer/CSBattleMgr/CSUserDBDataStruct.h:333-399` |
| 落库调用点 `GetCurtGuideInfo(mystream, objIdx)` | `CentralServer/CSBattleMgr/CSUserDbDataMgr.cpp:172` |
| `OnOnline` 同步数据末尾调 `PosUserCSCurtGuideSteps()` | `CentralServer/CSBattleMgr/CSUser.cpp:1439` |
| `PosUserCSCurtGuideSteps()`：`bSkipGuide` → `allcomp=true` 且不落库；含 `ok` → `allcomp=true`；否则按 `,` split 逐项 `add_taskid(atoi(...))`，下发 `GSToGC.GuideCSStepInfo` | `CentralServer/CSBattleMgr/CSUserGuideFunc.cpp:13-48` |
| `LoadDevUnlockCfg()`：`DevUnlockCfg.xml`、5 个开关名、1/true/True/TRUE 判定、`Debug` 总开关强制关闭其它项、启动日志 | `CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:341-444`（`:345` 路径、`:363-367` 开关表、`:424-433` 总开关） |
| `CheckIfInGuideBattle`：`battleID>0 && battleType==Guide1`，命中 `return eEC_GuideUserForbit` 且 `OnOnline` 不执行 | `CentralServer/CSBattleMgr/CSUserMgr_AskHandler.cpp:41-46/204-210` |
| 登录失败回 `PostMsgToGC_AskReturn(..., eMsgToGSToCSFromGC_AskLogin, n32RetFlag)` | `CentralServer/CSBattleMgr/CSUserMgr_GCMsg.cpp:110-126` |
| `GuideCSStepInfo{msgid=300, allcomp:2, repeated uint32 taskid:3}` | `ThirdFunc/ProtoFile/GSToGC.proto:165/266-271` |
| `DevUnlockCfg.xml` 原件（`<Debug>` / `<SkipGuide>` / `<UnlockAllHeroes>` / `<UnlockAllRunes>` / `<DebugNewUserMaxLevel>` 等） | `conf/CSConfig/DevUnlockCfg.xml:1-25` |

### Java（路径以 `java_last-war/` 为根）

| 事实 | 位置 |
|---|---|
| 8193 登录分支直接调 `handleUserLogin`（连接虚拟线程） | `central-server/.../handler/ReportGCMsgHandler.java:101-102`、`:124-131` |
| `handleUserLogin`：新号 `new User()` + `save` + `sendLoginSuccess` | `central-server/.../service/UserStatusService.java:96-154` |
| `sendUserBaseInfo` 的 24581 下发形态 | `UserStatusService.java:192-232` |
| `commandSink` 注入与具名命令范例 | `bootstrap/CentralRuntimeBootstrap.java:308-312`、`:298-300`；`handler/ReportGCMsgHandler.java:160-193/202-220`；`bootstrap/ActorCommandSink.java` |
| `sendToClient` / `sendAskRet` 范例 | `service/GuideBattleCreationService.java:342-372` |
| 常量类先例（J1） | `service/CentralMatchConsts.java`、`config/cs/CsConfigConsts.java` |
| `AskRet` 回包字段 `askid` / `errorcode`，错误码沿用 Java 小整数口径、负值对齐留【待确认】 | `GuideBattleCreationService.java:343-353`；`port-cs-guide-battle-creation-entry/design.md` D4 |
| 线程基线中 `UserStatusService` 的 process/ConcurrentHashMap 登记 | `scripts/ci/thread_ownership_allowlist.txt:22` |
| 生成类 `GSToGC.GuideCSStepInfo` 与 300 | `common/target/generated-sources/protobuf/java/.../GSToGC.java:11984/1355` |
| `CfgXml` API / `AbstractJdbcRepository` 具名 SQL 能力 / schema 脚本 | `common/.../config/cs/CfgXml.java:27-108`；`central-server/.../repository/AbstractJdbcRepository.java:229-245`；`central-server/src/main/resources/schema.sql` |
| 现有测试形态 | `central-server/src/test/.../service/GuideBattleCreationServiceTest.java`、`GuideBattleEntryContractTest.java`、`ThreadOwnershipContractTest.java`、`CsUserCfgManagerTest.java` |

---

## 新增文件清单（每个 `.java` 恰好一个顶层类型，A10）

| 文件（目录） | 顶层类型 / 契约 | 落点理由（对照 4.1/4.2 与 J1–J9） |
|---|---|---|
| `central-server/src/main/java/.../config/cs/DevUnlockCfgManager.java` | `DevUnlockCfgManager` / `ProcessDao` | 进程级配置读取，同 `CsUserCfgManager`；`ProcessDao` 与 config 包判 process 一致；常量进 `CsConfigConsts`（J1） |
| `central-server/src/main/java/.../user/guide/GuideStepState.java` | `GuideStepState` / `ProcessPojo` | 纯数据载体，Lombok `@Getter`/`@Setter`，零手写方法（4.1.1）；状态载体不用 `Controller` 后缀（J3） |
| `central-server/src/main/java/.../user/guide/GuideStepDao.java` | `GuideStepDao` / `ProcessDao` | dao 具名更新入口唯一收口状态变更（J7），普通 `Map` 无并发容器（规则 1），无 `static final` 常量（J1） |
| `central-server/src/main/java/.../service/GuideLoginService.java` | `GuideLoginService` / `ProcessService` | 非 tick 业务编排：顶号判定 + 300 下发；只传 id 键给 dao，不调实体 setter（J7），不持有根对象（J9 不适用） |
| `central-server/src/main/java/.../handler/GuideLoginCommand.java` | `GuideLoginCommand` / `implements Runnable` | 跨线程具名命令，照 `GuideBattleCommand`；命令类不进 DI 构造点、不声明层次契约（既有先例） |
| `central-server/src/main/java/.../service/GuideProgressConsts.java` | `GuideProgressConsts` | J1 常量集中；同 `CentralMatchConsts` 形态 |
| `central-server/src/main/resources/CSConfig/DevUnlockCfg.xml` | 资源 | 对齐 C++ `conf/CSConfig/DevUnlockCfg.xml`，UTF-8 无 BOM |
| `central-server/src/test/java/.../service/GuideStepDaoTest.java` | 测试 | S1–S3 行为测试 |
| `central-server/src/test/java/.../service/GuideLoginServiceTest.java` | 测试 | S4–S10 行为测试 |
| `central-server/src/test/java/.../service/GuideLoginContractTest.java` | 语义锁 | S11–S12 源码级真红 |

**改动既有文件**：`handler/ReportGCMsgHandler.java`（8193 分支顶号判定 + 追加命令投递、
`configure` 扩展）、`bootstrap/CentralRuntimeBootstrap.java`（显式 new + configure + 注入）、
`central-server/src/main/resources/schema.sql`（追加 `gameuser_guide` 表）、
`repository/JdbcStatusRepository.java`（启动壳 DDL 补 `gameuser_guide`，满足 SQLite 建表清单一致性门禁）、
`config/cs/CsConfigConsts.java`（追加 `DEV_UNLOCK_CFG_PATH`）。

依赖方向 SHALL 为 controller（`ReportGCMsgHandler` / `GuideLoginCommand`）→ service
（`GuideLoginService`）→ dao（`GuideStepDao` / `DevUnlockCfgManager`）→ pojo（`GuideStepState`），
单向、无跨层穿透；三套契约族互斥，不混用。

## Risks / Trade-offs

- [既有登录在连接虚拟线程写已登记基线，新增命令在全局 actor，两者时序可能交错] →
  顶号判定读既有 `UserBattleInfo` 后立即 return 或放行；`GuideLoginCommand` 只在放行的登录分支末尾
  投递，命令体内只处理引导进度（不写 `UserStatusService` 状态），两段状态互不共享可变对象。
- [`schema.sql` 是 MySQL 语法（`ENGINE=InnoDB` / `AUTO_INCREMENT`），ALL_IN_ONE 用 SQLite] →
  新增表 SHALL 用两库都接受的朴素 `CREATE TABLE IF NOT EXISTS` 且不带存储引擎子句；
  运行期建表验证列入验证任务，SQLite 差异留【待确认】。
- [错误码负值口径未对齐] → 沿用 `CentralMatchConsts` 小整数口径新增
  `ERR_GUIDE_USER_FORBIT`，与 C++ `EFBAllErrorCode` 逐一对齐留【待确认】，SHALL NOT 直接塞负值。
- [顶号判定读 `getBattleInfo()` 时 `User` 未加载] → 只在 `getUserInfoObject(userId)` 非空且
  `getBattleInfo()` 非空时判定；其余按 C++ `CheckIfInGuideBattle` 的短路语义放行。
- [把 `Debug` / `SkipGuide` 配置读成全局静态] → 由 `DevUnlockCfgManager` 实例持有，
  启动壳显式注入，SHALL NOT `static` 可变状态（A2 / 规则 1）。
- [真机未验证被写成闭环] → Unity 真机全流程属评估 change 3.1，保留未勾选。

## Migration Plan

新增类与既有 handler 分支扩展，按**停服更新**发布（A10 结构变更：新增方法 / 字段 /
`implements` 属 P1/P6，SHALL NOT 走热更 patch）。`gameuser_guide` 表用
`CREATE TABLE IF NOT EXISTS` 幂等追加，不改动既有 `players` 等表；回滚 = 回退本段本地 commit
（未 push）。新号首次登录会补建空进度行，老号无行时按空进度串处理并惰性补行，SHALL NOT 破坏
既有登录。

## Open Questions /【待确认】

1. **【待确认】** Unity 客户端对 `GuideCSStepInfo`(300) 的解析与表现未交叉验证，协议契约以
   `ThirdFunc/ProtoFile/GSToGC.proto` 为准（继承评估 change Open Questions 2）。
2. **【待确认】** `eEC_GuideUserForbit` 与 `eEc_ExistGuideTaskId` 等负值 vs Java 小正整数口径
   逐一对齐（继承 `port-cs-guide-battle-creation-entry` D4）。
3. **【待确认】** `gameuser_guide` 表在 ALL_IN_ONE 的 SQLite `./data/dev.db` 与集群 MySQL 下的
   实际建表 / 联查形态；本 change 只做 schema 追加与参数绑定 SQL，真机落库联调留后续。
4. **【待确认】** 老号 Redis 缓存 `guideStr` 的等价加载路径（Java 无 Redis 缓存层实现），
   本 change 走 `gameuser_guide` 表加载，缓存层对齐留后续 change。

## Architecture Principles Compliance

| # | 原则 | 本 change | 落实位置 |
|---|---|---|---|
| 1 | SRP | 触及 | 状态 / dao / 下发服务 / 命令 / 常量各司一职 |
| 2 | OCP | 触及 | 经既有 `othermsgid` 分发与 `commandSink` 扩展，SHALL NOT 改框架分发函数 |
| 3 | LSP | 不涉及 | 不新增继承关系 |
| 4 | DIP | 触及 | 依赖经 `configure(...)` 显式注入，SHALL NOT new 低层实现于 service 内 |
| 5 | ISP | 触及 | 沿用 `Runnable` / `Consumer<Runnable>` / `SimpleMessageHandler` 窄接口 |
| 6 | LoD | 触及 | service 经 dao 具名入口取状态，SHALL NOT 穿透到内部 Map |
| 7 | CARP | 触及 | 组合注入而非继承复用 |
| 8 | A1 BattleSession 边界 | 不涉及 | 不触碰 `BattleSession` |
| 9 | A2 编译期 DI / 无 Spring | 触及（重点） | D6 显式 new + configure；SHALL NOT `getInstance()` / 容器反查 / Spring 注解；配置只在构造期从 XML 读 |
| 10 | A3 VirtualExecutors | 不涉及 | SHALL NOT 新建虚拟线程，复用全局 actor 命令队列（框架自身线程模型） |
| 11 | A4 Nacos 无兜底 | 不涉及 | 不改服务发现 |
| 12 | A5 路由唯一归属 | 触及 | 8195 / 8240 认领者保持唯一；300 经 24581 下发，SHALL NOT 新建 `@MessageHandler(300)` |
| 13 | A6 完整复刻 / 无死代码 | 触及（重点） | 逐项对齐 C++ 行号；D7 SHALL NOT 照抄 16434 / 8225 / `CompSSGuideBattle` |
| 14 | A7 实体 GUID | 不涉及 | 不产生 battle 内 objguid |
| 15 | A8 线格式冻结 | 触及（重点） | 五个 `.proto` 零改动；`NetUtils.sendMsg` 既有帧格式，SHALL NOT 混用两种线格式 |
| 16 | A9 外部源码只读 | 触及（重点） | C++ / Unity 仅 Read / Grep；引用绝对路径 + 实测行号 |
| 17 | A10 一文件一主体 | 触及（重点） | 6 个新 `.java` 各一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / 任何 switch；分支用 if-else 等值比较 |
| 18 | A10 结构变更 / patch | 触及 | 新增类、改 `configure` / `implements` 属 P1/P6，停服更新发布 |
| 19 | A10 四层卫生 J1–J9 | 触及（重点） | 常量进 `GuideProgressConsts` / `CsConfigConsts`（J1）；各新类恰好一个契约（J2/J3）；无 `transient`（J4）；pojo 不持上层窄接口字段（J5）；实体只存 id 键（J6）；状态写走 dao 具名入口、service 无 setter 调用（J7）；无业务 `*Utils`（J8）；无 `BattleSession` 字段（J9） |
| 20 | 源文件规模 | 触及 | 每类远低于 2000 / 每方法远低于 200 有效行，SHALL NOT 加进 `java_size_allowlist.txt` |

补充门禁（规则级）：`.codebuddy/rules/线程归属与零额外加锁规则.md`（`check_all.py` step 3，
SHALL NOT 扩基线）、`.codebuddy/rules/JVM热更友好编码规范.md`（step 5/6）、
`.codebuddy/rules/Java源文件规模规范.md`（step 12）、`移植文档沉淀规则.md`（归档前 doc-syncer，
token=`cs`）。

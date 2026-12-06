# Design（2026-12-06 · 修复 SS 装配期 owner 线程 NPE）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 上一轮是否生效 | 是：`logs/central-server.log:635` `Sent CreateBattle to SceneServer: battleId=1, ssId=1`；`no such table` / `JDBC query failed` 在新日志中均为 0 |
| 新报错 | `logs/scene-server.log:2518` `ERROR BattleMessageService - Error handling create battle message for user: 2`，NPE `Cannot invoke "Thread.getName()" because BattleSession.getProcessingThread() is null` |
| 堆栈 | `EnhancedBattleSessionManager.addPlayerToBattle(:176)` → `BattleMessageService.handleCreateBattle(:147)` → `BattleMessageRoutingService.routeCreateBattleMessage(:40)` → `CreateBattleHandler.handle(:53)` |
| 前置日志 | `Created new battle session (pending start): battleId=1, type=MATCH, mapId=1001` → `Added player 恒云恶灵 to battle 1` → NPE，装配成功只挂在日志上 |
| 后果 | `CreateBattleResponse,battleId=-1,success=false,message=Error creating battle` → CS `[BATTLE_FLOW] CreateBattle rejected by Scene, rolled back` → SS `Battle 1 is not running, ignoring message: 16386` / `EnterBattle submit failed` / `Sent AskRet ... errorCode=2` |
| 设计时序 | `BattleMessageService.java:152-154`：填充玩家/AI 后「全部战斗状态写入完成后才启动 owner 线程，靠 Thread.start() 发布边保证可见性」；`EnhancedBattleSessionManager.startBattle`(:130) 才 `session.start()` |
| 线程绑定 | `BattleThreadContext.processingThread` 由 `bindProcessingThread`(:112) 写入，只在 `BattleActorRuntime.start()` 之后非 null；`getProcessingThread()` 是普通 getter，允许为 null |
| 缺陷行 | `EnhancedBattleSessionManager.java:174-176` 的 `LOGGER.info(... thread={}, ..., session.getProcessingThread().getName())` |
| 测试盲区 | `BattleMessageServicePhaseDeadlineTest` 与 `BattleMessageServiceDuplicateCreateBattleTest` 都 mock 掉 `EnhancedBattleSessionManager`，`BattleSessionRuntimeFactoryTest` 只测 `createStartedRuntime`（先启动后取线程名），无测试覆盖「pending-start session 上 addPlayerToBattle」 |
| 既有约束 | 日志英文、注释中文；`src/main/java` 一文件一主体、无 lambda / 匿名类 / switch；装配期零额外加锁（线程归属规则） |

## 决策

### D1 · 只把日志取值改成空值安全，不动装配时序

`addPlayerToBattle` 内先取局部 `Thread ownerThread = session.getProcessingThread()`，
日志末位用 `ownerThread != null ? ownerThread.getName() : "pending-start"`。

理由：`processingThread` 为 null 是**设计允许的装配期状态**，不是需要修正的竞态。
提前启动线程会破坏 `Thread.start()` 唯一发布边（A1 / 线程归属规则）；
给 `getProcessingThread()` 加兜底返回伪线程、或把日志包进 try/catch，都是掩盖症状。
`pending-start` 同时保留了诊断信息：启动后加人仍显示真实线程名。

### D2 · 新增端到端时序门禁

新增 `scene-server/src/test/java/.../battle/manager/CreateBattleThreadStartOrderTest.java`：

- **S1 装配期加人**：按 `BattleSessionRuntimeFactoryTest.newFactory()` 的先例构造真实
  `BattleSessionRuntimeFactory`（编译期图组件工厂 + `ProcessSingletonSeed`），再构造真实
  `EnhancedBattleSessionManager(new BattleSessionRegistry(), factory, new UserNetRegistry())`；
  `createBattleWithId` → 断言 `getProcessingThread() == null` → `addPlayerToBattle` 断言
  返回 true 且不抛异常 → `startBattle` → 断言线程非 null 且 `isRunning()`；
  `finally` 中 `session.stop()` 释放 actor 线程。
- **S2 建战入口成功路径**：`BattleMessageService.handleCreateBattle` 配真实 manager、
  mock `GateServerManager` / `ServerConnectionManager`（`sendBattleBaseInfo` 与
  `sendCreateBattleResponse` 对未接线通道本就有 warn 兜底），构造带 1 个真人
  `CreateBattleUserInfo` 的 `CSToSS.CreateBattle`，断言返回 true（即 `CreateBattleResponse`
  成功路径，对应日志里 `success=false` 的回退）、session 已 running、玩家数 1。
  真红方式：把 D1 改回 `.getName()` → 两例 SHALL FAIL / ERROR。

### D3 · 验收口径

1. 真红验证：回退 D1 跑 `CreateBattleThreadStartOrderTest`，记录失败，恢复后全绿。
2. 定向 `mvn -pl scene-server -Dtest=CreateBattleThreadStartOrderTest,... test`、
   全量 `mvn test`、`python scripts/ci/check_all.py` 12 步、`openspec validate --changes --specs`。
3. 运行实证：`python scripts/lastwar.py build` 重新生成 exec jar，启动 `all-in-one`，
   启动日志 SHALL NOT 含 Error handling create battle；客户端 6/6 后是否进选择英雄由用户
   侧 Unity 联调确认（本环境无法触发客户端匹配，SHALL NOT 宣称已验证客户端表现）。

## Risks / Trade-offs

- **[诊断信息]** pending 阶段的 `thread=` 不再是真实线程名，改以 `pending-start` 标记；
  这正是该时刻的真实语义，不丢信息。
- **[范围]** 本轮只修 NPE 暴露的时序假设；`AllInOneRobotConfig` 的 `RobotClientProperties` NPE、
  CS `[BATTLE_FLOW] userId=2 state=Async not Wait before CreateBattle` WARN 不在本轮处理
  （后者不阻断建战，日志里 CreateBattle 已发出）。

## 实施复核（2026-12-06 · 收尾前）

> 以下全部验证的被测改动树为本地 commit `1d373eca`（基线 `9d96cf44`），仅本地提交、未 push。

- `EnhancedBattleSessionManager.addPlayerToBattle` 的日志取值改为
  `Thread ownerThread = session.getProcessingThread()` +
  `ownerThread != null ? ownerThread.getName() : "pending-start"`，加中文注释说明装配期
  owner 线程尚未启动。`BattleMessageService` 的装配/启动时序、`BattleThreadContext`、
  proto、上一轮 SQLite 实体表逻辑均未改（git status 仅 1 个生产类 + 1 个新测试类 +
  change 产物）。
- 新增 `CreateBattleThreadStartOrderTest`（真实 manager + 真实 `BattleSessionRuntimeFactory`）：
  S1 复现 pending-start 加人再启动，S2 用 `BattleMessageService.handleCreateBattle` 端到端
  断言走成功响应路径。
- 真红验证：把修复回退成 `session.getProcessingThread().getName()` 后
  `Tests run: 2, Failures: 1, Errors: 1`，且测试日志复现生产同一条
  `Error handling create battle message` +
  `NullPointerException: Cannot invoke "java.lang.Thread.getName()" ...`；恢复后 2 例全绿。
- 定向测试：`mvn -pl scene-server -Dtest=CreateBattleThreadStartOrderTest test` → exit=0，
  `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS。
- 门禁：`check_hotswap_shape.py --all`（scanned=1293 violations=0）、
  `check_java_size.py --all`（scanned=1293 allowlist=2 skipped=2 violations=0 stale=0）、
  `check_layer_hygiene.py`（scanned=1293 violations=0）、
  `python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` `159 passed, 0 failed`。
- 全量 `mvn test`：exit=0，8 模块 BUILD SUCCESS，用例数
  158 / 1290 / 24 / 15 / 228 / 13 / 18 / 16，合计 **1762**，0 failures / 0 errors
  （完整输出存 `/tmp/mvn-test-evidence-2.log`）。
- 运行实证（**真实进程内注入一条 CreateBattle**）：
  `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` BUILD SUCCESS；
  `run` 启动后 5 个业务端口全 OPEN；用 `jshell` + exec jar 生成
  `CSToSS.CreateBattle`（battleid=9999、mapId=1001、1 个真人 userinfo）的 protobuf 字节，
  按小端 `[len][msgId=16500][payload]` 帧注入 SS 50001。新增日志实证：

  ```
  Player joined battle session: userId=2, battleId=9999, playerCount=1, thread=pending-start
  Started battle session: 9999 (Battle-9999-MATCH-1001) in thread: scene-Session-1009
  Started battle owner thread: battleId=9999
  Started battle logic processing loop for battle: 9999 ... in thread: BattleSession-9999
  CreateBattleResponse,battleId=9999,success=true,message=Battle created successfully
  Created battle 9999 (mapId=1001, type=MATCH, players=1)
  [BATTLE_FLOW] Received CreateBattleResponse from Scene: battleId=9999, ok=true
  ```

  对比修复前 `battleId=-1, ok=false` / `Battle 1 is not running` / `EnterBattle submit failed`：
  新增日志中 SS 与 CS 侧 ERROR 均为 **0**（all-in-one 仅 1 条既有的
  `AllInOneRobotConfig - Failed to initialize robot client`，与本链路无关、上轮已注明不在范围）；
  无 `no such table`。按后台任务精确停止后 5 个端口全释放，Nacos（pid 37472）未受影响。
  客户端 6/6 后进入选择英雄界面仍需 Unity 侧联调触发，本环境无法触发客户端匹配，
  该子项 SHALL NOT 记为已由本环境验证。

## 架构原则合规对照（检查清单 1–20）

| # | 原则/约束 | 结论 |
|---|---|---|
| 1 | SRP | 触碰：`addPlayerToBattle` 仍只做加人，日志取值不承载业务 |
| 2 | OCP | 不涉及：未新增扩展点 |
| 3 | LSP | 不涉及 |
| 4 | DIP | 不涉及：依赖不变 |
| 5 | ISP | 不涉及：`InBattleService` 契约不变 |
| 6 | LoD | 满足：仍只经 `session.getProcessingThread()` 取线程名，不穿透到 `BattleThreadContext` |
| 7 | CARP | 不涉及 |
| 8 | A1 BattleSession 边界 | 不涉及：不改 `BattleSession` |
| 9 | A2 DI 图 / 无 Spring | 满足：无 Spring 注解、无 `getInstance()`、无容器反查 |
| 10 | A3 VirtualExecutors | 不涉及：不新建线程 |
| 11 | A4 Nacos | 不涉及 |
| 12 | A5 路由唯一归属 | 不涉及 |
| 13 | A6 完整复刻 C++ | 不涉及：非 C++ 语义移植，是 Java 装配期时序缺陷；不同步服务器知识库 |
| 14 | A7 GUID | 不涉及 |
| 15 | A8 线格式 | 不涉及 |
| 16 | A9 外部源码只读 | 满足：只读 `java_last-war` 内日志与源码 |
| 17 | A10 一文件一主体 | 满足：改动类与新增测试类各一个顶层类型，无 lambda / 匿名类 / 嵌套类 / switch（三元表达式） |
| 18 | A10 P1/P5/P6 | 满足：不增删方法/字段/接口，不改 `implements`，仅改方法体一行日志 |
| 19 | J1~J4 | 满足：新增只方法内局部变量，无 `static final`；`EnhancedBattleSessionManager` 已声明 `InBattleService`（J2/J3）；无 `transient`（J4） |
| 20 | 源文件规模 | 满足：`addPlayerToBattle` 有效行数远低于 200，类有效行 < 2000；SHALL NOT 动 `java_size_allowlist.txt` |

新增类落点：`CreateBattleThreadStartOrderTest` 在
`scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/manager/`，
与被测类 `EnhancedBattleSessionManager` 同包（`battle/manager`，service 层装配）；
属测试门禁，`src/test` 不受源文件规模规范与热更形态门禁约束。

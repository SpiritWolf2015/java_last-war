# Design（修复战斗移动同步回推丢失）

## 立项实测

| 项 | 证据 |
|---|---|
| 客户端已就绪 | `Set local player guid!1`、进入 `PlayState`、`ServerConfig loaded`；客户端日志无移动报错 |
| 上行正常 | gate 14:47:51–54 共 125 条 `Forwarded message 16387`；SS 125 条 `Unit 113 started moving (DIR), speed: 720.0` |
| 服务端状态正常 | AI 出现 `Unit 118 started moving (TARGET)`；`MovementSyncSystem` 位置随时间推进（诊断局 `x=13238→13345→...`） |
| 下行断点 | gate `Forwarded message ... to client 1156` 最后一条 14:47:12.601；战斗开始后无 15/14 |
| 客户端表现 | `OnNetMsg_NotifyGameObjectRunState` 设 `GOSSI.fServerSpeed = movespeed/100`；`OnExecuteMove` 以 `fServerSpeed` 推进位置，缺消息 ⇒ 只旋转不移动 |
| 数值口径 | C++ `SSGameUnit.cpp:660` 下发 `GetNowMoveSped()`（`GetFPData(eEffectCate_MoveSpeed)`，上限 `c_n32MaxMoveSpeed=1100`，`HeroCfg.xml n32BaseMoveSpeed=720`）；Java `RunningState.movespeed=GameUnitUtils.getMoveSpeed(unit)=720`；客户端 `/100`=7.2 米/秒，坐标 `Pos/100`，与 720 世界单位/秒一致，数值无误 |

## 根因与修复

`EnhancedBattleSessionManager` 持有 `private GateServerManager gateServerManager;`，
构造器只接收 `sessionRegistry/runtimeFactory/userNetRegistry`，全库无任何赋值点；
`sendToUser` 与该类自身的 `broadcastToBattle` 都因 `gateServerManager == null`
静默返回。`BattleService` 自己构造注入了 `gateServerManager`，其 `broadcastToBattle`
独立实现，故全广播消息正常，掩盖缺口。

移动同步走 watcher 单播：
`MovementSyncSystem.syncIfNeeded` → `notifyGateway.sendMsgToAllWatcher(objGuid, ...)`
→ `SightSystem.aoiSendToVisibleWatchers` →
`outbound.getBattleUnicastOutboundInternal().sendToUser(...)`
→ `BattleSessionUnicastOutbound` → `EnhancedBattleSessionManager.sendToUser`。
链路本身完整（`dst` 含真人 guid=1 与 owner 兜底），卡在最后一环。

修复按 A2「显式工厂 + 启动壳构造注入」：
1. `EnhancedBattleSessionManager` 构造器增 `GateServerManager` 参数并赋值；
2. `SceneRuntimeConfiguration.enhancedBattleSessionManager` 工厂签名同步；
3. `SceneRuntimeBootstrap` 把 `gateServerManager = runtimeConfig.gateServerManager()`
   提前一行，显式传入工厂；
4. 同步 2 个直接 new 的既有测试。

SHALL NOT 用 setter 桥接、容器反查或静态单例。

## 架构原则对照

| 项 | 结论 |
|---|---|
| A1 线程边界 | 不涉及，不改线程模型 |
| A2 DI 图 / 无 Spring | 满足：显式工厂方法 + 启动壳构造注入 |
| A5 路由唯一归属 | 满足：沿用既有 `GateServerManager` 实例，不新增反查 |
| A6 完整复刻 C++ | 满足：不改协议字段与数值口径 |
| 4.2 DI 契约覆盖率 | 满足：不新增 DI 构造点，只补参数 |
| 热更 H1/H2/H3 | 满足：无新增类型/嵌套/lambda/switch |

## 验证口径

- 定向测试 + 真红（移除注入后 SHALL FAIL）、`check_all.py` 12 步、全量 `mvn test`。
- 运行实证：`python scripts/lastwar.py build` + `run`，注入带 `usernetinfo` 的
  6 人 `CreateBattle`，gate 日志 SHALL 出现 `Forwarded message 15`（`RunState`）与
  `14`（`FreeState`），SS 无相关 ERROR。

## 实施复核（2026-12-06）

- 改动：`EnhancedBattleSessionManager` 构造器增 `GateServerManager` 参数并赋值；
  `SceneRuntimeConfiguration.enhancedBattleSessionManager` 工厂签名同步；
  `SceneRuntimeBootstrap` 把 `gateServerManager` 构造提前一行显式传入；
  同步 `CreateBattleThreadStartOrderTest`、`EnhancedBattleSessionManagerDuplicateBattleTest`。
- 门禁：新增 `BattleMoveSyncOutboundWiringTest`（3 例），真红工厂传 null 后 `Failures: 2`。
- 运行实证：`battleId=99999` 以真实 gate 客户端连接 `session=1049` 作 `gcnid`，
  `Forwarded message 15 to client 1049` 24475 次、`14` 3332 次（修复前 0），
  SS 无相关 ERROR。客户端 `OnNetMsg_NotifyGameObjectRunState` 将据此设置
  `GOSSI.fServerSpeed`，`OnExecuteMove` 恢复位置推进。
- **不涉及 C++ 语义移植结论**：本轮是去 Spring Boot 后遗留的装配缺口，
  仅用 `SSGameUnit.cpp:660` / `HeroCfg.xml` 核实数值口径未偏离，未改变既有 C++ 语义理解；
  按 `移植文档沉淀规则.md` 第 4 节不派 `doc-syncer`。

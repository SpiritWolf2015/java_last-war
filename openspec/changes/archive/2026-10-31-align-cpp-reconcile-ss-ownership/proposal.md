## Why

CS 收到 SS 的对账上报（`SSToCS.SyncAllBattleInfo`，msgId=8229）后要清「孤儿战斗」。
C++ 的实现**只清理上报方 SS 名下的战斗**：
`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:19-26`
先用 `if (pBattle->GetSSID() == piSSInfo->GetSSID())` 过滤，再对差集做
`OnFinish(NULL)` + `erase` + `delete`（`:35-40`）。

Java 侧 `central-server/.../battle/BattleReconciliationService.reconcile(...)`（`:44-56`）
遍历 `battleManager.getBattleIds()` 的**全部**战斗，不按 SS 归属过滤；
且 `Battle` 模型里**没有 SS 归属字段**（`grep -rnE "ssid|ssId|SSID" centralserver/battle/` 零命中）。

- 单 SS / all-in-one 部署：行为等价，无影响。
- **多 SS 部署：任一台 SS 的对账会把其它 SS 名下的战斗误判为孤儿清掉**——玩家正在对局中被 CS 判死。

当前 `ServerConnectionManager` 是「每种服务一条连接」，多 SS 尚未落地，因此本 change 的定位是
**先把归属字段与过滤条件就位**，使多 SS 真正落地时过滤自动生效，且当前行为不回退。

## What Changes

- **上报方身份**：`SsAskRegisteHandler` 注册 SS 时把 `ssid` 记到连接（channel 属性）；
  `SyncAllBattleInfoHandler` 取出并作为「上报方身份」传给对账服务。
- **战斗归属**：`Battle` 新增 `ssId` 字段（`null` = 未登记）；建战下发 Scene 成功后由
  `MatchmakingService` 把目标 SS 的 `ssid` 写入 `BattleManager.registerSceneBattle(...)`。
- **过滤条件**：`BattleReconciliationService.reconcile(...)` 只把「归属等于上报方」的战斗纳入差集清理；
  「上报方身份未知」或「战斗归属未登记」时**跳过清理并记 warn**（漏删优于误删）。
- **续号不收窄**：`maxbattleid` 抬发号器是全局动作，C++ 也是无条件的，不受归属过滤影响。
- 不动协议、不动 `removeOrphanBattle` 的清理语义（仍不结算、不通知 SS）。

## Capabilities

### New Capabilities

- `battle-reconciliation`：`SyncAllBattleInfo` 对账的处理口径——孤儿清理的归属过滤、
  归属未知时的保守策略、以及续号动作的适用范围。

### Modified Capabilities

- 无。既有 spec 未约束对账口径。

## Impact

- **架构原则 A6（完整复刻 C++ 语义）**：补上 C++ 有、Java 缺的 `GetSSID()` 归属过滤。
- **架构原则 A5（归属唯一）**：孤儿清理的归属判定显式化，避免一台 SS 越权清理别人的战斗。
- **行为变更**：多 SS 场景下不再误清其它 SS 的战斗；单 SS 场景下若 SS 未走 `AskRegiste`
  （身份未知）则**不再清理任何孤儿**（此前会清全部）——这是刻意选择的保守方向。
- **受影响文件**：`central-server/.../handler/{SsAskRegisteHandler,SyncAllBattleInfoHandler}.java`、
  `central-server/.../battle/{BattleReconciliationService,BattleManager}.java`、
  `central-server/.../battle/model/Battle.java`、`central-server/.../service/MatchmakingService.java`；
  新增 `central-server/.../connection/SceneServerIdentity.java`；测试 `BattleReconciliationServiceTest`。
- **不涉及 C++ 语义以外的移植**，归档前需按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`。

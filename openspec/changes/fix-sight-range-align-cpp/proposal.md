## Why

联调（2026-10-27 19:02，battleId=1793098757431，mapId=1001）实证：
服务端已经建出 14 个静态建筑、8 只野怪、6 个英雄（`BATTLE_TICK units=22`），
SS 也确实发出了 GOAppear（`gate-server.log` 全会话 15 条 `Forwarded message 12 to client`），
**但客户端几乎看不到任何单位**——因为视野半径被钳到 200，而地图尺度是 30000 x 20000。

实测距离（`SightSystem` 侧）：英雄 @(7269,10018) 到最近建筑 776、到本方基地 1760、到野怪 4694。
全部 > 200 → 距离判定全部失败。

C++ 原件（`SceneServer/SSBattleMgr/SSGameUnit.h:154`）：

```cpp
virtual float GetLightDistance() { return 3000; }   // 所有单位（英雄/士兵/建筑/野怪）共用，无 override
```

- 硬编码 **3000 世界单位**，无配置来源（`conf` 下的 `n32Visibility` 在 C++ 里是死字段，`SSCfgMgr.cpp:891` 解析后无人读取）
- 同一坐标系佐证：`n32AttackDist=400`、`n32CollideRadious=50`、`c_n32CellSize=100`、地图 30000x20000；
  3000/30000 = 1/10，符合 MOBA 典型比例；200/30000 = 1/150，连一个建筑都罩不住
- Java 的 200 疑似误读了 `SSightTool.h:20` 的 `c_SightCellSize = 200`（**已废弃的格子化视野**，全库无调用点）

Java 现状（三处钳制/兜底）：

| 位置 | 现值 | 应改 |
|---|---|---|
| `sight/object/GameUnitSightAdapter.java:17` `MAX_SIGHT_RANGE` | 200.0 | 3000.0 |
| `sight/object/GameUnitSightAdapter.java:16` `DEFAULT_SIGHT_RANGE` | 35.0 | 3000.0 |
| `sight/object/GameUnitSightAdapter.java:128-137` `getLightDistance` | `min(range, 200)` | 恒 3000 |
| `battle/system/SightSystem.java:62` `DEFAULT_SIGHT_RANGE` | 35.0 | 3000.0 |
| `battle/system/SightSystem.java:1783-1793` `getSightRange` | `min(r, 200)` | 去掉钳制 |
| `gameobject/base/GameObject.java:59` `visibilityRange` | 1000 | 3000 |

另有一条更接近原件的旁路没实现：`GameUnitSightAdapter#isInSightContainer`（:82-88）是返回 false 的 TODO stub。
C++ 对应语义是 **owner 旁路**：

```cpp
// SSBattle_Scene.cpp:66-68（EnterBattle）
if (pcGO->GetLightDistance() > 0) { AddSightLight(pcGO, pcGO, pcGO->GetCampID()); }
// SSight.cpp:42-46：pAsSightObj->SetOwner(this) —— 单位把 owner 设成「本阵营那个 CSSight」
// SSightMgr.cpp:79-81 / :238-241：owner == 当前 sight => 不做移除、永久可见（跳过距离判定）
```

即**同阵营（含自己）的单位对本阵营所有 watcher 无条件永久可见**；敌方才走 3000 距离圆。
这一条比单纯放大半径更能解释「本方基地/炮台看不到」。

## What Changes

- 视野半径对齐 C++：三处常量与两处 `Math.min(..., 200)` 改按 `GetLightDistance() = 3000` 的世界单位，
  并把 `GameObject.visibilityRange` 默认从 1000 提到 3000（否则仍被自己的默认值压住）
- `GameUnitSightAdapter#isInSightContainer` 实现 owner 旁路：阵营 sight 且单位阵营相同 → 可见
  （`CssSight#isCampSight()` 见 `sight/cssight/CssSight.java:153`；调用点 `CssSightMgr.java:602` 已在用这条分支）
- **不引入配置项**：C++ 是硬编码，且唯一候选配置 `n32Visibility` 在原件里是死字段，不要按它读取
- 补定向测试：3000 半径内可见、3000 外不可见；同阵营建筑不受距离限制

验证口径（别把正确行为当 bug）：改完后英雄应能看到 776 的建筑与 1760 的基地；
**4694 处的野怪仍不应可见**（C++ 同理，走近才出现）。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `cssight-isinsight-integration`：可见性判定（光源半径、阵营旁路）与 C++ `CSSight`/`SSightMgr` 对齐

## Impact

- 改 `sight/object/GameUnitSightAdapter.java`、`battle/system/SightSystem.java`、`gameobject/base/GameObject.java`
- 风险：半径放大 15 倍会让单次 GOAppear 携带的单位数显著增加（同阵营还会永久可见），
  需关注广播量与客户端表现；若出现刷屏再回头评估节流
- 回归：`mvn -pl scene-server test`（视野相关：`SightNewWatcherSnapshotTest`、`CssSight*`），
  再 Unity 实测能看到建筑与靠近的野怪

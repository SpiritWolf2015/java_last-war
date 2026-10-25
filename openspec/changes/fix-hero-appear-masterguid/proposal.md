## Why

Unity 客户端进入 SceneServer 战斗场景后：**场上没有任何英雄**（自己的和 5 个 AI 队友都没有），
点摇杆 / 技能按钮客户端直接报错，完全无法操作。

服务端日志证明战斗本身是正常跑起来的（`java_last-war/logs/scene-server.log:1008-1021`）：

```
16:09:08.311 初始化英雄: userId=1, heroId=10001, nickname=Player_1
16:09:08.317 [BATTLE_BOOTSTRAP] done: battleId=1792915673104, reason=loadComplete, heroes=6, players=6
```

Gate 也确实把 11 条 `msgId=12`（`eMsgToGCFromGS_NotifyGameObjectAppear`）转发给了客户端
（`gate-server.log:186-244`），链路与心跳都正常。所以问题不在「没发」，而在「发的内容客户端不认」。

客户端日志（`unity_lastwar/output/.../output_log.txt`）给出直接证据：

```
NullReferenceException
  at VirtualStickUI.SendMove () [0x00012] in Assets/Scripts/Guis/UIPlay/VirtualStickUI.cs:130
```

`VirtualStickUI.cs:130` 是 `Entity entity = PlayerManager.Instance.LocalPlayer.RealEntity;` ——
**`PlayerManager.LocalPlayer` 一直是 null**。

`LocalPlayer` 只在 `OnNetMsg_NotifyGameObjectAppearCoroutine`
（`CGLCtrl_GameLogic_MsgHandler.cs:3178`）里赋值，条件是
`GameUserModel.Instance.IsLocalPlayer(sMasterGUID)`，而 `IsLocalPlayer` 就是
`sGUID == GameUserGUID`（`GameUserModel.cs:189-192`），`GameUserGUID` 来自 CS 下发的
`GSToGC.UserBaseInfo.guid`（= `user.getUserId()`，本局为 1）。

Java 侧 `BattleService.bootstrapBattleWorldIfNeeded` 构造 `GOAppear.AppearInfo` 时
（`BattleService.java:820-830`）**没有 `setMasterguid`**，proto2 optional 缺省 → `masterguid = 0`；
另一条路径 `SightNotifyService.buildAppearInfo:537` 用 `unit.getMasterGuid()`，而
`GameObject.masterGuid` 默认 0、`Hero` 创建处（`BattleService.java:883`）**从未 `setMasterGuid`**
→ 同样是 0。

C++ 原件里这个字段是**英雄所属玩家的 userGuid**，与英雄自己的 `objguid` 是两个不同的东西：

- `SSBattle.cpp:375/380` → `AddHero(..., piUser->GetGUID(), ...)` / `m_asBattleUserInfo[i].un64Guid`
- `SSGameUnit.cpp:1000` → `pInfo->set_masterguid(GetMasterGUID())`
- `SSGameObject.cpp:24` → `m_sMasterGUID(sMasterGUID)`（构造参数，只有一处赋值）

`masterguid = 0` 造成两个后果，正好对应两个现象：

1. 6 个英雄的 `masterguid` 全为 0 → 客户端把它们全部归并到同一个 `AccountDic[0]` 的 `Iplayer`，
   反复对同一个 player 调 `CreateEntityModel` 覆盖 `realObject` → 场上没有独立英雄实体
2. `IsLocalPlayer(0)` 恒为 false → `LocalPlayer` 永不赋值 → 摇杆 `SendMove`、技能按钮访问
   `LocalPlayer` 时报 NullReferenceException

顺带发现第二处与原件不一致（只修 masterguid 仍会「看不见英雄」）：出生点。
`BattleService.calcSpawnX/Z/Angle`（`BattleService.java:930-942`）是占位实现，返回 ±20 / 0 / 0|180，
而客户端 `ConvertPosToVector3` 是 `pos / 100`（`CGLCtrl_GameLogic_MsgHandler.cs:4474`）。
C++ 出生点来自 `SS_HeroBirthConfig.xml`（mapId 1001：Camp1 = `7069,5971,10018`、
Camp2 = `23263,5971,9949`），并对每个英雄做半径 200 的环形偏移
（`SSBattle.cpp:356-360`：`bornAngle = ((i / 2) % 3) * (2π/3)`），朝向是
`atan2(z, x) * 10000`（`SSBattle.cpp:1372-1375`）。Java 现在的 ±20 到客户端只有 0.2 米，
6 个英雄全叠在地图原点；`angle = 180` 也不在 `*10000` 量纲上。

## What Changes

- `BattleService.bootstrapBattleWorldIfNeeded` 下发 `GOAppear.AppearInfo` 时补上
  `setMasterguid(playerGuid)`（= 该英雄所属玩家的 userGuid，对齐 `SSBattle.cpp:375/380`）
- `Hero` 对象创建后 `setMasterGuid(userId)`（`BattleService.java:883` 附近），让
  `SightNotifyService.buildAppearInfo`（`SightNotifyService.java:537`）这条路径同步正确；
  语义对齐 C++ `CSSHero` 构造参数 `sMasterGUID`
- 新增 `HeroBirthConfigManager`（`scene-server/.../sceneserver/config/`）：从
  `SsLocalCfgManager.getTable("SS_HeroBirthConfig")` 按 `(mapId, camp)` 解析
  `HeroBirthCoordinates`（x,y,z）与 `Orientation`（x,y,z），对齐 `SSCfgMgrExt.cpp:15-80`
- `BattleService` 的 `calcSpawnX / calcSpawnZ / calcSpawnAngle` 改为基于该配置计算：
  出生点 = `bPos + (cos(bornAngle), 0, sin(bornAngle)) * 200`，`bornAngle = ((i / 2) % 3) * (2π/3)`；
  朝向 `angle = BattleMath.calcAngleRadTimes10000(bPosDir)`；配置缺失时告警并回退，不静默给 0
- 新增定向单测：`GOAppear.masterguid` 取值、出生点/朝向对齐 C++ 配置

## Capabilities

### New Capabilities

- `game-object-appear`：`GSToGC.GOAppear`（MsgId 12）中 `masterguid` / `objguid` /
  出生点 / 朝向的取值规则，以及客户端据此建立 `PlayerManager.LocalPlayer` 的前提条件

### Modified Capabilities

（无。现有 spec 均未约束 `GOAppear` 字段取值与英雄出生点：`battle-seat-pos-info` 只约束 MsgId 9
的座位表，`battle-state-change-code` / `battle-state-management` 只约束战斗状态广播。）

## Impact

- 改 `scene-server/.../battle/service/BattleService.java`（GOAppear 构造 + 英雄创建 + 出生点计算）
- 新增 `scene-server/.../sceneserver/config/HeroBirthConfigManager.java`
- 新增 `scene-server/src/test/.../battle/service/BattleServiceHeroAppearNotifyTest.java`
- 无 proto 改动（字段本来就在 `GSToGC.proto:932-948`）、无客户端改动、无 CentralServer 改动
- 行为影响：修复前客户端永远建不出 `LocalPlayer`，且英雄全叠在地图原点；修复后 6 个英雄按
  `SS_HeroBirthConfig.xml` 的泉水点分 3 个方位散开，玩家自己的英雄会被识别为 `LocalPlayer`，
  摇杆与技能按钮可用
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、`mvn clean install -DskipTests`，
  再用 Unity 客户端实测进战斗场景看英雄与操作

### 不在本次范围（另有根因，仅记录）

- Unity `output_log.txt` 中 `The class named 'BlGame.View.SkillWindow' is not derived from
  MonoBehaviour or ScriptableObject!` 与 `The referenced script on this Behaviour is missing!`：
  客户端打包 prefab 引用的脚本缺失，属 Unity 工程构建问题，与本次服务端字段无关
- `updateUserNetInfo ignored invalid args: guid=900000003, gameClientNetId=0`：AI 没有真实连接，
  不影响向真人玩家广播
- `calcHeroObjGuid` 的 `(battleId << 32)` 会溢出 long，但本局生成的 objguid 仍唯一且为正，
  本次不改，另开 change 处理

## Why

Unity 联调实测：地图上**看不到野怪**。但服务端其实刷出来了。

日志实证（`logs/scene-server.log` 2026-10-27，battleId=1793074690286，mapId=1001）：

```
12:20:46  连刷 8 只 wild-monster-20001~20006（level1，SS_DelayConfig MonsterDelay=15000 后到期）
12:21:31  再刷 2 只 20007/20009（level2，AdvancedmonsterDelay=60000）
BATTLE_TICK  units 从 6 变成 16，并保持到 14:09（这批野怪一直活着）
```

即：**刷新驱动是通的**（`BattleSessionRuntimeFactory.configureSession():183-185` →
`CommonWildMonsterConfigManager.applyToSession` → `BattleSession#registerCommonWildMonsterSpawnPoint` →
`BattleSpawnSystem#processCommonWildMonsterBorn` → `spawnWildMonsterNpc` → `registerUnit`），
断在"服务端有实体、客户端看不见"这一段。

scene 侧下发链路经查无类型过滤，不是瓶颈：

- `SightSystem#onUnitRegistered`（:441-454）不做类型过滤，任何单位都 `addSightObject` + `registerLight`
- `SightNotifyService#buildAppearInfo`（:523-547）`unit instanceof NPC` → ObjType_NPC + npcTypeId，含 pos/dir/hp/camp

因此断点应在更下游，候选（尚未定位到具体一处，本 change 的第一目标是把它定位清楚）：

1. `GOAppear` 字段与 C++ 不一致：`masterguid = unit.getMasterGuid()` 对野怪恒为 0
   （`GameObject.java:95`，野怪从未 `setMasterGuid`），需与 C++ `GOAppear` 的填法逐字段对照
2. GS 转发：`OrderPostToGC` 的 `usernetinfo` 是否覆盖到该玩家、`gcnid` 是否正确
   （本次同时改过对外 GUID：静态建筑走 `clientVisibleObjGuid`，动态单位不变）
3. Unity 侧按 `obj_type_id` 20001-20009 建实体的资源/配置是否存在
   （C++ 原件 `unity_lastwar/Assets/Scripts/...` 需交叉核对，该目录只读）

## What Changes

- **先做可观测性**：在 `SightNotifyService#sendUnitsAppear` / `BattleSession` 下发处补结构化日志
  （objguid / objTypeId / camp / 目标 gsid+gcnid），确认 SS 是否真的发出了 GOAppear
- 与 C++ `GOAppear` 逐字段对照（含 `masterguid`、`obj_type_id`、`camp`、`pos/dir`），不一致的补齐
- 核对 GS 转发链路与 `usernetinfo` 覆盖；必要时在 gate 侧留痕
- 若 SS 与 GS 均无问题，则结论落到 Unity 建实体侧，本 change 输出结论并转交客户端侧
  （Unity 源码只读，不在本仓库改造范围）
- 补一条定向测试锁住"野怪注册后会进入 GOAppear 下发"

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `game-object-appear`：野怪（动态 NPC）的 GOAppear 下发完整性，含字段口径与转发覆盖

## Impact

- 主要落在 `sight/notify/SightNotifyService.java` 与相关日志/测试；可能涉及 `battle/manager/BattleSession` 下发出口
- 不影响刷新逻辑本身（已验证可用），只影响可见性
- 风险：若为客户端资源缺失，服务端改不出效果；本 change 需先给出"SS 侧是否发出"的确定结论
- 回归：`mvn -pl scene-server test`，再用 Unity 实测能否看到野怪

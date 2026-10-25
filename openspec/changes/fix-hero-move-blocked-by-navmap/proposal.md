## Why

英雄已经能出现在泉水起始点了，但**谁都走不动**：点虚拟摇杆时自己的英雄会转向、然后原地踏步 / 转圈；
5 个 AI 队友同样只会选方向、位置不变。

服务端日志给出直接证据（`java_last-war/logs/scene-server.log`，战斗 `1792918829440`）：

```
17:01:54.900 单位 8235458090518970369 开始移动(DIR)，方向: Vector3{x=0.50, y=0.00, z=0.87}, 速度: 6.0
17:01:54.901 单位 8235458090518970369 停止移动 (prevMode=DIR, finished=true)
```

即**每次起步后 1 毫秒就被判成"正常结束"**。玩家英雄（`...369`，masterGuid=1）走 DIR 路径、
AI 走 TARGET 路径，两者都是同一个结果：本次运行共 175 次 `开始移动(DIR)`，每一次后面都紧跟
`停止移动(prevMode=DIR, finished=true)`。所以这不是客户端问题，也不是消息没到——Gate 确实把
大量 `16387 (AskMoveDir)` 转发到了 Scene（`gate-server.log` 17:01:54.870 起），Scene 也确实进了 `startMove`。

根因链（三处叠加）：

1. **导航地图文件根本没被加载到**
   `MapFileNavMapLoader.resolveMapFile`（`MapFileNavMapLoader.java:150-188`）的候选目录只有
   `c:/lastWar/Server_2015021/Bin/x64/Release/CSBattleMgr/Map` 与 `../Bin/...`、`../../Bin/...`，
   这些目录在当前工作区都不存在。真实的 `.map` 在
   `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/Map/1001.map`（300x200 格、160012 字节）。
   于是每次都落到 warn：
   `Nav map file not found or failed to load for mapId=1001, fallback to default empty map`

2. **fallback 地图把真实坐标全部判成越界**
   `GridNavMap.createDefaultBattleMap()`（`GridNavMap.java:86-93`）造的是
   原点 `(-2000,-2000)`、cell=1、4000x4000 的空地图，世界范围只有 `[-2000, 2000]`。
   而 C++ 的地图是 `c_n32CellSize=100`、300x200 格 → `[0, 30000] x [0, 20000]`，
   英雄泉水出生点是 `(7269, 10018)` / `(23463, 9949)` 一带（上一次 change 刚把出生点改成 C++ 真实配置）。
   `GridNavMap.isStaticBlockedAt`（`:156-161`）对越界坐标返回 `true`，于是**任何真实坐标都是"静态阻挡"**。

3. **起步预检因此必然失败**
   `GameUnit.predictStepBlocked`（`GameUnit.java:2546-2566`）恒为 true：
   - `startMove`（`:1748-1759`）：`tryTurnDirForBlocked` 试 4 个 45 度候选方向，全部越界 → `stopMove()`
   - `startMoveToTarget` / `startMoveToTargetWithPath`（`:1804-1817` / `:1870-1881`）：
     `repathToMoveTarget` 在空地图上寻不到路 → `stopMove()`
   `setDirection` 在 `stopMove` 之前已经生效，所以客户端看得到转向、看不到位移，正是"原地踏步、转圈"。

顺带确认了修复的可行性：直接解析 `1001.map` 得到 `mapId=1001, 300x200`，阻挡率约 13.5%，
6 个英雄出生点所在格子 `(72,100) (234,99) (69,101) (231,101) (69,98) (231,97)` 全部是 `0`（可走）。

### 追加根因（第一次修复后复测暴露）：写死的地图边界

按上面的方案修完后复测，英雄**能移动了**，但一移动就"跳到地图之外"，之后又卡死原地旋转。
原因是还有一组与地图无关的写死边界：

- `GameUnit.MAP_MIN_X/MAX_X/MIN_Z/MAX_Z = ∓2000`（`GameUnit.java:106-109`），
  移动 tick 里 `newX = Math.max(MAP_MIN_X, Math.min(MAP_MAX_X, rawX))`（原 `:2472-2473`）
- `MoveManager` 里还有一份 `[0, 2000]`（`MoveManager.java:32-35`）

泉水出生点 `7269 / 10018` 在这个边界之外 → 第一次 `updateMove` 就把英雄 clamp 回 2000
（一次上千单位的瞬移，客户端看到"跳到地图外"）→ 立刻 `stopMove()` → 之后 `predictStepBlocked`
在边界处仍判阻挡 → 永久卡住。修复后地图加载日志已是
`Loaded nav map: mapId=1001, size=300x200, cellSize=100.0`，所以这次与"地图没加载"无关。

C++ 里没有这种常量：越界等价于"区域不存在"（`GetRegionByDir` 返回 NULL）即阻挡，
边界本来就由地图格数决定。所以 Java 的边界也应当取自 `GridNavMap`。

### 追加根因 2（第二次复测暴露）：移动速度量纲差 120 倍

边界修好后英雄不再跳，但仍"原地旋转不动"。第三处根因是速度：

- `VirtualThreadBattleMessageHandler.DEFAULT_MOVE_SPEED = 6.0`（注释写着"m/s，粗略值"）
- 位移公式 `moveDistance = spd * deltaTime / 1000.0`（`GameUnit.java` 移动 tick），
  与 C++ `SSMoveObject::CalculateStepMoveTarget` 的
  `moveVec = dir * (GetNowMoveSped() / 1000.0f) * timeDiffMs` **公式一致**
  （`SSGameUnit.h:182`、`SSMoveObject.h:138`）
- 但 C++ 的 `GetNowMoveSped()` 来自 `HeroCfg.xml` 的 `n32BaseMoveSpeed = 720`（世界单位/秒），
  换算到客户端（`pos / 100`）约 7.2 m/s；Java 用的是 6 → **6 世界单位/秒 = 0.06 m/s**，
  慢了 120 倍，肉眼完全看不出位移
- 另外 `Hero` 构造的 speed 是占位值 `5`，而 `startMove` 里 `moveSpeed = min(speed, this.speed)`，
  即使把 6 改成更大的值也会被 `5` 卡住

## What Changes

- 移动速度对齐 C++ `HeroCfg.xml` 的 `n32BaseMoveSpeed = 720`：
  `VirtualThreadBattleMessageHandler.DEFAULT_MOVE_SPEED` 6.0 → 720.0（改为 public 便于测试引用）、
  `BattleService` 的英雄速度兜底 100 → 720、`Hero` 构造的占位 speed 5 → 720
- 移动边界改为由导航地图决定：`GridNavMap` 新增 `getMaxWorldX()/getMaxWorldZ()` 与兜底范围常量，
  `GameUnit` 用 `navMap` 的范围做 clamp（无地图时退回兜底范围），`MoveManager` 的常量同步为兜底范围
- `MapFileNavMapLoader.resolveMapFile`：候选目录补上真实存放 `.map` 的 C++ 工程路径
  （`../cpp_lastwar/conf/CSBattleMgr/Map` 及两级相对兜底），保留既有的
  `-Dlastwar.map.dir` / `LASTWAR_MAP_DIR` 覆盖能力，加载成功时打印 mapId 与格数
- `GridNavMap.createDefaultBattleMap`：从"±2000 的 cell=1 空地图"改为对齐 C++ 地图规模的空地图
  （原点 `(0,0)`、cell=100、300x200 格 → `[0,30000] x [0,20000]`，无阻挡数据），
  使 fallback 不再把真实坐标判成越界；越界仍按 C++ 语义视为阻挡
- `NavMapManager` 的 warn 日志补一句"静态阻挡信息缺失，移动不会被地图阻挡"，避免再被当成无害提示
- 新增定向单测：default 地图覆盖真实出生点、`.map` 解析、越界仍阻挡、移动边界取自地图
  （`NavMapFallbackCoverageTest` + `GameUnitMoveBoundaryTest`）

## Capabilities

### New Capabilities

- `battle-nav-map`：SceneServer 静态阻挡导航地图（C++ `CSBattleMgr/Map/*.map`）的加载来源与
  fallback 语义，以及它对英雄移动起步预检的影响

### Modified Capabilities

（无。现有 spec 均未约束导航地图：`game-object-appear` 只约束 GOAppear 字段与出生点取值。）

## Impact

- 改 `scene-server/.../move/astar/MapFileNavMapLoader.java`（候选路径）与
  `scene-server/.../move/astar/GridNavMap.java`（fallback 尺寸）
- 改 `scene-server/.../move/astar/NavMapManager.java`（日志文案）
- 新增 `scene-server/src/test/.../move/astar/NavMapFallbackCoverageTest.java`
- 无 proto 改动、无客户端改动；`createDefaultBattleMap` 还被 `BattleSession.DEFAULT_NAV_MAP` 与
  `BattleMapNpcManager` 用作兜底，改尺寸后这些兜底同样变为全图可走（更符合"无地图数据"的语义）
- 行为影响：修复后 Scene 能加载 `1001.map`，英雄按真实地形移动；即便加载不到，也不会因为
  fallback 地图过小而彻底走不动
- 风险：`createDefaultBattleMap` 尺寸变化会影响依赖"越界即阻挡"的既有测试，需跑全量 `mvn test` 确认
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、`mvn clean install -DskipTests`，
  再用 Unity 客户端实测摇杆移动与 AI 走位

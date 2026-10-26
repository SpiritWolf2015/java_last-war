# battle-nav-map Specification

## Purpose

约定 SceneServer 静态阻挡导航地图（C++ `CSBattleMgr/Map/<mapId>.map`）的加载来源、文件格式与 fallback 语义，以及地图范围对移动边界、英雄起步预检和移动速度量纲的影响，确保地图缺失或坐标越界时英雄仍能正常移动。

## Requirements


### Requirement: Scene SHALL 能加载 C++ 的静态阻挡地图（CSBattleMgr/Map/<mapId>.map）

SceneServer SHALL 从 C++ 的 `CSBattleMgr/Map/<mapId>.map` 读取静态阻挡；找不到文件时
SHALL 记 warn 日志并使用兜底地图，SHALL NOT 因为"文件找不到"而让英雄彻底无法移动。

对应 C++：`CSSCfgMgr::LoadMapCfg` + `LoadMapStaticData`（`SSCfgMgr.cpp:910-974`）。
文件格式：`[int32 mapId][int32 xCellNum][int32 zCellNum][byte[xCellNum*zCellNum] block]`，
`block`: 0=可走、非 0=不可走；`c_n32CellSize = 100`（`FBAll_Const.h:92`）。

#### Scenario: 工作区内自动命中 C++ 地图目录
- **WHEN** 未显式指定地图目录，且 `cpp_lastwar/conf/CSBattleMgr/Map/1001.map` 存在
- **THEN** `MapFileNavMapLoader` SHALL 加载该文件
- **AND** 日志 SHALL 出现 `Loaded nav map: mapId=1001, size=300x200, cellSize=100`

#### Scenario: 显式目录优先
- **WHEN** 设置了 `-Dlastwar.map.dir` 或环境变量 `LASTWAR_MAP_DIR`
- **THEN** SHALL 优先从该目录查找 `<mapId>.map`

#### Scenario: 加载失败时给出可自证的告警
- **WHEN** 所有候选目录都没有 `<mapId>.map`
- **THEN** SHALL 记 warn 日志，说明改用兜底地图且"静态阻挡信息缺失，移动不会被地图阻挡"
- **AND** SHALL 继续提供可用的兜底地图（见下一条 Requirement）

### Requirement: 兜底地图 SHALL 覆盖 C++ 地图的世界范围

`GridNavMap.createDefaultBattleMap()` SHALL 覆盖真实地图的世界范围，SHALL NOT 因为尺寸过小
把真实坐标判成越界阻挡。

C++ `1001.map` 为 300x200 格、`c_n32CellSize=100` → 世界范围 `[0, 30000] x [0, 20000]`；
英雄泉水出生点为 `(7269, *, 10018)` / `(23263, *, 9949)`（见 `SS_HeroBirthConfig.xml`）。

#### Scenario: 兜底地图不阻挡泉水出生点
- **WHEN** 使用 `createDefaultBattleMap()` 查询 `(7269, 10018)` 与 `(23463, 9949)`
- **THEN** `isStaticBlockedAt` SHALL 返回 false

#### Scenario: 兜底地图仍阻挡世界范围之外
- **WHEN** 查询 `x < 0`、`x >= 30000` 或 `z >= 20000` 的坐标
- **THEN** `isStaticBlockedAt` SHALL 返回 true（越界即阻挡，与 C++ 语义一致）

### Requirement: 英雄移动速度 SHALL 对齐 C++ HeroCfg 的 n32BaseMoveSpeed（720 世界单位/秒）

英雄移动速度 SHALL 为 720 世界单位/秒（客户端 `ConvertPosToVector3` 是 `pos / 100`，
即约 7.2 m/s），对应 C++ `HeroCfg.xml` 的 `n32BaseMoveSpeed = 720` 与
`SSGameUnit::GetNowMoveSped`（`SSGameUnit.h:182`、`SSMoveObject.h:138`）。

位移公式 `moveDistance = speed * deltaTime / 1000.0` 与 C++ 的
`dir * (GetNowMoveSped() / 1000) * timeDiffMs` 等价，因此**只有速度取值需要对齐**；
`min(speed, unit.speed)` 中的 `unit.speed` SHALL NOT 停留在 5 / 100 这类占位值上。

#### Scenario: 一秒推进约 720 世界单位
- **WHEN** 英雄在可走位置朝一个方向持续移动 1 秒（20 tick x 50ms）
- **THEN** 位移 SHALL 约为 720 世界单位（允许 10% 误差）
- **AND** 客户端表现为每秒约 7.2 米的正常位移，而不是"原地旋转不动"

### Requirement: 移动边界 SHALL 由导航地图决定，SHALL NOT 使用写死的坐标常量

`GameUnit` 的移动 clamp 边界 SHALL 取自当前 `GridNavMap` 的世界范围
（`originX .. originX + width * cellSize`、`originZ .. originZ + height * cellSize`）；
没有导航地图时 SHALL 退回落 `GridNavMap` 的兜底范围（`[0, 30000) x [0, 20000)`）。
代码中 SHALL NOT 保留 `∓2000` 或 `[0, 2000]` 这类与地图无关的写死边界常量。

对应 C++：越界等价于"区域不存在"（`GetRegionByDir` 返回 NULL）即阻挡，边界天然由地图格数决定。

#### Scenario: 泉水出生点起步不被边界截断
- **WHEN** 英雄位于 `(7269, 10018)` 且导航地图可走，收到一个方向的 MoveDir
- **THEN** 单次 `updateMove` 的位移 SHALL 是 `speed * deltaTime / 1000` 量级（约 0.3）
- **AND** SHALL NOT 出现上千单位的位移（被 clamp 回旧边界）
- **AND** SHALL 保持 `isMoving() == true`

#### Scenario: camp2 泉水出生点同理
- **WHEN** 英雄位于 `(23463, 9949)` 并朝 -x 方向起步
- **THEN** SHALL 朝该方向小幅推进，SHALL NOT 被 clamp、SHALL NOT 停止

#### Scenario: 地图世界范围取自 GridNavMap
- **WHEN** 使用 `createDefaultBattleMap()`
- **THEN** `getMaxWorldX()` SHALL 为 30000、`getMaxWorldZ()` SHALL 为 20000

### Requirement: 英雄起步预检 SHALL 只在真的被阻挡时停止移动

`GameUnit.startMove` / `startMoveToTarget` 的 now+100ms 起步预检 SHALL 只在目标位置确实被静态/动态阻挡时才调用 `stopMove()`
（`GameUnit.java:1748-1759` / `:1804-1817`）。

#### Scenario: 泉水点朝任意方向起步
- **WHEN** 英雄位于泉水出生点且导航地图可走，收到任一方向的 MoveDir
- **THEN** `startMove` SHALL 保持 `moving = true`
- **AND** SHALL NOT 在下一毫秒出现 `停止移动(prevMode=DIR, finished=true)`

#### Scenario: AI 追目标点起步
- **WHEN** AI 英雄以 MoveTar 方式追一个可达目标点
- **THEN** `startMoveToTarget` SHALL 保持 `moving = true`
- **AND** SHALL NOT 出现 `停止移动(prevMode=TARGET, finished=true)`（除非真的抵达或被阻挡）

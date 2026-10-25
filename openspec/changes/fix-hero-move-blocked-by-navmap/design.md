# 修复方案设计：英雄起步即停（导航地图缺失 + fallback 越界）

## 1. Context

上一次 change（`fix-hero-appear-masterguid`，已归档）把英雄出生点从占位的 ±20 改成
`SS_HeroBirthConfig.xml` 里的真实泉水坐标（mapId 1001：camp1 `7069,5971,10018`、
camp2 `23263,5971,9949`）。英雄出现正常了，但紧接着暴露出"走不动"——因为真实坐标落到了
导航地图的世界范围之外。

C++ 侧的地图与坐标（`CommonCPlus/Include/FBAll_Const.h:92`、`SceneServer/SSBattleMgr/SSCfgMgr.cpp:910-974`）：

- `c_n32CellSize = 100`，格子数来自 `.map` 文件头：`[int32 mapId][int32 xCellNum][int32 zCellNum][byte[] block]`
- `1001.map` 实测为 `300 x 200` 格 → 世界范围 `[0, 30000] x [0, 20000]`，阻挡率约 13.5%
- 阻挡数据 `bStaticBlock` 由 `LoadMapStaticData` 读入，三角阻挡 `bStaticTriBlock` 由四邻派生
- C++ 部署时从工作目录下的 `CSBattleMgr/Map/<mapId>.map` 读（`LoadMapCfg`）

Java 侧已经把这套格式移植好了（`MapFileNavMapLoader` 的 header 解析、`deriveTriBlocks`），
缺的只是"文件找不到"和"找不到时的兜底尺寸不对"这两件事。

## 2. 决策 1：补候选路径，而不是把 .map 复制进 Java 资源

可选方案：

| 方案 | 评价 |
|---|---|
| 把 4 个 `.map` 复制进 `scene-server/src/main/resources` | 数据出现第二份，C++ 改地图后 Java 不会同步 |
| 只让用户配 `LASTWAR_MAP_DIR` | 每次联调都要额外设置，且日志里的 warn 容易被忽略 |
| **补相对路径候选** | 工作区里 `cpp_lastwar` 与 `java_last-war` 同级，相对路径可自动命中；生产仍可用环境变量覆盖 |

选择补候选路径。新增：

- `../cpp_lastwar/conf/CSBattleMgr/Map`（从 `java_last-war` 启动时命中）
- `../../cpp_lastwar/conf/CSBattleMgr/Map`（从 `scene-server` 模块目录启动时命中）
- `../cpp_lastwar/Bin/x64/Release/CSBattleMgr/Map`（C++ 构建产物目录，若存在优先于 conf 副本？不——conf 是源码副本，两者内容一致，谁先命中都行）

顺序上保留"用户显式指定 > 原有 Bin 路径 > 新增 cpp_lastwar 路径"的优先级，避免改变既有部署的行为。

## 3. 决策 2：fallback 地图改成 C++ 规模，而不是"全图可走"特判

另一种改法是给 `isStaticBlockedAt` 加一个"没有阻挡数据就返回 false"的分支。但那样会让
"地图未加载"变成完全无地形约束，掩盖问题，而且 `GridNavMap` 的越界语义会和真实地图不一致。

选择改 `createDefaultBattleMap()` 的尺寸：

- 原点 `(0,0)`、cell = `MapFileNavMapLoader.DEFAULT_CELL_SIZE`（100）、300x200 格
- `staticBlocked = null`（没有数据 → 全可走），`staticTriBlocks = null`
- 世界范围 `[0, 30000] x [0, 20000]`，与 `1001.map` 同规模，真实出生点不再越界
- 越界（x<0 或 >30000 等）仍返回 `true`，保留 C++ 语义

这样即使 `.map` 加载失败，玩家也能在整张地图范围内移动，只是没有地形阻挡——fail-open 而不是 fail-closed。

## 4. 决策 3：日志要能自证

现在只打了一句 `fallback to default empty map`，容易被当成无害提示。
在 `NavMapManager` 的 warn 里补上后果说明（静态阻挡信息缺失，移动不会被地图阻挡），
并在成功加载时保留现有的 `Loaded nav map: mapId=..., size=...x...`——下次联调可直接从日志确认
走的是哪条分支。

## 4.5 决策 5：移动边界由地图决定（复测后追加）

第一次修复（加载地图 + 兜底尺寸）之后复测，英雄能移动了，但一移动就"跳到地图外"再卡死。
新增根因：`GameUnit` 里还有一组与地图无关的写死边界 `MAP_MIN_X/MAX_X/MIN_Z/MAX_Z = ∓2000`
（`GameUnit.java:106-109`），移动 tick 里用它 clamp（原 `:2472-2473`）；`MoveManager` 还有一份 `[0,2000]`。

泉水出生点 `7269 / 10018` 在界外 → 首个 `updateMove` 把英雄从泉水 clamp 回 2000
（一次上千单位的瞬移 = 客户端看到的"跳出地图"）→ 立刻 `stopMove()` → 之后在边界处
`predictStepBlocked` 仍判阻挡 → 永久卡住。这与"地图是否加载"无关，是独立的一组常量。

C++ 没有这种常量：越界等价于"区域不存在"（`GetRegionByDir` 返回 NULL）即阻挡，边界天然由地图格数决定。

选择：
- `GridNavMap` 新增 `getMaxWorldX()/getMaxWorldZ()`（`origin + cellNum * cellSize`）与兜底范围常量
  `FALLBACK_ORIGIN_X/Z`、`FALLBACK_WORLD_MAX_X/Z`
- `GameUnit` 删掉四个常量，改为 `mapMinX()/mapMaxX()/mapMinZ()/mapMaxZ()`：
  有 `navMap` 时用它，没有时用 `GridNavMap` 的兜底范围
- `MoveManager` 目前没有被战斗主路径使用，但常量同源错误，一并改为兜底范围，避免以后踩同样的坑

不选择的方案：继续把边界写成更大的常量（比如 30000）——那只是把同一个错误再犯一次，
换地图（1002/1000 的格数可能不同）时仍会错位。

## 5. 影响面

`createDefaultBattleMap()` 还有两处消费点：

- `BattleSession.DEFAULT_NAV_MAP`（`BattleSession.java:135`）：默认 navMap，改为全图可走
- `BattleMapNpcManager`（`:108` 与 `ensureNavMapLoaded`）：同上

两者都是"没有更好数据时的兜底"，语义一致。风险点是既有测试里如果有"坐标 X 被判阻挡"的断言，
会因为世界范围变大而失败——必须跑全量 `mvn test` 确认，必要时调整这些测试的坐标。

## 6. 验证

- 单测：`createDefaultBattleMap()` 对 `(7269,10018)` / `(23463,9949)` 不阻挡；对 `(-100, ...)`
  与 `(40000, ...)` 仍阻挡；`.map` 解析（用小尺寸测试文件验证 header + block + tri-block 派生）
- 人工：重启 all-in-one + Unity 客户端，摇杆移动应看到英雄持续位移（不再 1ms 后就
  `停止移动(prevMode=DIR)`），AI 应朝目标点走位
- 回滚：本 change 只改三个类 + 新增测试，直接 revert 提交即可

## 1. 导航地图文件加载路径

- [x] 1.1 `MapFileNavMapLoader.resolveMapFile` 增加候选目录：
      `../cpp_lastwar/conf/CSBattleMgr/Map`、`../../cpp_lastwar/conf/CSBattleMgr/Map`、
      `../cpp_lastwar/Bin/x64/Release/CSBattleMgr/Map`
- [x] 1.2 保持优先级：`lastwar.map.dir` / `LASTWAR_MAP_DIR` > 原有 `Bin` 路径 > 新增 `cpp_lastwar` 路径
- [x] 1.3 加载成功时日志已含 `Loaded nav map: mapId=..., size=...x...`，确认联调日志能直接看到命中

## 2. fallback 地图尺寸对齐 C++

- [x] 2.1 `GridNavMap.createDefaultBattleMap()` 改为：原点 `(0,0)`、cell=100、300x200 格、
      `staticBlocked=null`、`staticTriBlocks=null`
- [x] 2.2 尺寸常量落在 `GridNavMap`（`FALLBACK_CELL_SIZE` / `FALLBACK_CELL_NUM_X` /
      `FALLBACK_CELL_NUM_Z`），注释说明对齐 C++ `1001.map` 的格数与 `c_n32CellSize=100`
- [x] 2.3 确认 `isStaticBlockedAt` 对越界仍返回 `true`（C++ 语义不变）

## 3. 日志可自证

- [x] 3.1 `NavMapManager.loadOrDefault` 的 warn 补上后果说明：
      静态阻挡信息缺失，移动不会被地图阻挡（并保留 `-Dlastwar.map.dir` / `LASTWAR_MAP_DIR` 提示）

## 4. 定向单测

- [x] 4.1 新增 `scene-server/src/test/.../move/astar/NavMapFallbackCoverageTest.java`
- [x] 4.2 断言 `createDefaultBattleMap()` 对泉水出生点 `(7269,10018)` / `(23463,9949)` 不阻挡
- [x] 4.3 断言 fallback 世界范围外的坐标（`x<0`、`x>=30000`、`z>=20000`）仍判阻挡
- [x] 4.4 `MapFileNavMapLoader` 解析单测：用 `@TempDir` 生成的 3x2 小 `.map` 验证 header
      （mapId / 宽 / 高）与 block 数组
- [x] 4.5 真实 `1001.map` 断言：本次运行成功定位到 `../cpp_lastwar/conf/CSBattleMgr/Map/1001.map`，
      加载出 300x200 且出生点可走（定位不到时 `assumeTrue` 跳过）

## 5. 移动边界改为由地图决定（复测后追加）

- [x] 5.0a `GridNavMap` 新增 `getMaxWorldX()/getMaxWorldZ()` 与兜底范围常量
      `FALLBACK_ORIGIN_X/Z`、`FALLBACK_WORLD_MAX_X/Z`（30000 / 20000）
- [x] 5.0b `GameUnit` 删除写死的 `MAP_MIN_X/MAX_X/MIN_Z/MAX_Z`，改为 `mapMinX()/mapMaxX()/mapMinZ()/mapMaxZ()`：
      有 `navMap` 用地图范围，没有则用 `GridNavMap` 兜底范围
- [x] 5.0c `MoveManager` 的 `[0,2000]` 常量同步改为 `GridNavMap` 兜底范围
- [x] 5.0d 新增 `GameUnitMoveBoundaryTest`：泉水点起步 SHALL 正常推进（位移是 speed*dt 量级、
      不被 clamp 回边界、不被停住）；camp2 同款；地图世界范围 30000x20000

## 6. 移动速度对齐 C++ HeroCfg（第二次复测后追加）

- [x] 6.1 `VirtualThreadBattleMessageHandler.DEFAULT_MOVE_SPEED` 6.0 → 720.0，注释写明
      对齐 C++ `HeroCfg.xml` 的 `n32BaseMoveSpeed=720`（世界单位/秒，客户端 /100 后约 7.2 m/s）
- [x] 6.2 `BattleService` 英雄速度兜底 100 → `DEFAULT_HERO_MOVE_SPEED`(720)（两处：
      `u.setSpeed` 与 `heroUnit.setSpeed`）
- [x] 6.3 `Hero` 构造的占位 `speed=5` → 720（否则 `min(speed, this.speed)` 会把速度卡在 5）
- [x] 6.4 `GameUnitMoveBoundaryTest` 新增：1 秒（20 tick x 50ms）SHALL 推进约 720 世界单位

## 7. 回归

- [x] 5.1 `mvn -pl scene-server test` 通过（942 个用例；依赖"越界即阻挡"的既有测试未受影响）
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 5.4 重启 all-in-one（dev-all-in-one）+ Unity 客户端实测：摇杆移动英雄持续位移，
      AI 朝目标走位；日志里不再出现"开始移动后 1ms 就 停止移动(prevMode=DIR, finished=true)"
- [x] 5.5 核对日志：出现 `Loaded nav map: mapId=1001, size=300x200, cellSize=100`，且不再出现
      `Nav map file not found ... fallback to default empty map`

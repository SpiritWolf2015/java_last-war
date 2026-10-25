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

## 5. 回归

- [x] 5.1 `mvn -pl scene-server test` 通过（939 个用例；依赖"越界即阻挡"的既有测试未受影响）
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 5.4 重启 all-in-one（dev-all-in-one）+ Unity 客户端实测：摇杆移动英雄持续位移，
      AI 朝目标走位；日志里不再出现"开始移动后 1ms 就 停止移动(prevMode=DIR, finished=true)"
- [ ] 5.5 核对日志：出现 `Loaded nav map: mapId=1001, size=300x200, cellSize=100`，且不再出现
      `Nav map file not found ... fallback to default empty map`

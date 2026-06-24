## 1. 修改 BattleSpawnSystem 方法可见性

- [x] 1.1 将 `BattleSpawnSystem.startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint point)` 从 `private` 改为 `public`
- [x] 1.2 将 `BattleSpawnSystem.spawnWildMonsterNpc(...)` 从 `private` 改为 `public`

## 2. 在 BattleMapNpcManager 中添加门面方法

- [x] 2.1 添加 `onBornNpcFunc(long nowMillis)` 方法，委托给 `spawnSystem.processGuideBornSoldier(nowMillis)`
- [x] 2.2 添加 `doAltarBornMonster(long nowMillis)` 方法，委托给 `spawnSystem.processAltarBornSoldier(nowMillis)`
- [x] 2.3 添加 `checkWildMonsterBorn(long nowMillis)` 方法，委托给 `spawnSystem.processCommonWildMonsterBorn(nowMillis)`
- [x] 2.4 添加 `doWildMonsterBorn(CommonWildMonsterSpawnPoint point)` 方法，委托给 `spawnSystem.startCommonWildMonsterBorn(point)`
- [x] 2.5 添加 `startBornWildMonster(...)` 方法，委托给 `spawnSystem.spawnWildMonsterNpc(...)`
- [x] 2.6 添加 `doWildMonsterDead(NPC npc)` 方法，委托给 `spawnSystem.onWildMonsterDead(npc)`
- [x] 2.7 为每个门面方法添加 Javadoc 注释，标注对齐的 C++ 函数名

## 3. 更新分析文档

- [x] 3.1 更新 `details/map-npc-management.md` 中的"已对齐的函数"表格，反映门面方法的存在
- [x] 3.2 在文档中添加门面方法的说明，解释方案 C 的设计意图

## 4. 编译验证

- [x] 4.1 运行 `mvn compile -pl scene-server -q` 验证代码可编译
- [x] 4.2 检查是否有 linter 错误

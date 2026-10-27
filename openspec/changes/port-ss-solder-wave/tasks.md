## 1. 兵线配置接入

- [x] 1.1 `MapBaseConfigManager`：新增兵线出生配置记录（11 字段）与 `getSolderBornCfg` / `listSolderBornCfg`
- [x] 1.2 `AltarBornNpcConfigManager`：解析 Camp，新增 `getPathPoints` / `getPathCamp` / `getFirstSolderBornDelayMillis`

## 2. 出兵驱动

- [x] 2.1 `BattleSpawnSystem`：新增 `solderNextBornCdMillis` 与 `solderBornStates`（pos/times/super）
- [x] 2.2 新增 `initSolderBorn(mapId)`：CD = now + BatmanDelay（map1001 = 15000ms）
- [x] 2.3 新增 `processSolderBorn(nowMillis)`：照 `OnBornNPCFunc` 实现（闸门 → 遍历 path → 选兵种 → 创建 → 巡线 → 推进）
- [x] 2.4 `tick()` 增加 SOLDIER_BORN stage（现有三路不动）
- [x] 2.5 超级兵：`isSuperSolderUnlocked` 按 C++ 要求打爆该兵线全部祭坛才置位

## 3. 装配

- [x] 3.1 `BattleSession`：注入 `MapBaseConfigManager`，初始化处调 `initSolderBorn`

## 4. 测试与回归

- [x] 4.1 定向测试：配置解析（11 字段）、CD 推进（pos/times/轮间隔）、兵种选择（工程车/超级兵）
- [x] 4.2 `mvn -pl scene-server test` 通过
- [ ] 4.3 Unity 实测：开局 15s 后小兵出现并沿兵线推进

## 1. objguid 符号位污染（units=0 根因）

- [x] 1.1 `BattleRuntimeContext.composeObjGuid`：高位只取 battleId 低 31 位，符号位恒 0
- [x] 1.2 `nextSummonObjGuid` / `nextStaticNpcObjGuid` / `nextUniqueEffectId` 全部改走 composeObjGuid
- [x] 1.3 `BattleService#calcHeroObjGuid` 兜底路径同样修正

## 2. 兵线失败分支刷屏

- [x] 2.1 `processSolderBorn` 所有 continue 分支先推进 CD（max(everyTimeSpace, 1000)）
- [x] 2.2 日志改 warn + 按 pathId 节流，带真实失败原因

## 3. 装配防御

- [x] 3.1 `initSolderBorn` 包 try/catch + warn，异常不中断 configureSession

## 4. 测试

- [x] 4.1 `BattleRuntimeContextObjGuidTest`：实测 battleId 下 objguid 恒正 / 唯一 / 静态段可还原
- [x] 4.2 `SolderWaveSpawnTest` 增兵线出兵用例（battleId 高位污染场景）
- [x] 4.3 反向验证：改回 `(battleId << 32)` 后两个测试必须 FAIL
- [x] 4.4 `mvn -pl scene-server test` 通过 + 全量 `mvn test` BUILD SUCCESS
- [ ] 4.5 Unity 实测：units 正常、能移动、能放技能、小兵出现

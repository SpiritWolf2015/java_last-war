## 1. 开关载体（对齐 C++ SSFuncSwitch）

- [ ] 1.1 新增 `SceneFunctionSwitchManager`（`@Component`）：logSwitch/gmSwitch/solderSwitch/monsterSwitch/altarSwitch/logRefreshTime
- [ ] 1.2 默认全 0（对齐 C++ `SSFuncSwitch::clear()`），提供 `update(SSGameFuncSwitch)` 与三路 `isXxxEnabled()`
- [ ] 1.3 `NotifySSGameSwitchHandler` 改为薄转发：注入 manager，只做写入 + 日志

## 2. 三路 gate（对齐 C++ OnAllNPCFunc）

- [ ] 2.1 【待确认先行】确认 Java 是否存在独立于引导战的兵线小兵，决定 solderSwitch 的 gate 对象
- [ ] 2.2 `BattleSpawnSystem#tick`：`solderSwitch → GUIDE_BORN`、`altarSwitch → ALTAR_BORN`、`monsterSwitch → WILD_BORN`
- [ ] 2.3 开关经 `BattleSession` 注入（`BattleSpawnSystem` 由 session 构造，遵循拆分规则不做静态取 bean）

## 3. 总闸与首兵延迟（对齐 C++ m_bIsCanRushNpc）

- [ ] 3.1 `BattleSession#refreshBattleRushTimingState` 接入 `SS_DelayConfig.xml`（对应 `eDelay_Solder`），修 `setBattleRushDelayMillis` 零调用方
- [ ] 3.2 `processSpawnTick` 增加 `battleRushNpcUnlocked` 门控（未开闸不出兵）
- [ ] 3.3 `battleRushNpcTimeMillis` 补 `+UICInitSpanTime` 等价量【待确认 Java 等价配置】

## 4. CS 侧发送端（必须同批，否则线上出兵全关）

- [ ] 4.1 `CsCfgFanoutService#sendGameLogSwitch` 补齐六个字段（三路默认 1，对齐 `CSGlobalCfg.cfg` 线上取值）

## 5. 测试与回归

- [ ] 5.1 门控单测：默认全关时三路均不出；置 1 后出；单独关一路不影响其它两路
- [ ] 5.2 `mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,AltarBornSoldierSpawnTest" test`
- [ ] 5.3 全量 `mvn test` BUILD SUCCESS
- [ ] 5.4 联调：日志确认三路收到 1；置 0 时对应路不出兵

## 1. 开关载体（编译期 DI 图装配，SHALL NOT 用 @Component）

- [ ] 1.1 新增 `SceneFunctionSwitchManager implements InBattleDao`（`scene-server/.../config/`）：6 字段默认全 0，对齐 `SSFuncSwitch::clear()`
- [ ] 1.2 提供 `update(SSGameFuncSwitch)`（逐字段 >0 转布尔）与 `isSolderEnabled()/isAltarEnabled()/isMonsterEnabled()`（及 log/gm/refreshTime getter）
- [ ] 1.3 `SceneRuntimeBootstrap` 显式 `new` 一次，加入 `ProcessSingletonSeed` 具名字段，`ProcessSingletonModule` 加 `@Provides @Singleton`
- [ ] 1.4 `SceneHandlerConfiguration.notifySsGameSwitchHandler(manager)` 注入同一实例；`NotifySSGameSwitchHandler` 删除 6 个字段，只做 `update(msg)` + 日志
- [ ] 1.5 `check_di_contract_coverage.py` 与 `SceneServerLayerContractTest` 校验新类恰好一个契约、依赖单向

## 2. 三路 gate（对齐 C++ OnAllNPCFunc；2.1 已裁定）

- [ ] 2.1 【已裁定】`solderSwitch → SOLDIER_BORN`（C++ `OnBornNPCFunc`=`CheckBornSolder`；`port-ss-solder-wave` 已实现独立兵线系统），`GUIDE_BORN` 保持无条件
- [ ] 2.2 `BattleSessionModule.provideBattleSession(...)` 新增 manager 参数 → `BattleAssembler` 构造器 → `BattleSpawnSystem` 构造器注入
- [ ] 2.3 `BattleSpawnSystem#tick`：`WILD_BORN ← monsterSwitch`、`ALTAR_BORN ← altarSwitch`、`SOLDIER_BORN ← solderSwitch` 三路独立 if；`GUIDE_BORN` 不动

## 3. 总闸与首兵延迟（对齐 C++ m_bIsCanRushNpc；产物已重定性）

- [ ] 3.1 【已落地，仅订正产物】`setBattleRushDelayMillis` 已有调用方 `CommonWildMonsterConfigManager.java:63`（`batmanDelayMillis`）；`refreshBattleRushTimingState:1419-1433` 已实现时间判据，SHALL NOT 重复实现
- [ ] 3.2 总闸落在 `BattleSpawnSystem#tick`：`spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis` 时四路 stage 一并不执行，对齐 C++ `if (m_bIsCanRushNpc) OnAllNPCFunc(t)`；解锁时刻由 `initSolderBorn` 复用首兵延迟写入。实证订正：`BattleSession.battleRushNpcUnlocked` 仅在 startBattle / 重连快照刷新（直接判定会永久关死出兵），且 `BattleSession.java` 是 DI 构造点、改动会触发增量契约门禁，故不碰它
- [ ] 3.3 【已裁定 / 有意偏差】Java 无 `GetUICInitSpanTime()` 等价量；`BattleSpanTime` 已下发 `battleRushNpcTimeMillis`（= 解锁时刻），显式留【待确认】段落，SHALL NOT 硬造配置

## 4. CS 侧发送端（必须同批，否则线上出兵全关）

- [ ] 4.1 `CsCfgFanoutService#sendGameLogSwitch`（`:260-265`）补齐六字段：`setLogWitch(1)` / `setGmWitch(1)` / `setSolderwitch(1)` / `setMonsterwitch(1)` / `setAltarsolderwitch(1)` / `setLogrefshtime(120000)`，值对齐 `conf/CSConfig/CSGlobalCfg.cfg` 线上实测
- [ ] 4.2 SHALL NOT 新增 `ServerConfig.xml` 键（避免破坏 `ServerConfigXmlTest` 键数断言）；用 private static final 常量并注明 C++ 来源
- [ ] 4.3 CS 契约测试锁定六字段齐备、三路 = 1

## 5. 测试与回归

- [ ] 5.1 门控单测：默认全关时三路不执行；置 1 后执行；单独关一路不影响其它；`GUIDE_BORN` 始终执行
- [ ] 5.2 真红：去掉 gate / 清空 CS 六字段 → 对应测试 FAIL，恢复 GREEN
- [ ] 5.3 `mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,AltarBornSoldierSpawnTest" test`
- [ ] 5.4 全量 `mvn clean test` BUILD SUCCESS + `check_all.py` 9 步 + `validate --changes/--specs` + `git diff --check`
- [ ] 5.5 联调：日志确认三路收到 1；置 0 时对应路不出兵。【待确认】本轮未跑 Unity 真机，以定向测试 + 全量回归替代，真机复验留待人工
- [ ] 5.6 派 doc-syncer（token=ss）回写 ss 知识库；勾选全部 tasks、逐批单独本地 commit（不 push）

## Scenario → 验收映射

| Scenario | 验收项 / 测试 |
|---|---|
| 默认不下发时不出兵 | 5.1 门控单测 + 2.3 |
| 下发后按字段打开 | 5.1 门控单测 + 1.2 |
| 关闭一路不影响其它 | 5.1 门控单测 + 2.3 |
| 开关来源唯一 | 1.1-1.5 + `check_di_contract_coverage.py` |
| 未到首兵延迟不出兵 | 3.2 + 5.1 |
| 超过首兵延迟按开关执行 | 3.2 + 5.1 |
| CS 六字段齐备 | 4.1-4.3 |

## 裁定与实证（2026-11-26）

- 2.1 裁定：`solderSwitch → SOLDIER_BORN`；证据 `SSBattle_Func.cpp:74` +
  `port-ss-solder-wave` tasks 2.3/2.4 + `BattleSpawnSystem:127-131` 四路 stage。
- 3.3 裁定：Java 无 `GetUICInitSpanTime()` 等价量（`SSWorkThreadMgr.h:87`），
  `BattleSpanTime` 已用解锁时刻替代，登记为有意偏差 +【待确认】。
- 产物重定性：原 `@Component` 口径改为 DI 图装配；原 tasks 3.1/3.2「零调用方 / 恒 0」
  已被其它 change 落地，改为「仅订正产物」。
- C++ 线上取值：`conf/CSConfig/CSGlobalCfg.cfg` → `SS_log_switch=1`、
  `SS_log_refshtime=120000`、`SS_GM_switch=1`、三路 born switch 全 1。

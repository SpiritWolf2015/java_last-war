## 1. 开关载体（编译期 DI 图装配，SHALL NOT 用 @Component）

- [x] 1.1 新增 `SceneFunctionSwitchManager implements InBattleDao`（`scene-server/.../config/`）：6 字段默认全 0，对齐 `SSFuncSwitch::clear()`
- [x] 1.2 提供 `update(SSGameFuncSwitch)`（逐字段 >0 转布尔）与 `isSolderEnabled()/isAltarEnabled()/isMonsterEnabled()`（及 log/gm/refreshTime getter）
- [x] 1.3 `SceneRuntimeBootstrap` 显式 `new` 一次，加入 `ProcessSingletonSeed` 具名字段，`ProcessSingletonModule` 加 `@Provides @Singleton`
- [x] 1.4 `SceneHandlerConfiguration.notifySsGameSwitchHandler(manager)` 注入同一实例；`NotifySSGameSwitchHandler` 删除 6 个字段，只做 `update(msg)` + 日志
- [x] 1.5 `check_di_contract_coverage.py` 与 `SceneServerLayerContractTest` 校验新类恰好一个契约、依赖单向

## 2. 三路 gate（对齐 C++ OnAllNPCFunc；2.1 已裁定）

- [x] 2.1 【已裁定】`solderSwitch → SOLDIER_BORN`（C++ `OnBornNPCFunc`=`CheckBornSolder`；`port-ss-solder-wave` 已实现独立兵线系统），`GUIDE_BORN` 保持无条件
- [x] 2.2 `BattleSessionModule.provideBattleSession(...)` 新增 manager 参数 → `BattleAssembler` 构造器 → `BattleSpawnSystem` 构造器注入
- [x] 2.3 `BattleSpawnSystem#tick`：`WILD_BORN ← monsterSwitch`、`ALTAR_BORN ← altarSwitch`、`SOLDIER_BORN ← solderSwitch` 三路独立 if；`GUIDE_BORN` 不动

## 3. 总闸与首兵延迟（对齐 C++ m_bIsCanRushNpc；产物已重定性）

- [x] 3.1 【已落地，仅订正产物】`setBattleRushDelayMillis` 已有调用方 `CommonWildMonsterConfigManager.java:63`（`batmanDelayMillis`）；`refreshBattleRushTimingState:1419-1433` 已实现时间判据，SHALL NOT 重复实现
- [x] 3.2 总闸落在 `BattleSpawnSystem#tick`：`spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis` 时四路 stage 一并不执行，对齐 C++ `if (m_bIsCanRushNpc) OnAllNPCFunc(t)`；解锁时刻由 `initSolderBorn` 复用首兵延迟写入。实证订正：`BattleSession.battleRushNpcUnlocked` 仅在 startBattle / 重连快照刷新（直接判定会永久关死出兵），且 `BattleSession.java` 是 DI 构造点、改动会触发增量契约门禁，故不碰它
- [x] 3.3 【已裁定 / 有意偏差】Java 无 `GetUICInitSpanTime()` 等价量；`BattleSpanTime` 已下发 `battleRushNpcTimeMillis`（= 解锁时刻），显式留【待确认】段落，SHALL NOT 硬造配置

## 4. CS 侧发送端（必须同批，否则线上出兵全关）

- [x] 4.1 `CsCfgFanoutService#sendGameLogSwitch`（`:260-265`）补齐六字段：`setLogWitch(1)` / `setGmWitch(1)` / `setSolderwitch(1)` / `setMonsterwitch(1)` / `setAltarsolderwitch(1)` / `setLogrefshtime(120000)`，值对齐 `conf/CSConfig/CSGlobalCfg.cfg` 线上实测
- [x] 4.2 SHALL NOT 新增 `ServerConfig.xml` 键（避免破坏 `ServerConfigXmlTest` 键数断言）；用 private static final 常量并注明 C++ 来源
- [x] 4.3 CS 契约测试锁定六字段齐备、三路 = 1

## 5. 测试与回归

- [x] 5.1 门控单测：默认全关时三路不执行；置 1 后执行；单独关一路不影响其它；`GUIDE_BORN` 始终执行
- [x] 5.2 真红：去掉 gate / 清空 CS 六字段 → 对应测试 FAIL，恢复 GREEN
- [x] 5.3 `mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,AltarBornSoldierSpawnTest" test`
- [x] 5.4 全量 `mvn clean test` BUILD SUCCESS + `check_all.py` 9 步 + `validate --changes/--specs` + `git diff --check`
- [x] 5.5 联调：日志确认三路收到 1；置 0 时对应路不出兵。【待确认】本轮未跑 Unity 真机，以定向测试 + 全量回归替代，真机复验留待人工
- [x] 5.6 派 doc-syncer（token=ss）回写 ss 知识库；勾选全部 tasks、逐批单独本地 commit（不 push）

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

## 验证证据（2026-11-26）

- **定向回归**：批次 B 的 spawn 相关 20 用例 + `BattleLayerContractTest` 40 用例全绿；
  新增 `SceneFunctionSwitchGateTest` 8 用例、`CsFuncSwitchFanoutTest` 2 用例全绿（合计 10）。
- **真红（5.2）**：3 个破坏点均 `RED_EXIT=1` / 恢复 `GREEN_EXIT=0`，恢复后字节校验
  `gate_ok / unlock_ok / cs_field_ok` 全 True：
  - S1 去掉 `if (functionSwitch.isMonsterEnabled())` → `tickWithAllOffRunsOnlyGuideBorn` FAIL；
  - S2 清空 CS `.setSolderwitch(...)` → `fanoutCarriesAllSixFields` FAIL；
  - S3 去掉总闸 `spawnWindowUnlockAtMillis` 判定 → `tickBeforeUnlockIsFullyGated` FAIL。
- **全量回归**：`mvn clean test` BUILD SUCCESS，1555 tests / 0 failures / 0 errors。
- **门禁**：`python scripts/ci/check_all.py` 9 步 ALL CHECKS PASSED
  （encoding / language / battle-no-lock / di-contract coverage / hotswap shape /
  hotswap structural diff(report) / spotless / checkstyle / layer contract gate）；
  `di-contract: points=88 compliant=19 exempt=11 allowlisted=58 changed=19 violations=0 stale=0`；
  `hotswap-shape: mode=all scanned=1246 violations=0`。
- **openspec**：`validate --changes` 8 passed / 0 failed；`validate --specs` 124 passed / 0 failed；
  delta spec `specs/battle-spawn-func-switch/spec.md` 含 `# Spec Delta` 与真实 `## Purpose`。
- **diff**：`git diff --check` CLEAN。
- **C++ 行号复核**：2026-11-26 经 `grep -n` 实测，`SSBattle.cpp` 三路在 `:588-604`、
  总闸在 `:553-567`；`SSBattle_Func.cpp:74`、`SSCfgMgr.h:38`、`SSCfgMgr.cpp:1686` 等引用准确。
  change 产物中的早期快照行号语义指向不变，端点差异已在
  `details/09-出兵系统-SS功能开关与出生Tick门控.md` §9.1 完整登记。
- **doc-syncer（token=ss）回写**：新增
  `details/09-出兵系统-SS功能开关与出生Tick门控.md`；追加 `details/00-索引与写作约定.md`
  条目、`08-Java迁移代码对照表.md` §33、`02-C++战斗状态机与Battle生命周期.md` §15；
  按目标文件实测行尾逐字节追加，`git diff --check` 通过。
- **5.5 真机联调**：本轮未跑 Unity 真机三路开关复测，按【待确认】留待人工；
  以定向测试 + 真红 + 全量回归替代，SHALL NOT 写成已通过。

## 本地提交序列（均未 push）

- `24d7223d` 实证重定性产物（批次 A 前）
- `69462271` 批次 A：DI 装配开关载体 + handler 薄转发
- `164bdef9` 批次 B：三路 gate + 总闸 + 注入链
- `62d56e19` 批次 C：CS 发送端补齐六字段
- 收尾 commit：勾选 tasks + 新增定向测试 + 验证证据 + ss 知识库回写

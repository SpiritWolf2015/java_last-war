# 出生门控：把 C++ SSFuncSwitch 与 m_bIsCanRushNpc 移植到 Java

## 1. Context（2026-11-26 全库实测重定性）

C++ 原件根：`C:/lastWar/Server_2015021/cpp_lastwar/`（只读）。

- `CSSBattle::OnAllNPCFunc`（`SSBattle.cpp:585-600`）：三路独立 if，无 else、无短路。
- `m_bIsCanRushNpc`（`SSBattle.cpp:548-562`）：时间判据（不是玩家数），gate 住
  `OnAllNPCFunc` 整个调用；`m_BattleRushNpcTime = t + GetUICInitSpanTime()`。
- `SSFuncSwitch`（`SSCfgMgr.h:38-57`）：6 字段，构造 `clear()` 全 0，靠 CS 16426 打开。
- 来源链：`conf/CSConfig/CSGlobalCfg.cfg` → `CSBattleMgr.cpp:688-698` →
  `CSToSS.SSGameFuncSwitch`(16426, `CSToSS.proto:70-79`) → `SSCfgMgr.cpp:1678-1688`。
- `OnBornNPCFunc`（`SSBattle_Func.cpp:74`）= `m_SolderSev->CheckBornSolder`，常规兵线。
- `GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)`（`SSCfgMgrExt.cpp:563`）= `mSoldeDelay`。
- 调用频率：`OnHeartBeat` 的 Playing 分支每帧（`SSBattle.cpp:548-562`）。

Java 现状（实测）：`BattleSpawnSystem.tick:127-131` 四路 stage 无条件全跑；
`BattleSession.processSpawnTick:2356` 无总闸门控；`NotifySSGameSwitchHandler` 自持
6 个 int、三路无 getter、零消费方；`CsCfgFanoutService#sendGameLogSwitch:260-265`
只 setMsgid。既有 `refreshBattleRushTimingState:1419-1433` 已实现时间判据，
`setBattleRushDelayMillis` 已有调用方（`CommonWildMonsterConfigManager.java:63`）。

## 2. 决策 1：开关载体走编译期 DI 图，SHALL NOT 用 @Component

原产物写「新增 `SceneFunctionSwitchManager`（`@Component`），进程级配置走容器 bean」，
与去 Spring Boot 目标态冲突。落地路径：

```
SceneRuntimeBootstrap 显式 new SceneFunctionSwitchManager()
  → ProcessSingletonSeed 新增具名字段（@RequiredArgsConstructor 自动生成）
  → ProcessSingletonModule @Provides @Singleton 提供给父组件
  → BattleSessionModule.provideBattleSession(...) 新增参数（子组件可读父组件绑定）
  → BattleAssembler 构造器新增参数
  → BattleSpawnSystem 构造器新增参数
```

handler 侧同一实例：`SceneHandlerConfiguration.notifySsGameSwitchHandler(manager)` →
`SceneRuntimeBootstrap` 的 handlers List。SHALL NOT 用 `getInstance()` / 静态反查 /
反射注入。`SceneFunctionSwitchManager implements InBattleDao`（进程级状态仓储），
由 `check_di_contract_coverage.py` 与 `SceneServerLayerContractTest` 校验。

## 3. 决策 2：默认全关，逐字段 >0 转布尔

对齐 `SSFuncSwitch::clear()` 与 `SSCfgMgr.cpp:1678-1688`：6 个字段初值 0；
`update(SSGameFuncSwitch)` 按 `>0` 转 boolean。SHALL NOT 在 Java 侧做「默认全开」兜底，
否则 CS 未下发时行为与 C++ 相反。

## 4. 决策 3：【待确认 2.1】裁定 —— solderSwitch gate SOLDIER_BORN

原 tasks 2.1 挂【待确认先行】：Java 是否存在独立于引导战的兵线小兵。实证结论：

- `port-ss-solder-wave`（活动 change，tasks 2.3/2.4）已新增 `processSolderBorn`
  「照 `OnBornNPCFunc` 实现」与 `SOLDIER_BORN` stage；
  `BattleSpawnSystem` 有 `SolderBornCfg` / `initSolderBorn` / `solderFirstBornDelayMillis`
  / `solderRushNpcArmed`，`SolderBornTickAction` 是独立顶层类。
- C++ `OnBornNPCFunc`（`SSBattle_Func.cpp:74`）= `m_SolderSev->CheckBornSolder`，
  即常规兵线，不是引导战按 step 出兵。
- `BattleMapNpcManager.java:43` 仍注释 `OnBornNPCFunc → processGuideBornSoldier`，属历史映射
  （引导战 `GUIDE_BORN` 对应 C++ `AddGuideNpc` 独立路径），只增不改留档。

**裁定**：`solderSwitch → SOLDIER_BORN`、`altarSwitch → ALTAR_BORN`、
`monsterSwitch → WILD_BORN`；`GUIDE_BORN` 保持无条件。三路独立 gate，关闭一路
SHALL NOT 影响其它两路（对齐 C++ 无 else、无短路）。

## 5. 决策 4：总闸放在 BattleSpawnSystem.tick，复用首兵延迟

C++ 是 `if (m_bIsCanRushNpc) OnAllNPCFunc(t)`：总闸 gate 住整个三路调用。
Java 在 `BattleSpawnSystem.tick(nowMillis)` 开头增加总闸：
`if (spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis) return;`，
未到解锁时刻四路 stage 一并不执行，对齐 C++ `if (m_bIsCanRushNpc) OnAllNPCFunc(t)`。
解锁时刻由既有 `initSolderBorn` 写入（复用 `solderFirstBornDelayMillis` 首兵延迟），
不新增配置键、不在 `BattleSession` 另叠一套计时。

> 实证订正（2026-11-26）：原稿把总闸放在 `BattleSession.processSpawnTick` 并直接判
> `battleRushNpcUnlocked`。实测该字段仅在 `startBattle()`（`BattleSession.java:763`）与重连快照
> `sendReconnectBattleTimingSnapshots`（`:1414`）里刷新，正常 tick 不刷新，直接判定会**永久关死
> 出兵**；且 `BattleSession.java` 是 DI 构造点、已被 `check_di_contract_coverage.py` 登记为存量
> `no-layer-contract`，一经改动增量门禁即要求补齐层次契约（牵连 `BattleLayerContractTest` 的形态
> 校验），超出本 change 范围。故总闸落到非 DI 构造点的 `BattleSpawnSystem`，复用其自身的首兵
> 延迟状态。`battleRushNpcUnlocked` 仍只驱动 BattleDelayTime / BattleSpanTime 下行快照，
> `setBattleRushDelayMillis` 调用方（`CommonWildMonsterConfigManager.java:63`）不改。

`BattleSpawnSystem` 自身还有 `solderFirstBornDelayMillis` 兵线 CD（`initSolderBorn` 写入），
属 `port-ss-solder-wave` 的常规兵线节奏，与总闸是两层不同语义，SHALL NOT 合并或删除。

## 6. 决策 5：【待确认 3.3】裁定 —— 登记为有意偏差，不硬造配置

C++ `m_BattleRushNpcTime = tUTCMilsec + GetUICInitSpanTime()`，
`GetUICInitSpanTime()` 返回 `CSSWorkThreadMgr::m_InitSpanTime`（`SSWorkThreadMgr.h:87`），
是进程启动到战斗开始的 UI 初始化补偿，用于 `SyncBattleSpanTime` 下发。
Java 全库检索无 `UICInitSpanTime` / `InitSpan` 等价配置或运行时量；
`BattleSession:1460-1471` 已下发 `BattleSpanTime.setSpanTime(battleRushNpcTimeMillis)`，
取值是解锁时刻 `nowMillis`，语义等价于客户端「战斗已进行时长」起点。

**裁定**：不新增 `ServerConfig.xml` 键、不硬编码常量；在 tasks 与 ss 知识库显式留
【待确认】段落，注明「C++ 进程级 UI 补偿量，Java 无等价运行时量，
`BattleSpanTime` 已用解锁时刻替代，若联调发现客户端倒计时偏差再另开 change」。

## 7. 决策 6：CS 发送端必须与 SS 门控同批

`CsCfgFanoutService#sendGameLogSwitch` 补齐六字段：
`setLogWitch(1)` / `setGmWitch(1)` / `setSolderwitch(1)` / `setMonsterwitch(1)` /
`setAltarsolderwitch(1)` / `setLogrefshtime(120000)`，值对齐
`conf/CSConfig/CSGlobalCfg.cfg` 线上实测。SHALL NOT 只改 SS 侧：
按 C++ `SSFuncSwitch::clear()` 默认全关，CS 不下发等于线上出兵全关死。

值来源用 `private static final` 常量并注明 C++ 配置文件路径与取值，
SHALL NOT 新增 `ServerConfig.xml` 键（避免破坏 `ServerConfigXmlTest` 的键数断言），
SHALL NOT 静默降级为 0。

## 8. 测试与真红

- 门控单测：默认全关时四路中三路不执行；置 1 后执行；单独关一路不影响其它；
  `GUIDE_BORN` 始终执行。
- CS 契约测试：`sendGameLogSwitch` 产出的 `SSGameFuncSwitch` 六字段齐备、三路 = 1。
- 真红：把 `BattleSpawnSystem#tick` 的 gate 去掉 → 门控单测 FAIL；
  把 CS 六字段清空 → CS 契约测试 FAIL；恢复后 GREEN。
- 回归：`mvn -pl scene-server test`、全量 `mvn clean test`、`check_all.py`、
  `openspec validate --changes` / `--specs`、`git diff --check`。

## 9. 风险

- **只改 SS 不改 CS 会把出兵全关死**：两侧同批，且 CS 契约测试锁定六字段。
- **跨模块协议字段拼写**：proto 用 `solderwitch` / `monsterwitch` / `altarsolderwitch` /
  `log_witch` / `gm_witch` / `logrefshtime`（`CSToSS.proto:70-79`），
  Java 生成方法名由 protobuf 决定，SHALL 按生成类实际签名调用，SHALL NOT 想当然。
- **战斗级对象依赖进程级单例**：`BattleSessionModule` 参数新增后 Dagger 编译期校验；
  SHALL NOT 反向让进程级 manager 持有 battle 引用。
- **产物行号漂移**：所有 C++/Java 行号开工前 `grep -n` 实测，写入 design/tasks 后
  若代码再插入行，收尾 SHALL 复核并订正。

## 10. Migration Plan

1. 批次 A：开关载体 + handler 薄转发 + DI 装配链，单独本地 commit。
2. 批次 B：SS 三路 gate + `BattleSpawnSystem#tick` 总闸门控，单独本地 commit。
3. 批次 C：CS 发送端六字段（与 SS 同批语义），单独本地 commit。
4. 批次 D：单测、真红、全量回归、doc-syncer 回写 ss 知识库、勾选 tasks，
   change 保持 ACTIVE 待 push 后归档。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单 1-18 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP 单一职责 | 满足。`SceneFunctionSwitchManager` 只做开关状态；`BattleSpawnSystem` 只做 gate 判定；`NotifySSGameSwitchHandler` 只做写入+日志；`CsCfgFanoutService` 只做组包。 |
| 2 | OCP 开闭原则 | 满足。门控通过新增 manager 注入实现，未改 `runTickStage` / 四路 Action 的对外契约。 |
| 3 | LSP 里氏替换 | 不适用。无继承体系新增；manager 只实现空标记契约。 |
| 4 | DIP 依赖倒置 | 满足。`BattleSpawnSystem` 依赖 `SceneFunctionSwitchManager`（进程级状态）而非 handler 实例；装配由 Dagger 图承担。 |
| 5 | ISP 接口隔离 | 满足。`SceneFunctionSwitchManager` 恰好实现一个空标记契约 `InBattleDao`；三套契约不混用。 |
| 6 | LoD 迪米特法则 | 满足。handler 只调 `manager.update(msg)`；battle 侧只调 `isXxxEnabled()`，不深入 CS 配置。 |
| 7 | CARP 组合复用 | 满足。组合注入，无继承复用。 |
| 8 | A1 BattleSession 边界 | 满足。`BattleSession` 本轮零改动，仍是线程边界 facade、不承载业务算法；三路 gate 与总闸都在 `BattleSpawnSystem`。 |
| 9 | A2 单例 / 无 Spring | 满足。SHALL NOT 新增 `@Component` / `@Autowired` / `@Bean` / `getInstance()`；进程级单例走 `ProcessSingletonSeed` + `@Provides @Singleton`。 |
| 10 | A3 虚拟线程 | 不涉及。不新起线程，复用既有 battle actor。 |
| 11 | A4 无静默降级 | 满足。默认全关是 C++ 语义（`clear()` 全 0），不是兜底；CS 六字段显式取自线上实测值，SHALL NOT 降级为 0。 |
| 12 | A5 路由唯一归属 | 不涉及。未触碰消息路由表。 |
| 13 | A6 完整移植 / 无死代码 | 满足。对齐 C++ 三路独立 if、总闸、`OnBornNPCFunc` 常规兵线语义；`GUIDE_BORN` 无条件是有意保留（引导战独立路径），不是照抄死代码。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 / msgpack | 满足。只改 `CSToSS.SSGameFuncSwitch` 字段赋值，不改 proto 定义、不改 msgpack 版本。 |
| 16 | A9 外部源码只读 | 满足。本轮未对 `cpp_lastwar` / `unity_lastwar` 做任何写操作。 |
| 17 | A10 一文件一主体 / 禁 lambda 等 | 满足。新增 `SceneFunctionSwitchManager` 恰好一个顶层类型，无嵌套/匿名类、无 lambda、无方法引用、无 enum-switch；门控用显式 if。 |
| 18 | A10 P1/P5/P6 结构变更 | 已标注。新增类、`BattleSpawnSystem` / `BattleAssembler` / `BattleSessionModule` 构造器与方法签名变更属 P1/P6；本 change 按停服更新发布，SHALL NOT 走热更 patch；`check_hotswap_structural_diff.py` 默认 report 只报告不阻断。 |

三套四层契约：`SceneFunctionSwitchManager` → `InBattleDao`（进程级 dao）；
恰好一个契约、不混用 `InBattle*` / `TcpSession*`、依赖沿 controller → service → dao → pojo
单向；由 `SceneServerLayerContractTest` 与 `check_di_contract_coverage.py` 双重覆盖。

## 无 C++ 语义变更声明（不适用）

本 change 明确涉及 C++ 语义移植（对齐 `SSFuncSwitch` / `m_bIsCanRushNpc`），
按 `移植文档沉淀规则.md` 收尾 SHALL 派 `doc-syncer`（server token=ss）回写
`battle/SceneServerAnalysis/` 知识库。

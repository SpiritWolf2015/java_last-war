## Context

C++ 侧「撞号即失败」的完整链路（已核实）：

| 环节 | C++ | 行号 |
|---|---|---|
| 查重 | `EnterBattle`：已存在同 GUID 单位则返回 `eEC_GameObjectAlreadyExist` | `SSBattle_Scene.cpp:36-41` |
| 创建 NPC | `AddNPC`：`EnterBattle` 非 eNormal → `ELOG` + `delete` + `return NULL` | `SSBattle.cpp:1440-1446` |
| 创建英雄 | `AddHero`：同上 | `SSBattle.cpp:1508-1514` |
| 兵线调用方 | `ELOG` 后 `continue`（**不推进 `SetNPCNextBornCDMisec`**） | `SSBattle_Func.cpp:132-139` |
| 野怪调用方 | `ELOG("add wild monster error:%d")` 后 `continue` | `SSBattle_Scene.cpp:295` |
| 祭坛兵调用方 | `if (NULL != pNpc)` 才发消息 / 更新祭坛 / 设置巡线 | `SSBattle_Scene.cpp:385-392` |
| 静态建筑调用方 | `Assert(pcGO != NULL && ...)` | `SSBattle_Scene.cpp:29-31` |

Java 现状：`UnitRegistry.registerUnit` 用 `units.put(objGuid, unit)` 覆盖，并在 `previous != unit` 时
打一条 `[UNIT_REGISTRY] duplicate objGuid=... registered, previous unit replaced`。

**是否有人依赖「重复注册 = 覆盖」语义？** 已排查：

- 生产侧所有创建路径都用「新建对象 + 新 GUID」：`nextSummonObjGuid()`（战斗内递增计数器）或
  `nextStaticNpcObjGuid(objIdx)`（配置 objIdx），撞号只在配置错误（同图重复 objIdx）或 ID 生成被破坏时出现，
  正常流程不会撞号——所以覆盖语义**没有正常功能依赖它**，它只是掩盖问题。
- 未发现「替换已有单位」的写法的调用点：所有 `registerUnit(...)` 调用点均为新建单位的首次注册
  （`BattleMapNpcManager:220`、`BattleService:1046`、`BattleSpawnSystem:453/761/800/836`）。
- 例外需要处理：**同一个 unit 对象被重复注册**（如装配流程里注册两次）。C++ 不会出现这种情形
  （`EnterBattle` 只调用一次），Java 里若出现，按「幂等成功」处理（见决策 1），避免把一个无害的
  重复调用变成失败。

## Goals / Non-Goals

**Goals:**
- 撞号时拒绝注册，保留场上原有单位；返回 `false` 让调用方能感知失败
- 各创建路径按 C++ 跳过「只有创建成功才应执行」的后续动作（入基地集合、发消息、更新祭坛、设置巡线、绑定英雄）
- 保留 Java 已有的防刷屏修复：兵线失败也要推进出兵 CD

**Non-Goals:**
- 不改 ID 生成规则（已由 `remove-unit-to-session-global-registry` 定为 C++ per-battle 序号）
- 不引入 `Assert` 式崩溃；不用异常表达「撞号失败」（调用方以返回值判断，与 C++ 的 NULL 检查同构）
- 不改 `BattleSession` 的职责边界（仍只做线程门禁 + 单行委托，遵守 A1）

## Decisions

**决策 1：撞号判定区分「同对象重复注册」与「不同对象撞号」。**
已存在的 unit 就是本次要注册的对象 → 视为幂等，返回 `true`（不改表现状，跳过重复初始化）；
已存在的是另一个对象 → 撞号，返回 `false`，不覆盖，并保留 `error` 日志（对齐 C++ 的 `ELOG`）。
理由：C++ 不存在同对象二次注册，Java 装配流程可能出现；把无害重复变成失败会引入假故障。

**决策 2：返回 `boolean` 而非抛异常。** C++ 用「返回 NULL + 调用方判空」表达失败，Java 侧最贴近的等价物是
返回 `boolean`；抛异常会把一个「预期内的配置错误」变成控制流异常，也会让调用点全都得 try/catch。

**决策 3：兵线失败必须推进 CD（刻意偏离 C++）。** C++ 的 `continue` 会跳过 `SetNPCNextBornCDMisec`
（`SSBattle_Func.cpp:150/159/166`），于是下一 tick 继续用同一个撞号 GUID 重试并刷日志；
Java 侧 7d848ef0 已修成「失败时按 `max(everyTimeSpaceMillis, 1000)` 推进 CD + 按 pathId 只打一次日志，
后续转 debug」。本 change 保留该行为，并在代码注释里写明这是对 C++ 的刻意偏离。

**决策 4：静态建筑失败记 error 日志，不用 `Assert` 崩溃。** C++ 在 `LoadMapConfigNpc` 里用 `Assert`
（`SSBattle_Scene.cpp:29-31`）；Java 不引入断言式崩溃，改为 error 日志 + 不入 `baseBuildings`，
这样配置错误可被观测，同时不会让整个战斗装配中断（与 7d848ef0「兵线是可选能力，异常不得中断战斗装配」一致）。

**决策 5：初始化动作只在注册成功时执行。** `unit.initialize()`、skillManager/statusEffectManager 装配、
`addListener` 都只在注册成功分支执行——对齐 C++：C++ 在 `EnterBattle` 失败后 `delete pcNPC`，
不会执行 `LoadPassitiveSkill()` 与 `m_BuildingBaseSet.insert(pcNPC)`。

## Risks / Trade-offs

- **[调用方未判断返回值]** → 逐调用点改造并在单测中覆盖失败分支；返回 `false` 时不执行任何后续动作。
- **[同对象重复注册被误判为撞号]** → 决策 1 的幂等分支规避。
- **[日志噪声]** → 撞号属配置错误，保留 error 级别；兵线路径沿用「按 pathId 只打一次」的既有节流。
- **[测试基线]** → 当前 1007 用例全绿；若有用例依赖覆盖语义，按决策 1 应不受影响（不同对象撞号才会失败），
  实施后跑全量确认。

## Migration Plan

1. `UnitRegistry.registerUnit` 改返回 `boolean` + 撞号拒绝；同步 `BattleSession` 门面
2. 逐调用点处理失败分支（静态建筑 → 兵线 → 野怪/祭坛兵/引导兵 → 英雄）
3. 补单测；跑 `mvn -pl scene-server -am test`（基线 1007 全绿）
4. 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（details + 08 对照表 + 00 索引）
5. 归档
## 1. 现状固化（先补证据，再改代码）

- [x] 1.1 全量 grep 固化句柄调用点清单（70 次 / 17 文件，service 内部取句柄 45 行、
      `getUnitsMap()` 18 处），写入 design.md「现状」表并注明统计口径（次数 vs 行数）与合理保留点
- [x] 1.2 补 `BattleSpawnSystemDependencyTest`：构造 SHALL NOT 回调战斗上下文的 registry getter。
      先红（`verify never` 被 `getPlayerRegistry():2236` 违反），改造后转绿；定向 13/13 通过

## 2. 窄接口注入（分批，每批跑定向测试）

- [x] 2.1 `BattleSpawnSystem`：字段收窄为 `BattleUnitLookup` / `BattlePlayerLookup`、构造显式注入
      （保留 `session` 承载其余 30+ 处战斗能力）；`BattleAssembler` 传参；同步 7 处测试构造与
      `RecordingBattleSpawnSystem` 子类（由测试传入 session）；定向 13/13 通过
- [x] 2.2 `SightSystem`：构造注入 `BattlePlayerLookup` + `UnitRegistry`（保留 `session` 承载 30+ 处能力），
      实测 26 次句柄调用统一改为字段直取；`BattleAssembler` 传参；10 个测试文件 18 处构造批量同步；
      定向 50/50 通过
- [x] 2.3 `SightContext` 改由 `SightSystem` 注入 `UnitRegistry`、`getPlayerLookup()` 返回 session；
      4 个 `sight/object/*` 的 `ctx.getPlayerRegistry()` 收敛为 `getPlayerLookup()`；
      `getUnitRegistry().getUnitsMap().get(X)` 保留 Map 语义（26 个 sight 测试 stub 依赖），测试零改动
- [x] 2.4 `BattleNotifyService`：字段/构造由 `PlayerRegistry` 收窄为 `BattlePlayerLookup`；
      复核 4 个只读方法足够（唯一用到的是 `resolvePlayerGuidByHeroObjGuid`），调用方类型兼容无需改

## 3. 收敛战斗上下文契约

- [x] 3.1 从 `BattleUnitContext` 删除 `getUnitRegistry()` / `getPlayerRegistry()`；同步改
      `AIController` / `GameUnit`（`getAllUnits()`）、`RobotSkillNotCdCondition`（`getSkillManager`）、
      `BattleSpaceService`（构造注入）、`NotifyOBUserHandler`（`getPlayerToHeroObjGuidMap`）；
      `BattleSession` 两个 public getter 保留供测试装配；scene-server 全量 1053 通过
- [x] 3.2 复核：删除 2 个句柄方法后仍有 87 个自有方法 + 继承 3 个契约，远宽于窄接口；
      已记为后续独立 change 候选（继续按能力域拆分），不在本 change 实施；结论写入 design.md

## 4. 验证

- [x] 4.1 每批命令前置 JDK 21 覆盖（`JAVA_HOME=/d/soft/green/jdk/konaJdk/21`）
- [x] 4.2 定向：第 1 批 13/13（DependencyTest / SolderWave / SolderBornHpAndMove / SpawnSystemTick）、
      第 2 批 50/50（SightSystemTest / Integration / RemoveUserFromSightCall / AddChildSightObject / DelaySend）
- [x] 4.3 全模块 `mvn test` BUILD SUCCESS（scene-server 1053、0 error）；
      中间态 scene-server 全量亦通过（0 失败）
- [x] 4.4 `openspec validate align-battle-service-player-lookup --strict` valid；`--changes` 13/13；
      checkstyle 本次改动文件无新增 WARN；spotless:apply 通过

## 5. 收尾

- [x] 5.1 勾选 tasks、同步主 spec（`openspec/specs/battle-player-lookup-injection/spec.md`）、
      归档至 `openspec/changes/archive/2026-11-05-align-battle-service-player-lookup/`；
      纯重构无 C++ 语义变更，归档说明注明不同步 SceneServerAnalysis
- [x] 5.2 本地提交（不 push）

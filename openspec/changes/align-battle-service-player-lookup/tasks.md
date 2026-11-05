## 1. 现状固化（先补证据，再改代码）

- [x] 1.1 全量 grep 固化句柄调用点清单（70 次 / 17 文件，service 内部取句柄 45 行、
      `getUnitsMap()` 18 处），写入 design.md「现状」表并注明统计口径（次数 vs 行数）与合理保留点
- [x] 1.2 补 `BattleSpawnSystemDependencyTest`：构造 SHALL NOT 回调战斗上下文的 registry getter。
      先红（`verify never` 被 `getPlayerRegistry():2236` 违反），改造后转绿；定向 13/13 通过

## 2. 窄接口注入（分批，每批跑定向测试）

- [x] 2.1 `BattleSpawnSystem`：字段收窄为 `BattleUnitLookup` / `BattlePlayerLookup`、构造显式注入
      （保留 `session` 承载其余 30+ 处战斗能力）；`BattleAssembler` 传参；同步 7 处测试构造与
      `RecordingBattleSpawnSystem` 子类（由测试传入 session）；定向 13/13 通过
- [ ] 2.2 `battle/system/SightSystem.java`：字段由 `BattleUnitContext session` 收窄为所需窄接口组合，13 处 `session.getPlayerRegistry().getPlayerToHeroObjGuidMap()` 改走窄接口方法
- [ ] 2.3 `sight/api/SightContext.java` 与 `sight/object/*`：改持 `BattlePlayerLookup`，10 处 `ctx.getPlayerRegistry()` 收敛
- [ ] 2.4 `battle/system/BattleNotifyService.java`：已注入的 `PlayerRegistry` 收窄为 `BattlePlayerLookup`（复核 4 个只读方法是否够用）

## 3. 收敛战斗上下文契约

- [ ] 3.1 全量 grep 后再从 `battle/world/BattleUnitContext.java` 删除 `getPlayerRegistry()` / `getUnitRegistry()` 句柄方法，逐个改调用点
- [ ] 3.2 复核 `BattleUnitContext` 剩余方法是否仍属「窄接口」；若仍过宽，另开 change 继续拆

## 4. 验证

- [ ] 4.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [ ] 4.2 定向：`mvn -pl scene-server "-Dtest=SightSystemTest,BattleSpawnSystemTickTest,BattleNotifyServiceTest" test`（按实际测试类名调整）
- [ ] 4.3 全模块：`mvn test`
- [ ] 4.4 `openspec validate align-battle-service-player-lookup` 通过

## 5. 收尾

- [ ] 5.1 勾选 tasks、同步主 spec、归档（纯重构无 C++ 语义变更，归档说明注明不同步 SceneServerAnalysis）
- [ ] 5.2 本地提交（不 push）

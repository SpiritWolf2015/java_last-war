## 1. 现状固化（先补证据，再改代码）

- [ ] 1.1 全量 grep 固化 23 处句柄调用点清单（`session.getPlayerRegistry()` / `ctx.getPlayerRegistry()` / `SightContext.getPlayerRegistry()`），写入 design.md「现状」表
- [ ] 1.2 补一条定向测试，断言 `SightSystem` / `BattleSpawnSystem` 构造不回调战斗上下文取 registry 句柄（先红后绿）

## 2. 窄接口注入（分批，每批跑定向测试）

- [ ] 2.1 `battle/system/BattleSpawnSystem.java`：构造显式声明 `BattlePlayerLookup` + `BattleUnitLookup`，删除 `this.playerRegistry = session.getPlayerRegistry()`；装配传参改 `battle/di/BattleAssembler.java`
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

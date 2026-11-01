## 1. 死亡心跳入口（scene-server）

- [x] 1.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java：
      onHeartBeat 在单位死亡时先调用 checkDeadState() 再 return，对齐 C++ CSSGameUnit::OnGameUnitHeartBeat
      （SSGameUnit.cpp:83-89）；恢复与移动仍只对存活单位执行。

## 2. 复活时长数据源（scene-server）

- [x] 2.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/UnitConfigManager.java：
      UnitConfig 增加 getBaseReliveSecond()（baseFp 下标 11，对齐 SSGUParameterMgr.cpp:55），
      与既有 getBaseMaxHp 同模式。
- [x] 2.2 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/Hero.java：
      增加 reliveTimeMillis 字段与读写方法（SHALL NOT 给默认兜底值）。
- [x] 2.3 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattleService.java：
      创建英雄时（第 1004 行附近）用 getHeroConfigByTypeId(heroTypeId) 取复活时长并写入 Hero。

## 3. 到期判定与复活编排（scene-server）

- [x] 3.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/recovery/BattleRecoveryAppService.java：
      新增 autoRebornHero，复用 buyRebornHero 的复位与通知步骤（复位出生点与朝向、notifyHeroReborn、
      revive(100)、updateHeroPos、notifyHeroInfoChanged），不扣金币、不改可购买次数、不发 BuyRebornSuccess。
- [x] 3.2 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java：
      增加 rebornHero(heroObjGuid) 单行委托到 BattleRecoveryAppService，SHALL NOT 承载编排细节。
- [x] 3.3 Hero.checkDeadState：未死且血量小于等于 0 则 die()；已死则先 beginReliving(deathTime 加 reliveTimeMillis)，
      到期则 session.rebornHero(objGuid)，对齐 CSSHero::CheckDeadState（SSHero.cpp:1846-1850）。

## 4. 测试与验证

- [x] 4.1 先导出 JDK 21（export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 且把 bin 加入 PATH）。
- [x] 4.2 新增定向测试：死亡英雄在 tick 中到期后 SHALL 复活（位置复位、血量回满、发出复活通知）；
      未到期 SHALL 保持死亡；NPC 死亡 SHALL NOT 复活。
- [x] 4.3 跑全量 mvn -pl scene-server test 确认既有测试不回归。
- [ ] 4.4 联调：Unity 复测英雄被打死后 SHALL 在配置的复活时间后自动复活。

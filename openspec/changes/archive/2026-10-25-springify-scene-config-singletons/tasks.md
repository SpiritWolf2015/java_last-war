## 1. 团队规则落地

- [x] 1.1 新增 .codebuddy/rules/禁止手写进程级单例.md：进程级单例一律 Spring bean，
      禁止 INSTANCE / getInstance()，禁止 getInstance() 过渡桥接，static 上下文改用实例方法或传参，
      无状态工具类例外。边界：BattleSession 及其 new 出来的 service、NPC/Skill/SkillManager
      是每战斗/每单位一份，不是进程级单例，保持 new 不动

## 2. 第一批：调用点 1~4

- [x] 2.1 GuideHurtBuildConfigManager(1)：类改 @Component / public 构造 / 删 INSTANCE / 删 getInstance()；
      调用点 BattleGuideEventService 改为经 BattleSession 取，由 BattleSessionRuntimeFactory 注入
- [x] 2.2 GuideBornNpcConfigManager(2)：调用点 BattleSpawnSystem 改为经 BattleSession 取
- [x] 2.3 HeroBirthConfigManager(4)：BattleService 字段注入、测试改 new
- [x] 2.4 跑 mvn -pl scene-server test（943 通过）

## 3. 第二批：调用点 5~14

- [x] 3.1 AltarBornNpcConfigManager(5)：类改造；调用点 BattleMapNpcManager / BattleSpawnSystem
      改为经 BattleSession 取
- [x] 3.2 CommonWildMonsterConfigManager(5)：类改造；调用点 BattleMapNpcManager /
      BattleSessionRuntimeFactory（后者是 Spring bean，直接注入）
- [x] 3.3 MapObjConfigManager(14)：类改造；调用点 BattleMapNpcManager 改为经 BattleSession 取
- [x] 3.4 跑 mvn -pl scene-server test（943 通过）

## 4. 第三批：调用点 19~34

- [x] 4.1 RobotAiConfigManager(19)：类改 @Component / public 构造 / 删 双重检查锁 instance /
      删 getInstance()；两个 @Component handler 注入；RobotHeroBehaviorTreeFactory /
      RobotPathRuntimeSupport 是静态工具类，改为经传入的 BattleSession 取
- [x] 4.2 PassiveSkillConfigManager(34)：类改造；4 个 @Component handler 注入；
      PassiveSkillManager（每战斗一份）构造时从 session 取，无容器场景显式 new
- [x] 4.3 跑 mvn -pl scene-server test（943 通过）

## 5. 第四批：调用点 68~70

- [x] 5.1 UnitConfigManager(68)：类改 @Component / public 构造 / 删 INSTANCE / 删 getInstance()；
      调用点改造：BattleSession 持有 unitConfig 字段 + BattleSessionRuntimeFactory 注入；
      robot 节点经 RobotBtUtil.unitConfigOf(unit)；NPC.isAltarBuildingForIcon/resolveAiKind 与
      GuideBattleEventRule.matchesObjType 经 session 反查；Skill.isHeroGasSkill 空安全；
      NotifyGoodsCfgList / NotifyHeroCfgList / NotifyNPCCfgList 三个 handler 注入
- [x] 5.2 SkillConfigManager(70)：类改造 + 调用点改造（SkillManager/Skill 持有，经 UnitRegistry 传入）
- [x] 5.3 跑 mvn -pl scene-server test（943 通过）

## 6. 收尾

- [x] 6.1 DamageCalculator(0)：无调用点；实为纯静态工具类（全部方法 static、无实例状态），
      按规则例外删除 INSTANCE / getInstance() / Random 字段，随机兜底改 ThreadLocalRandom.current()
- [x] 6.2 全仓库 grep 确认 11 个类的 getInstance() 与 static final X INSTANCE 均已消失
- [x] 6.3 全量 mvn test BUILD SUCCESS（common 60 / scene-server 943 / central 109 等全绿）
- [x] 6.4 mvn clean install -DskipTests BUILD SUCCESS
- [x] 6.5 重启 all-in-one：加载日志集中在容器启动阶段；Unity 客户端进战斗后
      英雄出现在泉水起始点、摇杆移动正常、野怪刷新与技能正常（2026-10-25 复测通过）

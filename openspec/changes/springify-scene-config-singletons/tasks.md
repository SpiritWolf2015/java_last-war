## 1. 团队规则落地

- [x] 1.1 新增 .codebuddy/rules/禁止手写进程级单例.md：进程级单例一律 Spring bean，
      禁止 INSTANCE / getInstance()，禁止 getInstance() 过渡桥接，static 上下文改用实例方法或传参，
      无状态工具类例外

## 2. 第一批：调用点 1~4

- [x] 2.1 GuideHurtBuildConfigManager(1)：类改 @Component / public 构造 / 删 INSTANCE / 删 getInstance()；
      调用点 BattleGuideEventService 改为经 BattleSession 取，由 BattleSessionRuntimeFactory 注入
- [ ] 2.2 GuideBornNpcConfigManager(2)：同上，并把调用点改为注入
- [x] 2.3 HeroBirthConfigManager(4)：同上（BattleService、HeroBirthConfigManagerTest）
- [x] 2.4 跑 mvn -pl scene-server test（943 通过）

## 3. 第二批：调用点 5~14

- [ ] 3.1 AltarBornNpcConfigManager(5)：类改造 + 调用点注入
- [ ] 3.2 CommonWildMonsterConfigManager(5)：类改造 + 调用点注入
- [ ] 3.3 MapObjConfigManager(14)：类改造 + 调用点注入
- [ ] 3.4 跑 mvn -pl scene-server test

## 4. 第三批：调用点 19~34

- [ ] 4.1 RobotAiConfigManager(19)：类改造 + 调用点注入
- [ ] 4.2 PassiveSkillConfigManager(34)：类改造 + 调用点注入
- [ ] 4.3 跑 mvn -pl scene-server test

## 5. 第四批：调用点 68~70

- [ ] 5.1 UnitConfigManager(68)：类改造 + 调用点注入（static 上下文逐处确认）
- [ ] 5.2 SkillConfigManager(70)：类改造 + 调用点注入（static 上下文逐处确认）
- [ ] 5.3 跑 mvn -pl scene-server test

## 6. 收尾

- [ ] 6.1 DamageCalculator(0)：类改造（@Component / public 构造 / 删 INSTANCE / 删 getInstance()）
- [ ] 6.2 全仓库 grep 确认 11 个类的 getInstance() 与 static final X INSTANCE 均已消失
- [ ] 6.3 全量 mvn test BUILD SUCCESS
- [ ] 6.4 mvn clean install -DskipTests BUILD SUCCESS
- [ ] 6.5 重启 all-in-one：加载日志集中在容器启动阶段；Unity 客户端进战斗后
      英雄仍出现在泉水起始点，野怪刷新与技能正常

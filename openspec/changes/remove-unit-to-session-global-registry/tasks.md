## 1. GameUnit 构造注入 BattleSession

- [x] 1.1 `GameUnit` 新增 `BattleSession` 字段与 `getSession()`，构造函数（GameUnit.java:827）增加 session 参数；构造函数中 SHALL 只做赋值，不做业务
- [x] 1.2 `NPC` 构造（NPC.java:264）与 `Hero` 构造（Hero.java:122）透传 session 参数
- [x] 1.3 改造 5 处 NPC 创建点传入 session：BattleMapNpcManager.java:276、BattleSpawnSystem.java:434/741/781/813、SkillEffectFactory.java:325
- [x] 1.4 删除 `GameUnit.findAttachedBattleSession()`（GameUnit.java:2144-2156）及其内部所有调用（约 13 处：1136/1156/1632/1694/1774/1830/1896/2000/2055/2082/2122/2451/3261），改为 `getSession()`
- [x] 1.5 回归：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn -pl scene-server -am test`（实际跑全量 1002 个用例，BUILD SUCCESS；编译通过即视为注入链无遗漏）
- [x] 1.6 严格按 C++：不保留 `bindSessionIfAbsent` 兜底，改为修复 8 个失败测试（测试内部类增加带 session 的构造；失败用例的 new Hero / new TestGameUnit 显式传 session）

## 2. 切换 52 处反查调用点为 unit.getSession()

- [x] 2.1 切换 `gameobject/unit` 与 `battle/*`：Hero.java:729、NPC.java:185/428/443、GuideBattleEventRule.java:159
- [x] 2.2 切换 `skill/*`：Skill.java:352/849/936/1192/1284/1330、SkillEffect.java:148/289、SkillEffectFactory.java:50/109/216/260/459/636/837/860/912/926、SkillManager.java:414
- [x] 2.3 切换 `effect/*` 与 `buff/*` 与 `damage/*`：DamageEffect.java:95、HealEffect.java:89、LeadingEffect.java:73/93、LinkEffect.java:61/143、RangeEffect.java:65、SwitchEffect.java:46、BuffInstance.java:356/373/431/433/456/458、BuffManager.java:95/308、DamageCalculator.java:170/256
- [x] 2.4 切换 `ai/*` 与 `passive/*`：AIController.java:170/325/605/888/1043、RobotBtUtil.java:17、PassiveSkillManager.java:269
- [x] 2.5 回归：`mvn -pl scene-server -am test -Dtest=BattleEffectChainServiceTest,RangeEffectTest,PassiveSkillSystemTest,SkillStateSyncTest`

- [x] 2.6 测试侧改造（转下一批，按类人工推进，禁止全目录批量脚本）：约 15 个失败类需显式注入 session
      —— new Hero/NPC 传参；测试 helper（newNpc / mockUnit / createHero / createBattleHero 等）加
      BattleSession 参数；mock(GameUnit) 补 `getSession()` stub。
      注意：部分测试把 session 作为类级 mock 字段或 RecordingSession / TestSession 子类字段，
      方法内不可重复声明（会遮蔽），声明类型也不能写成基类 BattleSession。

## 3. 删除全局反查表

- [x] 3.1 删除 `UnitRegistry.UNIT_TO_SESSION` 与 `getSessionByUnitId` / `clearUnitToSessionBindings`（UnitRegistry.java:23/37/…），注册与注销只维护 session 内索引
- [x] 3.2 删除 `BattleSession.getSessionByUnitId` 静态转发（BattleSession.java:1898）
- [x] 3.3 全仓库编译确认无残留调用：`grep -rn "getSessionByUnitId" scene-server/src/main` 必须为空
- [x] 3.4 回归：`mvn -pl scene-server -am test` -> 1002 用例，0 失败 0 错误，BUILD SUCCESS；
       （2.6 测试侧改造完成后复跑，已全绿）

## 4. battle 内 ID 改为 per-battle 序号

- [x] 4.1 新增配置项 `MiniBattleObjNum`（默认 112，取值来源与 C++ `SSKernelCfg.xml:16` 对齐），随 `BattleRuntimeContext` 注入并在启动日志打印
- [x] 4.2 `nextSummonObjGuid()` 改为 `++objectIdSeq`（起点 = MiniBattleObjNum，首个值 113），删除 `0x80000000` 标记
- [x] 4.3 `nextUniqueEffectId()` 改为独立 INT32 计数器（起点 0，到 Integer.MAX_VALUE 归零），与 objguid 计数器分离
- [x] 4.4 删除 `composeObjGuid` / `staticObjIdxOf` / `clientVisibleObjGuid`，出口（SightNotifyService.java:184/218/550/591、ActionStateSyncSystem.java:96/166/185/203、BattleUnitEventBridgeService.java:149/160、BattleService.java:627）直接取 `getObjectId()`
- [x] 4.5 删除 effectId 出口截断兜底：FlyEffect.java:844-852、LeadingEffect.java:202-208、BuffManager.java:236
- [x] 4.6 回归：`mvn -pl scene-server -am test -Dtest=BattleActorRuntimeTest,StaticBuildingSpawnTest,AltarBornSoldierSpawnTest,SolderWaveSpawnTest,BattleMapNpcManagerTest,BattleFinishRulesServiceTest,BattleRuntimeContextObjGuidTest`

## 5. 测试与文档收尾

- [x] 5.1 改写依赖大 GUID 的断言为「battle 内唯一 + 大于 MiniBattleObjNum」，并新增「两场战斗 GUID 允许重复」「1000 图不丢兵」用例
- [x] 5.2 全量：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn -pl scene-server -am test`
- [x] 5.3 冒烟（替代方案）：本机无法跑通 all-in-one + robot 联调（dev SQLite 旧库 DDL 冲突；
      机器人流程未触发战斗；JVM 报 _beginthreadex failed (EACCES) 后服务停止活动），改为新增
      BattleObjectGuidExportTest 锁定「对外下发 objguid」契约：建筑=objIdx、英雄=战斗内序号
      （113/114）、单条 GOAppear 内不重复、不落进静态段与动态起点之间的空隙。
      真实联调冒烟仍待在有可用环境的机器上补做。
- [x] 5.4 修订 `openspec/architecture-principles.md`（约 162/214 行）与 `.codebuddy/agents/architecture-reviewer.md` 中「剥离 battleId 高位」的评审项表述
- [x] 5.5 按 `.codebuddy/rules/移植文档沉淀规则.md` 同步 `docs/cppToJava/battle/SceneServerAnalysis/`（details + 08 对照表 + 00 索引），记录：C++ 构造注入 `m_pcBattle`、per-battle 双计数器、`MiniBattleObjNum=60` 与 1000 图 objIdx 100~111 相交导致丢兵、Java 原自造方案已回退

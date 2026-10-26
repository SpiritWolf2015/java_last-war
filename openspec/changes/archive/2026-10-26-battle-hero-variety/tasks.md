## 1. 新增英雄分配服务

- [x] 1.1 新增 `scene-server/.../battle/entry/BattleHeroTypeAssigner.java`
- [x] 1.2 英雄池取自**注入**的 `UnitConfigManager#getRobotChooseHeroList()`（`UnitConfigManager.java:411`）
      （C++ `GetRobotUseHeroVec` 的等价物，eOT 10000~15000）
      ⚠ `UnitConfigManager` 已是 `@Component`（`UnitConfigManager.java:33`），**没有** `getInstance()`；
      必须注入使用，静态调用会违反 `.codebuddy/rules/禁止手写进程级单例.md`
- [x] 1.3 分配规则：真人的 `characterTypeId` 有效则沿用并占坑；其余从池中随机取未占用的
- [x] 1.4 随机源由**调用方传入的 seed** 派生，保证同场可复现、跨场不同
      ⚠ `BattleInfo` **没有** `getSeed()` 字段（seed 在 `BattleRuntimeContext.randomSeed`，
      经 `BattleSession.getRandomSeed()` 暴露）——不要去找 `BattleInfo.getSeed()`；
      assigner 自身不取 seed，只接收 `assign(seed, users)`
- [x] 1.5 池为空时回退地图默认英雄 10001 并 warn；池不足 6 个时允许重复并 warn
      （SHALL NOT 因此抛异常或直接开不了局）

## 2. 接入 BattleService

- [x] 2.1 `bootstrapBattleWorldIfNeeded` 的 `heroTypeId` 计算改为调用 `BattleHeroTypeAssigner`
      （替换 `BattleService.java:826` 的 `? : 10001` 兜底）
      ⚠ **不要动 661 行**：那是 `SSToCS.FinishBattle.BattleUserData.setHeroid` 的结算报文，
      属另一条语义，改动会污染战绩上报
- [x] 2.2 英雄名 `"Hero_" + heroTypeId` 保持不变（随 heroTypeId 自然变化）
- [x] 2.3 `[BATTLE_BOOTSTRAP] hero` 日志已含 heroTypeId 时一并补上，便于一眼看出 6 个不同

## 3. 单测

- [x] 3.1 新增 `scene-server/src/test/.../battle/entry/BattleHeroTypeAssignerTest.java`
- [x] 3.2 固定 seed：6 个座位分配出的 heroTypeId SHALL 两两不同
- [x] 3.3 真人自选优先：`characterTypeId=12345` 时 SHALL 被保留，不被随机覆盖
- [x] 3.4 同一 seed 两次分配结果 SHALL 一致（可复现）
- [x] 3.5 池为空 / 不足 6 个时 SHALL 降级不抛异常，并有 warn

## 4. 回归

- [x] 4.1 `mvn -pl scene-server test` 通过（注意 `BattleServiceHeroAppearNotifyTest` 里
      断言的是 masterguid 与出生点，不应受英雄类型变化影响）
- [x] 4.2 全量 `mvn test` BUILD SUCCESS
- [x] 4.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 4.4 重启 all-in-one + Unity 客户端连开两局：6 个英雄互不相同，两局组合不同；
      玩家自己选的英雄仍是自己选的那个
      （2026-10-26 实测：真人 + 2 个 AI 队友已是 3 个不同随机英雄）

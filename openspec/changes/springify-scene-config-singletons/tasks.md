## 1. config 包（8 个）

- [ ] 1.1 `HeroBirthConfigManager`：加 `@Component`、构造改 public、删 `INSTANCE`、
      `getInstance()` 改为 ApplicationContextProvider 桥接
- [ ] 1.2 `UnitConfigManager`：同上
- [ ] 1.3 `SkillConfigManager`：同上
- [ ] 1.4 `MapObjConfigManager`：同上
- [ ] 1.5 `CommonWildMonsterConfigManager`：同上
- [ ] 1.6 `AltarBornNpcConfigManager`：同上
- [ ] 1.7 `GuideBornNpcConfigManager`：同上
- [ ] 1.8 `GuideHurtBuildConfigManager`：同上

## 2. 其它包（3 个）

- [ ] 2.1 `passive/PassiveSkillConfigManager`：加 `@Component`、构造改 public、删 `INSTANCE`、
      `getInstance()` 改桥接
- [ ] 2.2 `ai/robot/RobotAiConfigManager`：同上
- [ ] 2.3 `damage/DamageCalculator`：同上（无外部调用点，改完确认仍无状态）

## 3. 桥接实现统一

- [ ] 3.1 `getInstance()` 统一为：`ApplicationContextProvider.getBean(Xxx.class)`，
      为 null 时回退 `new Xxx()`
- [ ] 3.2 每个保留的 `getInstance()` 上写 `TODO(springify-scene-config-singletons 二期)`
      注释，说明"调用点改注入后删除"
- [ ] 3.3 确认删除了全部 `private static final X INSTANCE` 字段

## 4. 调用点（一期不动，仅登记）

- [ ] 4.1 `BattleService.java:48-49` 的缺省值 `HeroBirthConfigManager.getInstance()`
      → `new HeroBirthConfigManager()`（对齐同类 `BattlePhaseDurationConfig` 写法）
- [ ] 4.2 其余约 222 处 `Xxx.getInstance()` 调用点一期保持不变（二期分批改注入）

## 5. 回归

- [ ] 5.1 `mvn -pl scene-server test` 通过
- [ ] 5.2 全量 `mvn test` BUILD SUCCESS
- [ ] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 5.4 重启 all-in-one：11 个类的加载日志集中在容器启动阶段；
      Unity 客户端进战斗后英雄仍出现在泉水起始点，野怪刷新与技能正常

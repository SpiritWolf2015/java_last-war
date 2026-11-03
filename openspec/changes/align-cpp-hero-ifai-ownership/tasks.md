## 1. 英雄级判定

- [x] 1.1 `gameobject/unit/Hero.java`：新增 `isAiControlled()`，实现为 `getHeroAi() instanceof HeroRobotAiController`
- [x] 1.2 `gameobject/unit/Hero.java`：新增降级入口，取消 AI 驱动时把 AI 组件回退为基类 `HeroAiController`

## 2. RobotAiSystem 去掉 playerIsAiRobot

- [x] 2.1 删除 `playerIsAiRobot` 字段；玩家级真值改为读 `BattleInfo.getUserBattleInfo(userId).getIsAI()`
- [x] 2.2 `setPlayerIsAi(true)`：英雄存在时升级为 `HeroRobotAiController` 并建树；不存在时由注册阶段补触发
- [x] 2.3 `setPlayerIsAi(false)`：停掉行为树并把 AI 组件降级回基类
- [x] 2.4 `ensureRobotBehaviorTreeForHeroIfNeeded` 的触发条件改为读玩家级真值（SHALL NOT 用英雄级判定，避免死锁）
- [x] 2.5 `isPlayerAi` 优先用英雄级判定，英雄不存在时回退玩家级

## 3. 调用点

- [x] 3.1 `battle/system/BattleUnitTickSystem.java`：站立普攻的 AI 判定改用 `hero.isAiControlled()`
- [x] 3.2 `ai/robot/RobotHeroBehaviorTreeFactory.java`：配置驱动树的判定改用 `heroUnit.isAiControlled()`
- [x] 3.3 同步更新受影响的单元测试（注意 `setPlayerIsAi` 与英雄创建的先后顺序）

## 4. 文档与验证

- [x] 4.1 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：details 条目、`08-Java迁移代码对照表.md`、`00-索引与写作约定.md`
- [x] 4.2 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 4.3 `mvn -pl scene-server -am test-compile` 通过
- [x] 4.4 `mvn -pl scene-server "-Dtest=RobotAiSystemTest,HeroAiControllerTest,HeroRobotAiControllerTest,BattleUnitTickSystemTickTest,RobotHighFreqNodesSemanticTest,RobotBuyItemAbsorbPrepareSkillTest" test` 通过
- [x] 4.5 `mvn -pl scene-server spotless:apply` -> `spotless:check` 通过
- [x] 4.6 `mvn -pl scene-server test` 全量通过
- [x] 4.7 `npx openspec validate --changes` 通过

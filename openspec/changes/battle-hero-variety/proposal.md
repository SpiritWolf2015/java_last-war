## Why

联调时进战斗场景后，我操作的英雄和 2 个 AI 队友的英雄**长得完全一样**，不方便验收不同英雄的表现。

现在 6 个英雄都是 `heroId=10001`：`BattleService` 在 bootstrap 里取
`u.getCharacterTypeId()`，为空就兜底成 `10001`（`BattleService.java:826`；注意 661 行是结算报文的 `setHeroid`，另一条语义，本次不动）。
匹配阶段下发的 `BattleUserInfo` 只有真人带 `characterTypeId`，5 个 AI 都没有，
于是 6 个英雄全部落到同一个兜底值。服务端日志可直接佐证：

```
初始化英雄: userId=1, heroId=10001, heroName=Hero_10001, nickname=Player_1
初始化英雄: userId=900000002, heroId=10001, heroName=Hero_10001, nickname=AI-2
... 6 条全是 heroId=10001
```

C++ 原件怎么做的（`SSBattle.cpp:335-342`）：

```cpp
INT32 heroTypeId = m_asBattleUserInfo[i].un32HeroTypeID;
if (heroTypeId < 1) heroTypeId = CSSCfgMgr::GetSSCfgInstance().GetUserHeroIdByMapId(GetBattleMapId());
```

即：AI 没指定时回退成"地图默认英雄"——**原件在 AI 未指定时同样是同一个英雄**。
所以"6 个英雄互不相同"是**联调增强**，不是原件行为。实现时要守住一条底线：
**玩家自己选的英雄必须被尊重**，只有"未选"才参与随机。

可用的英雄池已经存在：`UnitConfigManager.getRobotChooseHeroList()`
（`UnitConfigManager.java:411`，该类已是 `@Component` 需注入而非 `getInstance()`；移植自 C++ `AddHeroCfg` 的 eOT 区间 10000~15000，
本次运行 `Load HeroCfg: total=22`）。

## What Changes

- 新增 `battle/entry` 下的英雄分配服务（`BattleHeroTypeAssigner`）：
  为一场战斗的 6 个座位分配互不相同的 heroTypeId
  - 真人：`u.getCharacterTypeId()` 有效则沿用；无效则从池中随机取一个未占用的
  - AI：从池中随机取未占用的；池不够 6 个时允许重复并 warn
- 随机源用战斗自身的种子（`BattleSession.getRandomSeed()`，源自 `BattleRuntimeContext.randomSeed`；
  `BattleInfo` 无 seed 字段），同一场战斗结果稳定、不同战斗尽量不同，便于复现问题
- `BattleService.bootstrapBattleWorldIfNeeded` 的 `heroTypeId` 计算改为调用该服务
- 英雄名（`"Hero_" + heroTypeId`）随 heroTypeId 变化，日志里一眼能看出差异

## Capabilities

### New Capabilities

- `battle-hero-assignment`：战斗内英雄类型的分配规则（玩家自选优先、AI 随机、全局去重、
  按战斗种子确定性随机）

### Modified Capabilities

（无。`game-object-appear` 只约束 GOAppear 字段取值与出生点，不约束英雄类型从哪来。）

## Impact

- 新增 `scene-server/.../battle/entry/BattleHeroTypeAssigner.java`
- 改 `scene-server/.../battle/service/BattleService.java`（bootstrap 里 heroTypeId 的来源）
- 新增单测 `scene-server/src/test/.../battle/entry/BattleHeroTypeAssignerTest.java`
- 行为影响：一场战斗里 6 个英雄互不相同（玩家 + AI 队友 + AI 敌人），
  每次开局随机组合，便于覆盖更多英雄的验收
- 风险：不同英雄依赖各自的技能槽（`UnitConfigManager.getHeroSkillList`）与 AI 配置，
  若某个英雄的配置在 Java 侧尚未完整落地，可能表现为技能/AI 异常——
  这类问题应记录为后续 change，本次不因它而退回单英雄
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、`mvn clean install -DskipTests`，
  再用 Unity 客户端连续开两局，确认 6 个英雄互不相同且两局组合不同

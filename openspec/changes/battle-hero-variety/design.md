# 战斗内英雄差异化分配

## 1. Context

`BattleService.bootstrapBattleWorldIfNeeded` 现在直接兜底成 10001：

```java
int heroTypeId = (u.getCharacterTypeId() != null && u.getCharacterTypeId() > 0) ? u.getCharacterTypeId() : 10001;
```

5 个 AI 的 `characterTypeId` 都是空 → 6 个英雄全同。

C++ 原件（`SSBattle.cpp:335-342`）也是"未指定就回退地图默认英雄"，
所以本次是**联调增强**，不是还原原件行为。设计上要把增强做成"可关闭/可预期"：

- 玩家自选永远优先（不能被随机覆盖，否则客户端选英雄的链路会被掩盖）
- 只在"未指定"时随机

## 2. 决策 1：新增独立分配服务，而不是在 BattleService 里内联几行

分配逻辑涉及"池 + 去重 + 随机源 + 玩家优先"，塞进 `BattleService` 会让本已很大的类继续膨胀，
且无法单测（bootstrap 是私有方法、依赖一整套 session）。

按 `BattleSession` 拆分规则的第 4 条（新逻辑落到 `battle/service` / `battle/entry`），
新增 `BattleHeroTypeAssigner`（放在 `battle/entry`，与 `BattleEntryAppService` 同域：
它属于"入场时的英雄确定"环节）。

## 3. 决策 2：英雄池来自 UnitConfigManager，而不是再解析一份 HeroCfg.xml

`UnitConfigManager.getRobotChooseHeroList()` 已经从 CS 下发的 `NotifyHeroCfgList`
建好了机器人可选池（eOT 10000~15000，本次运行 22 个），与 C++ `GetRobotUseHeroVec` 对齐。

`UnitConfigManager` 已经是 Spring `@Component`（`UnitConfigManager.java:33`），直接注入即可，
不存在"手写静态单例"问题（本 design 早期版本此处记录有误，已更正）。
复用它比再读一份 XML 更正确——池的口径必须和机器人 AI 用的一致。

## 4. 决策 3：随机源用战斗种子，保证可复现

联调时"每次都不一样"既是需求也是麻烦（问题难复现）。折中：

- 用 `BattleSession.getRandomSeed()`（源自 `BattleRuntimeContext.randomSeed`，
  场次创建时按 `System.currentTimeMillis()/1000` 生成）派生 `Random`
- ⚠ `BattleInfo` **没有** `getSeed()`，seed 不在 `BattleInfo` 上，不要按旧稿去找
- 同一场战斗内多次调用结果一致；不同战斗组合不同
- 单测可以固定 seed 断言

不直接用 `Math.random()` / `new Random()`，否则问题现场无法重放。

## 5. 决策 4：池不足 6 个时允许重复并告警

当前池 22 个 > 6，正常不会触发。但 `NotifyHeroCfgList` 没到达时池为空
（例如 SS 先于 CS 下发就开了战斗），此时：

- 池为空：全部回退成地图默认英雄 10001（保持现状行为）并 warn
- 池不足 6：先不重复地取完，剩下的允许重复并 warn

不做"没池就报错"——那会让联调直接开不了局。

## 6. 分配顺序

按座位号升序（与 bootstrap 的遍历顺序一致）依次分配，保证"谁先占哪个英雄"可复现：

1. 真人座位：`characterTypeId` 有效 → 直接用，并标记为已占用
2. 其余座位（含真人未选的情况）：从池中随机取未占用的

## 7. 验证

- 单测：固定 seed 下 6 个英雄互不相同；真人自选被保留；池不足时降级不抛异常
- 联调：连续开两局，6 个英雄互不相同且两局组合不同；客户端能看到 6 个不同模型

## 8. 接口契约（并行实施前锁定，两组都不得擅自改动）

本次实施拆成两组并行，双方必须先按此契约编码：

```java
package com.gzc.just.play.last.war.sceneserver.battle.entry;

@Component
public class BattleHeroTypeAssigner {
    public BattleHeroTypeAssigner(UnitConfigManager unitConfigManager);  // 注入，不静态调用

    /**
     * 为一场战斗的所有座位分配 heroTypeId。
     * @param seed  随机源，调用方传 BattleSession.getRandomSeed()；<=0 时内部回退 battleId
     * @param users 座位列表，调用方按 bootstrap 的 sortedUsers 顺序传入
     * @return 与 users 下标一一对应的数组；OB 位（isObserver=true）填 0，调用方按原逻辑 continue 跳过
     */
    public int[] assign(long seed, List<BattleUserInfo> users);
}
```

- **group-A** 只实现该契约（`assign` 内部逻辑 + 单测），不碰 `BattleService`。
- **group-B** 只做接入：注入 `BattleHeroTypeAssigner`，把 826 行的 `? : 10001` 换成 `assign(...)` 的结果；
  seed 取 `session != null ? session.getRandomSeed() : battle.getBattleId()`。
- 任一方发现契约需要改 -> **停下来报告**，由主 agent 重新锁定后再继续。

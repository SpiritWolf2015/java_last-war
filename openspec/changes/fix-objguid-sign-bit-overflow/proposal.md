## Why

2026-10-28 10:08 联调出现**整个世界为空**的致命回归：`[BATTLE_TICK] players=6 units=0`，
玩家不能移动、技能全无反应、`born-solder failed` 刷 9116 条 ERROR。

根因不是兵线移植，而是 **objguid 组装被毫秒时间戳的符号位污染**：

```java
// 修复前（BattleRuntimeContext / BattleService#calcHeroObjGuid）
return (battleId << 32) | lowBits;
```

`battleId` 是毫秒时间戳，其低 32 位的 **bit31 每 2^31 ms（约 24.86 天）翻转一次**；
一旦置位，左移 32 位后正好落在 long 的符号位上 → **生成的 objguid 全为负数**。
而 `BattleSession#registerUnit` 用 `objGuid <= 0` 判定非法直接丢弃，于是所有单位都进不了世界。

实测对得上：`battleId=1793153183242` → 低 32 位 `2151820810 > 2^31` → `objGuid = -9204744065759838207`，
与日志 `[BATTLE_BOOTSTRAP] hero: ... objGuid=-9204744065759838207` 完全一致。

一次性解释全部现象：

| 现象 | 解释 |
|---|---|
| `units=0`、不能移动、技能无效 | 6 个英雄 `registerUnit` 全被丢弃（bootstrap 其实跑成功了） |
| `loadMapConfigNpc created=0 / baseBuildings=0` | `nextStaticNpcObjGuid` 同样走 `(battleId << 32)` |
| `born-solder failed` 9116 条 | `spawnSolderNpc` 只有 `objGuid <= 0` 会返回 null（`npcTypeId` 调用前已校验 >0） |
| 10-27 20:11 那轮正常（`units=22`） | 2^31 边界落在 2026-10-28 约 08:55，此前未翻转 |

**这是个每约 24.86 天自动出现又自动消失一次的定时炸弹**，与 10-27 的两轮移植改动无关（只是同天暴露）。
次生缺陷：兵线 `processSolderBorn` 的失败分支**不推进 CD**，导致每 50ms 重入一次 → 9116 条刷屏。

## What Changes

- `BattleRuntimeContext`：新增 `composeObjGuid(battleId, lowBits)`，高位只取 battleId 的**低 31 位**（符号位恒 0）；
  `nextSummonObjGuid` / `nextStaticNpcObjGuid` / `nextUniqueEffectId` 全部改走它
- `BattleService#calcHeroObjGuid`（兜底路径）同样是 `(battleId << 32)`，一并修正
- `BattleSpawnSystem#processSolderBorn`：所有 `continue` 分支（无路径点 / 非法 npcTypeId / objGuid<=0 / 创建失败）都先推进 CD
  （间隔 = `max(everyTimeSpaceMillis, 1000)`）；日志从 error 改 warn 并按 pathId 只打一次，带真实原因
- `BattleSessionRuntimeFactory#initSolderBorn` 包 `try/catch + warn`：兵线是可选能力，异常不得中断战斗装配（防御性加固，实测它没抛异常）
- 回归测试：`BattleRuntimeContextObjGuidTest`（用实测 battleId 断言 objguid 恒正/唯一/静态段可还原）、
  `SolderWaveSpawnTest#solderShouldSpawnWhenBattleIdHighBitSetsSignBit`；
  **验证方式**：临时把 `composeObjGuid` 改回 `(battleId << 32)` 重跑，两个测试都 FAIL，改回后 PASS

## Capabilities

### New Capabilities

- `battle-objguid-compose`：战斗内 objguid 的组装规则——必须保证结果为正（符号位恒 0），
  且不依赖 `battleId` 低 32 位的 bit31

### Modified Capabilities

（无）

## Impact

- 改 `battle/manager/BattleRuntimeContext.java`、`battle/service/BattleService.java`、
  `battle/system/BattleSpawnSystem.java`、`battle/manager/BattleSessionRuntimeFactory.java` + 测试
- 不动 `16cda67c`（普攻/回城/失败日志/CD 同步）与 `b733c847`（兵线）的任何既有逻辑
- 风险：丢弃 bit31 不影响唯一性（两场 battleId 只差这一位需相隔 24.86 天）
- 回归：`mvn -pl scene-server test` 984 通过，全量 `mvn test` BUILD SUCCESS
- **联调提醒**：若下次测试的 battleId 恰好跨回边界另一侧，现象会自动消失，不要误判为已修好——以新测试为准

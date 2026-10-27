## Why

Unity 联调：英雄只能移动，**任何技能都放不出来，包括回城**。

根因是 **CS 编码与 SS 解码两侧都不符合 C++ `SSNewSkillCfg` 的字节布局**（不是消息没到，也不是配置没下发）。

链路实证（`logs/scene-server.log` 2026-10-27 19:02 场次）：
16395 收到并入队 9 次、`Load NewSkillCfg: ok=268 bad=0 total=268`、`[BattleSession] 学习技能: 1201401/1201301/1100001`，
但 `[BATTLE_SKILL]`（tryStartCastSkill 失败）0 条、`技能开始释放`（Skill.java:319）0 条 —— **从未有一次施法启动**。

C++ 布局（`CommonCPlus/Include/FBAll_Const.h:2392-2416`，`BOOLEAN` = 1 字节、4 字节对齐，sizeof = 72 + 16*72 = **1224**）：

| 偏移 | 字段 | | 偏移 | 字段 |
|---|---|---|---|---|
| 0 | un32SkillID | | 36 | n32CoolDown |
| 4 | eSkillType | | 40 | n32ReleaseMilsec |
| 8 | bIfNomalAttack (1B) | | 44 | n32SkillLastTime |
| 9 | bIsConsumeSkill (1B) | | 48 | fReleaseDist |
| 12 | eReleaseWay | | 60-63 | 四个 BOOLEAN |
| 16 | n32UpgradeLevel | | 64 | bIfImpact |
| 20/24/28/32 | UseMP/UseHP/UseCP/PrepareMilsec | | 68 | eSkillTargetCate |
| | | | 72 | asSkillModelList[16] (1152) |

两侧各自的错误（互不吻合，也都不吻合 C++）：

- **CS 编码**（`CsSkillCfgCodecs#encodeNewSkill`）：把 `bIfNomalAttack`/`bIsConsumeSkill` 两个连续 BOOLEAN 当成各占 4 字节（写在 8 和 12，应为 8 和 9），
  其后所有字段整体 +4；`bIfImpact` 与 `eSkillTargetCate` 顺序颠倒；`NEW_SKILL_CFG_SIZE = 1240`（应为 1224）
- **SS 解码**（`SkillConfigManager#parseNewSkillCfg`）：`upgradeLevel` 读了 8（应 16）、`normalAttack` 读了 12（应 8）、
  `releaseWayCode` 读了 16（应 12），`CoolDown/ReleaseMilsec/LastTime` 三者轮转读错，`targetCateCode` 读了 64（应 68）

后果（按 all-in-one 实跑 = Java CS → Java SS）：`releaseDist` 读成 `skillLastTime` 的位模式（1.07e-42），
`Skill.java:253-263` 的 `castRange > 0` 距离校验因此把任何目标判成超距；回城 1100001 的 `targetCate` 读成 NONE，
`getEffectiveSkillTargetCate()` 走 `inferFromLegacyFlags()` 拿不到 SELF → `isTargetAllowed` 失败。全部静默、无日志。

## What Changes

- `CsSkillCfgCodecs`（central-server）：`NEW_SKILL_CFG_SIZE` 1240→1224；`encodeNewSkill` / `decodeNewSkill` 全部偏移按 C++ 表重写
- `SkillConfigManager`（scene-server）：`parseNewSkillCfg` 的 8 处偏移按 C++ 表修正；`bIsConsumeSkill` / `eUseWay` / `n32TriggerRate` / `bIfCheckTarState` 仍未解析，登记为后续项
- **【待确认】** C++ 结构体里没有独立的 `bIsInstant` 字段，Java 的瞬发判据暂沿用 `bIfImpact`（64），需实测确认语义是否等价
- 测试：`SkillConfigManagerComplexEffectCfgParseTest` 改为按 C++ 布局构造字节（并补 `releaseWay` 断言）

## Capabilities

### New Capabilities

- `battle-skill-cast`：技能请求的起手判定与失败原因可观测性（本次只修到"配置能正确解析"，静默失败日志仍待补）

### Modified Capabilities

（无）

## Impact

- 改 `central-server/.../config/cs/CsSkillCfgCodecs.java`、`scene-server/.../config/SkillConfigManager.java`
- 行为影响：技能类型 / 释放方式 / 距离 / 冷却 / 目标分类全部由错误值变为正确值，技能应当可以释放
- 风险：偏移改动同时影响 CS 与 SS，**必须同批发布**；若只发一侧会比现在更错
- 回归：全量 `mvn test` BUILD SUCCESS（含 `SkillConfigManagerComplexEffectCfgParseTest`）
- 联调验收：点技能能起手；回城（1100001）能读条；失败时至少要有日志可查（若仍无日志，按 proposal 的后续项补）

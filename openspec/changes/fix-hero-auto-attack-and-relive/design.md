## Context

上一轮两个 change 打通了「请求不再被 otherRunning 卡死」与「死亡后有复活」，但联调暴露三个残留点。

C++ 依据：

- CSSAI_Hero::AskStartAutoAttack（SSAI_Hero.cpp:135-176）的门禁顺序：IfPassitiveState、已自动攻击、手动移动中、吸附中、缴械、CheckAttackTarget、StopAllSkill。没有「别的技能在 running 就拒绝」这一条；普攻与技能互斥靠 CancleAttack 与 StopAllSkill 实现。
- CSSAI_Hero::AskUseSkill（SSAI_Hero.cpp:248-266）在施放分支里调用 StopAllSkill() 后直接 Start()，不使用返回值；返回值只在移动、自动攻击、吸附入口被检查（SSAI_Hero.cpp:63、95、162、316）。
- CSSBattle::AskRebornHero（SSBattle_AskHandler.cpp:131-150）的复活动作：PostMsgToGC_NotifyHeroReborn、阵营为奇数时设朝向、BeginAction_Free(false)、ResetPos 到 GetHeroBornPos、FullHP、FullMP、SyncState。

Java 现状（本轮改动前）：

- HeroAutoAttackSupport.isAutoAttackAllowed 末尾是 hasOtherRunningSkill 判定，与上一轮在技能入口修掉的是同一个反向判定，普攻路径漏改。
- SkillManager.startCastSkill 里把 stopAllSkillExcept 的返回值当拒绝条件，比 C++ 严格。
- 复活复位依赖 session.getHeroRuntime(heroObjGuid) 的 bornX 与 bornZ，而全库没有 setBornX 调用点，HeroRuntime 的 born 恒为默认值；heroRuntime 为 null 时更是什么都不做，于是原地复活。
- revive(int healthPercent) 只按 maxHealth 恢复血量，Mana 不动。

## Goals / Non-Goals

**Goals:**
- 普攻门禁与技能请求口径一致（同名才拒）
- 施放路径对齐 C++：StopAllSkill 后继续施放，不因不可打断拒绝
- 复活对齐 AskRebornHero：出生点复位、满血、满蓝

**Non-Goals:**
- 不改普攻的目标选取规则（TargetSelectionService 只认锁定目标，既有决策）
- 不改技能状态机与 CD 规则
- 不实现 C++ 被动回生之外的复活来源
- 不做买活金币与次数的改动（但买活复用同一个出生点来源）

## Decisions

### 决策 1：普攻门禁改同名判定

HeroAutoAttackSupport.isAutoAttackAllowed 末尾改为 hasSameRunningSkill，与技能入口一致。
C++ 里普攻与技能的互斥由 CancleAttack 与 StopAllSkill 承担，不是准入拒绝。

### 决策 2：施放路径丢弃 StopAllSkill 返回值

SkillManager.startCastSkill 仍然先调用 stopAllSkillExcept（保持先打断的 C++ 顺序），
但不再把它作为拒绝条件。这样遇到不可打断技能时行为与 C++ 一致：旧技能继续，新技能照常 Start。

### 决策 3：出生点落到英雄身上

Hero 增加 bornX / bornY / bornZ / bornAngle 与 bornPosInitialized，由 BattleService 入场时用 calcHeroSpawn 的结果写入
（对齐 C++ CSSHero::GetHeroBornPos：出生点在入场时确定）。
BattleRecoveryAppService.autoRebornHero 用它复位，不再依赖从未赋值的 HeroRuntime.born。
HeroRuntime 分支保留但不作为唯一依据，避免改动面扩大到运行时结构。

### 决策 4：复活同时满血与满蓝

autoRebornHero 在 revive 前后显式 setCurrentHealth(getMaxHealth()) 与 setCurrentMana(getMaxMana())，
对齐 C++ FullHP 与 FullMP。revive 本身只处理血量，蓝量必须单独补。

### 决策 5：MODIFIED delta 补齐主 spec scenario 名（归档阻塞修复，2026-11-16）

**问题**：本 change 明确要推翻主 spec 旧 scenario「不可打断的技能在跑时 SHALL 拒绝本次请求并留下日志」（决策 2 已按 C++ `SSAI_Hero.cpp:248-266` 把施放路径改为「丢弃 `StopAllSkill()` 返回值、不拒绝」），但 OpenSpec 1.17.0 对 `MODIFIED` 的校验是**按 scenario 名做精确字符串集合比对**：`validator.js:findScenarioLossIssues` 调 `diffScenarioNames(current, incoming)`，只要 `missing.length > 0` 就报 `omits scenario(s) the current spec still has`；`currentBlocks` 直接读主 spec 文件，本 change 的 `REMOVED` 不影响它，`RENAMED` 只改 requirement 名、不提供 scenario 级重命名。因此「整块替换语义」与「不得丢 scenario 名」在本 change 上冲突，全库 `validate --changes` 长期 14 通过 / 1 失败。

**方案（用户裁定「保留名 + 改正文」）**：保留主 spec 要求的 scenario **标题**以满足校验器与归档一致性，把该 scenario 的 WHEN/THEN 改写为对齐 C++ 的新语义（尝试打断后继续施放、不记为拒绝、不产生拒绝日志），并加一段 blockquote 注记：标题是遗留措辞、SHALL NOT 据此推断行为、归档整块替换后主 spec 不再含拒绝语义。同时删掉 delta 里原先那条语义等价但名字不同的 scenario，避免同一情形两条并存自相矛盾。

**权衡**：主 spec 归档后会保留一个字面叫「…SHALL 拒绝…」但内容是「不拒绝」的 scenario 名（命名误导）。备选「主 spec + delta 同步改成中性名」能消除误导，但需直接改主 spec、超出单个 change 的 delta 边界；「仅补名不改语义」会造成同一 requirement 内两条 scenario 直接矛盾。按用户裁定取当前方案，遗留措辞以注记显式登记、不静默放过；若后续要中性化命名，SHALL 另开 change 处理。

**验证**：`openspec validate fix-hero-auto-attack-and-relive --type change --strict` valid；全库 `openspec validate --changes` 15 passed / 0 failed（归档硬阻塞解除）。

## Risks / Trade-offs

- 丢弃 StopAllSkill 返回值后，理论上可能出现两个技能同时 running：这是 C++ 的既有行为（m_pNowSkill 被覆盖），
  Java 的 getRunningSkill 取第一个 running，与 C++ 的 m_pNowSkill 是否等价已列为待确认
- 出生点改为英雄字段后 HeroRuntime.born 仍是死字段：本 change 不删除它（涉及既有买活的其它读取方），只在文档登记为待清理项
- 复活后客户端血条依赖 HP 同步消息：本 change 沿用既有 notifyHeroReborn 加 notifyHeroInfoChanged 加 updateHeroPos，
  若联调仍显示空血，需要再补 HP/MP 广播（SightNotifyService 的 HP 广播目前只在进视野时发送）

## Architecture Principles Compliance

1. SRP：门禁判定留在 HeroAutoAttackSupport，施放闸门留在 SkillManager，复活编排留在 BattleRecoveryAppService
2. OCP：复用既有 hasSameRunningSkill 与 stopAllSkillExcept，不新增平行实现
3. LSP：不涉及继承
4. DIP：依赖既有 Skill、SkillManager、Hero 抽象
5. ISP：新增读写方法语义单一
6. LoD：复活编排只与 session 与 hero 交互
7. CARP：不涉及继承复用
8. A1（BattleSession 边界）：BattleSession 仍只有 rebornHero 单行委托
9. A2（Spring 单例）：不涉及
10. A3（VirtualExecutors）：不涉及
11. A4（Nacos）：不涉及
12. A5（路由唯一归属）：不涉及消息路由
13. A6（完整复刻 C++、不抄死代码）：依据 SSAI_Hero.cpp:135-176、248-266 与 SSBattle_AskHandler.cpp:131-150；HeroRuntime.born 死字段登记待清理，不假装不存在
14. A7（ID 对齐 C++）：不涉及
15. A8（线格式）：不涉及
16. A9（外部源码只读）：仅读取 cpp_lastwar

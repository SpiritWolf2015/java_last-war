## 背景与范围

这篇文档专门解释 **`LEADING / LINK` 在 C++ 与 Java 之间的“中断门禁”到底分布在哪几层，以及 Java 当前额外的 `Reliving / UnderControl / isSilent` 检查应如何定性**。

它重点覆盖：

- `CSSSkillEffect_Leading` / `CSSSkillEffect_Link` 自身 `Update()` 实际检查了什么
- `CSSSkill::CheckStatus()`、`CSSAI::IfPassitiveState()`、`CSSAI_Hero::*` 如何在 effect 之外承担更高一层的状态门禁
- `eOAS_Reliving / eOAS_Controlled` 在 C++ 中的真实来源
- Java `LeadingEffect` / `LinkEffect` / `Skill` / `GameUnit` 当前对应承载点
- `isSilenced()` 与 `isSilent()` 的现实差异，以及为什么当前更适合把这组额外检查定义为“安全冗余”而不是“严格按 C++ 原样对齐”

本文不展开：

- `Leading` / `Link` 的 AOI 下行与 child-sight 细节
- `Range / Fly / Buff / Passive` 其它复杂效果算法
- 是否立刻删除 Java 侧冗余门禁的最终实施方案

---

## 结论摘要

- **C++ `Leading / Link` effect 自身 `Update()` 的直接中断条件，确实主要只看 `Dizziness / Silence`，不会在 effect 内直接检查 `Reliving / Controlled`。** `Leading` 还会额外看目标死亡与 Hero 锁定目标变化；`Link` 还会看 master/target 空、master dead、超距和持续时间。
- **但这并不等于 C++ 没有 `Reliving / Controlled` 语义。** 这两个状态主要存在于更高一层的“技能/AI/动作态门禁”，而不是写在 `Leading / Link.Update()` 内部。
- **`eOAS_Reliving / eOAS_Controlled` 是 C++ 真实动作态，不是伪概念。** `BeginAction_Reliving(...)` 会把单位切到 `eOAS_Reliving`；`BeginAction_Controled(...)` 会把单位切到 `eOAS_Controlled`；对应触发链分别来自回生被动与 FORCE 位移等控制效果。
- **Java 当前把 `Reliving / UnderControl` 下沉到 `LeadingEffect / LinkEffect` 自身，是“比 C++ 原 effect 更强”的工程化保护。** 严格说这不是 effect 级逐字对齐；但从全局运行态意图看，它与 C++ `Skill + AI + ActionState` 的门禁方向并不冲突。
- **Java 当前真正活跃的沉默链是 `isSilenced()`；历史 `isSilent()` 兼容位已被删除。** `BuffInstance` 在 `SILENCE` 分支调用的是 `setSilenced(...)`；仓内也没有检索到 `setSilent(...)` 的有效业务写入点。
- **因此本轮不仅完成了最小代码收口，还完成了物理删除：** `Skill.canCast/isBlockedByRuntimeStatus`、`LeadingEffect.onUpdate`、`LinkEffect.onUpdate` 仅保留 `isSilenced()` 作为沉默主链；`GameUnit` 中的 `silent` 字段与 `isSilent()/setSilent(...)` 已一并删除。




---

## 关键类与职责

### 1. C++ `CSSSkillEffect_Leading`

- effect 自身只负责：
  - `bIsCheckTargetSta` 下的目标合法性与 Hero 锁定目标变化
  - `Dizziness / Silence` 中断
  - 到时成功结束
- 它不直接理解 `eOAS_Reliving / eOAS_Controlled`。

### 2. C++ `CSSSkillEffect_Link`

- effect 自身只负责：
  - `master/target` 是否为空
  - `master dead`
  - `bIfCanBeBreak && (Dizziness || Silence)`
  - 超距断链
  - 到时 finish
- 同样不在 effect 内直接判 `eOAS_Reliving / eOAS_Controlled`。

### 3. C++ `CSSSkill`

- `CheckStatus()` 是技能全局门禁主入口。
- 这里通过 `eOAS_PassiveState < eOAS`、`Dizziness`、`Silence`、`Disarm` 把“不能起手/不能持续”的限制统一挡在 effect 之外。
- `IfSkillUsableWithNowTarget()` 还会额外拒绝 `target dead / target reliving`。

### 4. C++ `CSSAI` / `CSSAI_Hero`

- `CSSAI::IfPassitiveState()` 负责更通用的“不可操作”判断：`eOAS_PassiveState < eOAS` 或 `Dizziness`。
- `CSSAI_Hero::AskUseSkill(...)` 在技能请求入口额外挡一次 `Silence`。
- `CSSAI_Hero::WantUseSkillHeartBeat(...)` 会在追击施法阶段因为 `Silence` 直接停追。
- `CSSAI_Hero::HeartBeat(...)`、自动攻击链等路径会在目标 `eOAS_Reliving` 时退出。

### 5. C++ `CSSGameUnit`

- 动作态真实写口在这里：
  - `BeginAction_Controled(...)` 写 `eOAS_Controlled`
  - `BeginAction_Reliving(...)` 写 `eOAS_Reliving`
- 说明 `Controlled / Reliving` 属于全局运行态，而不是 `Leading / Link` 私有状态。

### 6. Java `LeadingEffect` / `LinkEffect`

- 两者当前都把 `Reliving / UnderControl / Stunned / Silenced` 放进了 effect 级中断门。
- 其中 legacy `Silent` 读口已在 2026-04-10 的最小收口中移除。
- 这一步严格来说仍强于 C++ effect 本体，但更接近“把 C++ 分散在多层的限制前移到 effect 层兜底”。

### 7. Java `Skill`

- `canCast(...)` 与 `isBlockedByRuntimeStatus()` 已经在全局门禁层同时检查：
  - `Dead / Reliving / UnderControl / Stunned`
  - 非普攻下的 `Silenced`
- 因此 Java 不只是 effect 更强，**skill 全局门禁本身也比 C++ effect 层更完整。**

### 8. Java `GameUnit` / `BuffInstance`

- `GameUnit.isReliving()`、`isUnderControl()`、`isSilenced()` 都是运行时真实状态入口。
- `BuffInstance` 的 `SILENCE` 分支会写 `setSilenced(true/false, endTime)`。
- `GameUnit` 已不再持有 `silent` 字段或 `isSilent()/setSilent(...)`；沉默语义已完全收口到 `isSilenced()/setSilenced(...)` 主链。



---

## 核心函数与调用链

### 1. C++ 技能请求与全局门禁主链

`CSSAI_Hero::AskUseSkill(...)`
→ `CSSSkill::IfSkillUsable()`
→ `CSSSkill::CheckStatus()`
→ `eOAS_PassiveState < eOAS` / `Dizziness` / `Silence` / `Disarm`
→ `CSSSkill::IfSkillUsableWithNowTarget()`
→ `target dead / target eOAS_Reliving` 拒绝
→ 通过后才进入 `CSSSkill::Start()` / `HeartBeat()` / `MakeSkillEffect(...)`

这条链说明：

- `Reliving / Controlled` 在 C++ 的主要语义入口，本来就不要求写在 `Leading / Link.Update()` 里。
- effect 自身更像最后一道局部规则，而不是唯一门禁。

### 2. C++ 追击施法 / AI 运行态补门禁

`CSSAI_Hero::WantUseSkillHeartBeat(...)`
→ `Silence` 时 `StopWantUseSkill(TRUE)`
→ 目标失效则停追
→ 否则继续追击直至进入施法距离

`CSSAI::IfPassitiveState()`
→ `eOAS_PassiveState < eOAS`
→ `Dizziness`
→ 拒绝移动/攻击/技能/AI 心跳

这说明 C++ 的“不能继续操作”逻辑，本来就大量分散在 AI 层，而不是全集中在 effect 内部。

### 3. C++ `Leading` effect 自身主链

`CSSSkillEffect_Leading::Update(...)`
→ 若 `bIsCheckTargetSta`：检查 `target != NULL`、`!target.IsDead()`、Hero 锁定目标未变化
→ 检查 `Dizziness / Silence`
→ 到时则 `eLeading_Success`
→ `End()` 时仅 `Success` 触发 `asSkillModelList`

这里最重要的点是：

- effect 自身 **没有** 直接检查 `eOAS_Reliving / eOAS_Controlled`
- 但这不代表整条技能运行链没有这些限制

### 4. C++ `Link` effect 自身主链

`CSSSkillEffect_Link::Update(...)`
→ `master/target` 空则 `Break`
→ `master dead` 或 `canBreak && (Dizziness || Silence)` 则 `Break`
→ 超距则 `Break`
→ 到时则 `Finish`
→ `End()` 时按 `Break/Finish` 走不同 next-effect 链

### 5. Java 当前对应主链

`Skill.canCast(...)`
→ `Dead / Reliving / UnderControl / Stunned`
→ 非普攻 `Silenced`

`Skill.isBlockedByRuntimeStatus()`
→ running 期间复检上述全局状态

`LeadingEffect.onUpdate(...)`
→ `Dead / Reliving / UnderControl / Stunned / Silenced`
→ `checkTargetState`
→ duration 结束成功

`LinkEffect.onUpdate(...)`
→ `Dead / target dead`
→ `linkCanBeBreak && (Reliving / UnderControl / Stunned / Silenced)`
→ 超距 / 到时


Java 这里形成了“双层门禁”：

- skill 全局门禁先挡一层
- effect 自身再挡一层

---

## 算法语义 / 技术细节

### 1. `Reliving / Controlled` 在 C++ 中主要是动作态，而不是 effect 计数器

`Dizziness / Silence` 走的是 `GetFPData(eEffectCate_*)`。

`Reliving / Controlled` 走的是 `GOActionStateInfo.eOAS`。

这两类状态来源不同：

- `Dizziness / Silence` 更像 effect category / FP counter
- `Reliving / Controlled` 更像“当前动作运行态”

因此 C++ 把两者分散在不同门禁层，本身就是合理设计，而不是遗漏。

### 2. `eOAS_PassiveState < eOAS` 是 C++ 的高层总闸门

这句判断在 `CSSSkill::CheckStatus()` 与 `CSSAI::IfPassitiveState()` 都出现过。

它的含义不是“某一个具体 debuff”，而是：

- 当前单位已经进入更高优先级、不可操作的动作态
- 此时技能、移动、AI 行为都应该整体让路

所以 Java 用 `isReliving()`、`isUnderControl()` 直接表达这层语义，是可以理解的工程化展开。

### 3. `isSilenced()` 才是 Java 当前活跃沉默链

当前仓内可见事实：

- `BuffInstance` 在 `DebuffType.SILENCE` 时写 `setSilenced(true, endTime)`
- `StatusEffectManager.isSilenced()` 也把沉默建模成真实状态集合
- `Skill`、`LeadingEffect`、`LinkEffect`、AI 条件等都在消费 `isSilenced()`

说明 `isSilenced()` 是运行态主链。

### 4. `isSilent()` 已完成物理删除

当前仓内可见事实：

- `GameUnit` 中的 `silent` 字段与 `isSilent()/setSilent(...)` 已删除
- `LeadingEffect`、`LinkEffect`、`Skill` 只保留 `isSilenced()` 作为运行时沉默门禁
- 定向回归已切换为 `silencedShouldInterruptLeading`、`silencedShouldBreakLink`、`silencedShouldBlockNonNormalSkillStartCast`

因此当前更准确的口径是：

- `isSilenced()` **是当前唯一沉默主链**
- `isSilent()` **已经不是兼容前提，而是已完成退场的历史遗留位**
- 余下风险只在仓外二方模块是否仍假定这组 `public API` 存在



### 5. Java effect 级比 C++ 更强，但方向并不违背 C++

当前 Java 的 `LeadingEffect / LinkEffect` 把：

- `Reliving`
- `UnderControl`
- `Stunned`
- `Silenced`

都放进了局部 effect 中断门；legacy `Silent` 读口已在 2026-04-10 的最小收口中移除。


这比 C++ effect 本体更激进；但由于 C++ 原本就在 `Skill + AI + ActionState` 层处理 `Reliving / Controlled`，所以 Java 这一步更像：

- **把上层门禁前移为 effect 兜底**
- 而不是完全凭空增加新的战斗语义

---

## 为什么这样设计

### 1. C++ 把门禁拆层，是为了让 effect 只关注局部生命周期

如果 `Leading / Link.Update()` 自己承担所有状态判定：

- effect 代码会不断膨胀
- `Skill / AI / Move / Attack` 会各自重复逻辑
- 动作态与 effect 计数器会混在一起

所以 C++ 选择：

- effect 只管最贴近自身的局部中断条件
- skill/AI 统一承担更广义的“是否还能继续操作”

### 2. Java 前移部分门禁，是为了降低跨层遗漏风险

Java 迁移过程中，如果只保留 C++ effect 级字面判断，容易出现：

- skill 全局门禁被绕过的边界 case
- 新增运行态没有及时同步到所有 effect
- 复杂持续效果在局部链路上表现漂移

因此把 `Reliving / UnderControl` 再放进 effect 层，本质上是以少量重复换取更稳的运行时保护。

### 3. 当前已完成“移除运行时读口 + 物理删除兼容壳”

在完成仓内生产代码、配置、反射/映射与测试依赖审计后，本轮已直接落地最终删除：

- `GameUnit` 中的 `silent` 字段、`isSilent()/setSilent(...)` 方法与 4 处 `silent=false` 清理写口已删除
- `LeadingEffect`、`LinkEffect`、`Skill` 相关注释已同步到“只认 `isSilenced()` 主链”
- 4 个定向测试文件已改成当前真实行为口径，并重新回归通过

因此当前阶段已经不是“继续观望”，而是**仓内物理删除已完成，后续只需关注仓外 API 兼容反馈**。



---

## 优点 / 局限 / 坑点

### 优点

- **能准确区分“effect 自身规则”和“全局运行态门禁”**，避免把 C++ 误读成“只有眩晕/沉默才会打断一切”。
- **给 Java 当前更强门禁找到了合理来源**，后续 code review 不会再把 `Reliving / UnderControl` 直接判成错迁移。
- **把 `isSilenced` 与 `isSilent` 拆开后，后续精简路径更清晰。**

### 局限

- **Java 当前确实不是 effect 级逐字对齐。** 如果需求是“逐帧逐层一模一样”，那这组额外判断依然算行为增强。
- **`isSilent()` 的仓内删除已完成，但仓外二方依赖仍无法在本轮完全证明。** 当前只能确认 `scene-server` 仓内已经不再包含这组 API；若外部模块、脚本桥接或历史序列化仍假定其存在，将体现为发布后的兼容反馈，而不是当前仓内运行链阻塞。



### 迁移时最容易踩的坑

- 只看 `Leading / Link.Update()`，就误以为 C++ 没有 `Reliving / Controlled` 语义。
- 看到 Java effect 比 C++ 多判了几项，就直接回删，忽略了 C++ 的 `Skill / AI / ActionState` 分层门禁。
- 把 `isSilent()` 和 `isSilenced()` 当同一件事，导致错误地把遗留位当成主链状态，或者反过来误删活跃沉默链。

---

## Java 迁移提示

1. **当前更合理的对外口径**
   - `Reliving / UnderControl`：保留，标注为“来自 C++ 全局动作态/AI 门禁的安全前移”，不要表述成“C++ effect 原样如此”。
   - `isSilent()`：已从 battle runtime 与 `GameUnit` `public API` 中物理删除；Java 当前唯一沉默主链是 `isSilenced()/setSilenced(...)`。

2. **本轮已经完成的删除动作**
   - 已删掉 `GameUnit` 中的 `silent` 字段、`isSilent()/setSilent(...)` 方法，以及 4 处 `silent=false` 清理写口。
   - 已同步改掉 `LeadingEffectTest`、`LinkEffectTest`、`SkillMasterRemapTest`、`EffectDependentStopNoCascadeTest` 中的 legacy silent 口径，并重新回归通过。




3. **文档与测试口径要分清**
   - 文档里应明确写“Java effect 级更强，但与 C++ 全局运行态意图不冲突”。
   - 测试如果继续锁当前行为，应把它标成“安全冗余 / 工程增强”，不要误写成“严格 effect 对齐 C++”。

4. **后续若追求更严格对齐**
   - 需要同时审视 `Skill.canCast/isBlockedByRuntimeStatus`、`LeadingEffect`、`LinkEffect`、AI 追击施法、动作态写口，不能只改单个 effect 文件。

---

## 源码定位

### C++

- `SceneServer/SSBattleMgr/SSSkillEffect_Leading.cpp`
  - `CSSSkillEffect_Leading::Update/Begin/End`
- `SceneServer/SSBattleMgr/SSSkillEffect_Link.cpp`
  - `CSSSkillEffect_Link::Update/Begin/End`
- `SceneServer/SSBattleMgr/SSSkill.cpp`
  - `CheckStatus()`
  - `IfSkillUsableWithNowTarget()`
  - `HeartBeat()`
- `SceneServer/SSBattleMgr/SSAI.cpp`
  - `IfPassitiveState()`
- `SceneServer/SSBattleMgr/SSAI_Hero.cpp`
  - `AskUseSkill()`
  - `WantUseSkillHeartBeat()`
  - `HeartBeat()`
- `SceneServer/SSBattleMgr/SSGameUnit.cpp`
  - `BeginAction_Controled()`
  - `BeginAction_Reliving()`
- `SceneServer/SSBattleMgr/SSSkillEffect_Move.cpp`
  - `StartMove()` 内 `BeginAction_Controled(...)`
- `SceneServer/SSBattleMgr/SSPassitiveEffect_Relive.cpp`
  - `BeginAction_Reliving(...)`

### Java

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/effect/LeadingEffect.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/effect/LinkEffect.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/skill/Skill.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/buff/BuffInstance.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/effect/StatusEffectManager.java`

---

## 一句话记忆法

> **C++ 的 `Leading / Link` effect 本体主要看 `Dizziness / Silence`，但 `Reliving / Controlled` 并没有缺席，而是分布在 `Skill + AI + ActionState` 这层总闸门里；Java 当前只是把这部分语义前移成了 effect 级安全冗余。**

## Context

C++ 侧语义（已全量核实）：

- 枚举定义 CommonCPlus/Include/FBAll_Const.h:2545-2548
  EPassiveRangeType{ EPassiveRangeType_All = 0, EPassiveRangeType_Near, EPassiveRangeType_Range }
  同文件 :2560 注释：射程触发类型。0 都可以使用。1 近战，2 远程
- 单位攻击方式枚举 FBAll_Const.h:2066-2068
  EAttackWay{ EAttackWay_Building = 0, EAttackWay_Near, EAttackWay_Range }
  即 Near=1、Range=2，与 EPassiveRangeType 的 1/2 数值对齐，可直接比较。
- 过滤点只有一处：SSPassiveSkillMgr.cpp:117-118（AddPassiveSkill 内，注册触发索引与 OnAdd 之前；
  2026-11-24 全库实测行号，早期文档写的 :111-112 已订正）

    if ((pTarget->GetAttackWay() != EAttackWay_Near && pPSkill->m_pCfg->eRangeType == EPassiveRangeType_Near)
        || (pTarget->GetAttackWay() != EAttackWay_Range && pPSkill->m_pCfg->eRangeType == EPassiveRangeType_Range))
    { return eNormal; }

  等价写法（仅当 rangeType ∈ {0,1,2} 成立）：rangeType != 0 && ownerAttackWay != rangeType ⇒ 拒绝挂载；
  rangeType == 0 不限制。实现 SHALL 按 C++ 原式双条件书写，使非法 rangeType（如 3）按 C++ 一样放行。
- GetAttackWay() 来源（2026-11-24 实证）：SSGameUnit.h:162-165 基类默认返回 EAttackWay_Building(0)；
  SSHero.h:517-520 override 返回英雄配置的 eAttackWay；SSNPC.h:199 的 override 被注释，
  因此 NPC / 建筑一律走基类 0。即 attackWay=0 是确知的 Building，不是「未知 / 未下发」，
  按上式对 NEAR / RANGE 被动一律拒绝。
  触发阶段（CSSPassiveSkill::Trigger 等）没有同类过滤，只有挂载时过滤。

Java 侧现状：

- 配置链路已打通：SPassiveSkillCfg.rangeType（common 共享 POJO，SPassiveSkillCfg.java:41），
  CS 侧 CsSkillCfgManager:455（2026-11-24 实测行号）从 XML 键 eEffectiveAttackWay 读取（默认 0），
  msgpack 切换后真实下发到 SS。
- SS 侧缺口：PassiveSkillConfig 没有 rangeType 字段；PassiveSkillManager.addPassiveSkill(owner, id, nowMillis)
  （PassiveSkillManager.java:90，2026-11-24 实测行号）取到 PassiveSkillConfig 后直接建实例、
  注册触发索引、onAdd，没有过滤。
- 单位攻击方式：UnitConfigManager.getConfig(GameUnit)（UnitConfigManager.java:119）返回 UnitConfig，
  其中 attackWay 字段（UnitConfig.java:50）已由 Hero/NPC 配置解析填充
  （UnitConfigManager.java:473 / :561，2026-11-24 实测行号），目前没有任何消费点——本次是首例。
- 注入入口（Open Question 1 已解决）：BattleConfigLookup.getUnitConfig()（BattleConfigLookup.java:19，
  BattleSession.java:522 实现）已返回 UnitConfigManager；PassiveSkillManager 构造器已持有
  configLookup，SHALL 直接复用，SHALL NOT 新增字段注入或静态获取入口。

## Goals / Non-Goals

**Goals:**

- 被动技能挂载前按射程类型过滤，与 C++ AddPassiveSkill 一致。
- PassiveSkillConfig 承接 rangeType，配置链路闭环。
- 覆盖三种分支的单测：ALL 放行、匹配放行、不匹配拒绝。

**Non-Goals:**

- 不做触发阶段（PassiveSkillInstance 触发时）的射程过滤——C++ 也没有。
- 不改 proto、不改共享 POJO、不改 ConfigPayloadCodec（rangeType 已随 msgpack 下发）。
- 不补 eRangeType 之外的被动配置字段（如其它未移植字段另开 change）。
- 不做配置热更新或运行时改 rangeType。

## Decisions

> 2026-11-24 用户裁定：实施前实证发现 spec / design 在「attackWay=0 放行 vs 拒绝」上与 C++ 原件冲突，
> 裁定「严格对齐 C++」——attackWay=0 也拒绝；本文件 D4 / Open Question 3 / 全部 C++ 与 Java 行号、
> 以及 spec.md 的对应 Requirement / Scenario 已按实证一并订正。

**D1：过滤点放在 PassiveSkillManager.addPassiveSkill，与 C++ AddPassiveSkill 对齐。**
C++ 只在挂载入口过滤一次，之后触发不再校验。Java 侧对应入口就是 addPassiveSkill，
且它在创建 PassiveSkillInstance、注册触发索引、调用 onAdd 之前，插入点天然一致。
*备选*：在 PassiveSkillInstance 构造里过滤（拒绝，时机晚于 C++，且已建对象）。

**D2：owner 攻击方式取 UnitConfigManager.getConfig(owner).attackWay。**
这是 Java 里唯一已有的攻击方式来源（UnitConfig.attackWay 由 Hero/NPC 配置解析填充），
与 C++ pTarget->GetAttackWay() 语义对应。若取不到配置或 attackWay 未下发（0），
按 D4 处理，不误伤。

**D3：枚举 PassiveSkillRangeType 数值直接对齐 C++（ALL=0 / NEAR=1 / RANGE=2）。**
C++ 两个枚举的 1/2 数值对齐才能直接比较，Java 侧沿用同一套数值，避免引入映射表。
POJO 里仍是 int（字段名即 wire 契约，不改类型），枚举只用于 SS 侧判定与可读性。

**D4：严格照抄 C++ 条件，仅对 Java 特有的「配置取不到」兜底放行（2026-11-24 用户裁定）。**
拦截条件：rangeType == NEAR 且 ownerAttackWay != NEAR，或 rangeType == RANGE 且
ownerAttackWay != RANGE，等价于 `rangeType != 0 && ownerAttackWay != rangeType`。
`attackWay=0`（Building）按 C++ 属于确知不匹配，SHALL 拒绝，SHALL NOT 当作「未下发」放行
（早期 D4 与 Open Question 3 在此点自相矛盾，已按 C++ 实证订正）。
仅以下 Java 特有情形放行：rangeType == ALL(0)、owner 为 null、configLookup 或其
getUnitConfig() 为 null、UnitConfigManager.getConfig(owner) 返回 null——C++ 的
pTarget->GetAttackWay() 恒有值，不存在「取不到配置」，故这是兜底而非 C++ 语义放宽。
**哨兵值约束**（2026-11-24 真红实证）：resolveOwnerAttackWay 用 ATTACK_WAY_UNKNOWN=-1 表示
「配置取不到」，SHALL NOT 取 0——0 是合法的 EAttackWay_Building；若哨兵取 0，
isRangeTypeAllowed 的 `ownerAttackWay == ATTACK_WAY_UNKNOWN` 会把 Building 误判为「未知」而放行，
违背严格 C++ 口径。

**D5：拒绝挂载时返回 0 并记 debug 日志。**
C++ 是静默 return eNormal；Java 现有「配置缺失」分支也返回 0 并记 debug
（PassiveSkillManager.java:95-98，2026-11-24 实测行号），沿用同一风格，
便于联调时区分「没这个配置」与「被射程过滤掉」。

## Risks / Trade-offs

- **[修复后部分被动不再挂载，战斗表现变化]** → 这是对齐 C++ 的正确方向，但需要在 all-in-one 冒烟里
  确认角色战力、被动触发次数与预期一致；建议冒烟时打印被过滤掉的 passiveSkillId 便于核对。
- **[UnitConfig.attackWay 数据来源是否齐全]** → 该字段此前无消费点，从未被验证。
  若某些单位的配置里 attackWay 恒为 0（Building），则 rangeType=NEAR/RANGE 的被动一律不会挂到它们身上
  （与 C++ 行为一致，因为 C++ 同样读到 0）。冒烟时需抽查 Hero/NPC 的 attackWay 实际取值。
- **[过滤只在挂载时生效]** → 若某被动在修复前已挂上，修复后不会回溯移除；需重启/重开战斗才生效，属预期。
- **[数值型枚举与 POJO int 混用]** → POJO 保持 int（wire 契约），SS 侧用枚举常量比较，
  避免魔法数字散落；枚举与 POJO 值的对应关系用单测守住。

## Migration Plan

1. 新增 PassiveSkillRangeType 枚举；PassiveSkillConfig 增加 rangeType 字段与 getter/setter。
2. PassiveSkillConfigManager 解码 SPassiveSkillCfg 时 setRangeType(src.rangeType)。
3. PassiveSkillManager.addPassiveSkill 插入射程过滤（经 configLookup.getUnitConfig() 取 UnitConfigManager，
   无需新增注入，见 Open Question 1 结论）。
4. 单测：配置承接 + ALL 放行 + 匹配放行 + 不匹配拒绝 + attackWay=0 拒绝（严格 C++）+
   单位配置 / 配置入口缺失放行。
5. 全量 mvn test；all-in-one 冒烟抽查被动挂载与 attackWay 实际取值。
6. 按移植文档沉淀规则同步 SceneServerAnalysis（details + 08 对照表 + 00 索引）。

**回滚**：纯逻辑补齐，回退提交即可；无需数据迁移。

## Open Questions

1. 【已解决 2026-11-24】PassiveSkillManager 无需新增加注入：BattleConfigLookup.getUnitConfig()
   （BattleConfigLookup.java:19 / BattleSession.java:522）已返回 UnitConfigManager，构造器已持有
   configLookup，直接复用，SHALL NOT 新增静态获取入口。
2. 【本期不补】是否需要在被动被射程过滤时上报统计/告警？本期只记 debug（D5），若联调需要再补。
3. 【已裁定 2026-11-24】建筑类单位（attackWay=Building=0）挂载 rangeType=NEAR/RANGE 被动被拒：
   用户裁定严格对齐 C++，照 SSPassiveSkillMgr.cpp:117-118 拒绝；早期 D4「放行」写法已订正。
   联调期仍需冒烟确认线上配置里没有「给建筑配近战/远程被动」的写法。

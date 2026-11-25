# passive-skill-range-type-filter Specification

## Purpose
定义被动技能挂载前的射程类型过滤契约：SS 侧承接 SPassiveSkillCfg.rangeType，并在创建被动实例前按持有者攻击方式过滤，严格对齐 C++ CSSPassiveSkillMgr::AddPassiveSkill（SSPassiveSkillMgr.cpp:117-118）与 EAttackWay / EPassiveRangeType 数值。

## Requirements

### Requirement: SS 侧 SHALL 承接被动配置的射程类型

SceneServer 解码 NotifyPassitiveSkillCfgList 时 SHALL 将 SPassiveSkillCfg.rangeType
（XML 键 eEffectiveAttackWay，默认 0）写入 PassiveSkillConfig，SHALL NOT 丢弃该字段。

#### Scenario: 配置下发后可读到射程类型

- **WHEN** CS 下发一条 rangeType=2（远程）的被动技能配置
- **THEN** SS 侧 PassiveSkillConfig 的 rangeType SHALL 为 2（RANGE）

#### Scenario: 配置未填写射程类型时取默认

- **WHEN** CS 下发的被动配置 XML 中没有 eEffectiveAttackWay 键
- **THEN** SS 侧 rangeType SHALL 为 0（ALL），即不限制

### Requirement: 挂载被动技能前 SHALL 按射程类型过滤

PassiveSkillManager.addPassiveSkill SHALL 在创建被动实例之前校验射程类型（对齐 C++ CSSPassiveSkillMgr::AddPassiveSkill，SSPassiveSkillMgr.cpp:117-118）：当被动配置的 rangeType 为 NEAR(1) 或 RANGE(2) 且持有者的攻击方式与之不一致时（含 attackWay=0 的 Building），SHALL 拒绝挂载并返回 0，SHALL NOT 注册触发索引，SHALL NOT 调用 onAdd。

#### Scenario: 射程类型与持有者攻击方式一致时放行

- **WHEN** 被动配置 rangeType=NEAR(1)，持有者 attackWay=NEAR(1)
- **THEN** SHALL 正常挂载并返回非 0 的 uniqueId

#### Scenario: 射程类型与持有者攻击方式不一致时拒绝

- **WHEN** 被动配置 rangeType=NEAR(1)，持有者 attackWay=RANGE(2)
- **THEN** SHALL 返回 0，SHALL NOT 创建被动实例，SHALL NOT 注册触发索引

#### Scenario: 射程类型为 ALL 时不限制

- **WHEN** 被动配置 rangeType=ALL(0)，持有者 attackWay 为任意值（含 0）
- **THEN** SHALL 正常挂载，SHALL NOT 因射程类型拒绝

#### Scenario: 持有者攻击方式为 Building(0) 时拒绝

- **WHEN** 被动配置 rangeType=NEAR(1) 或 RANGE(2)，持有者 attackWay=0（SSGameUnit.h:162-165 的 EAttackWay_Building）
- **THEN** SHALL 返回 0，与 C++ SSPassiveSkillMgr.cpp:117-118 一致

### Requirement: 持有者单位配置缺失时 SHALL NOT 误伤

当持有者取不到单位配置、或配置查询入口不可用时，addPassiveSkill SHALL 按「无法判定不匹配」处理并放行，SHALL NOT 判为不匹配而拒绝挂载，SHALL NOT 抛异常；这是 Java 侧特有的兜底（C++ pTarget->GetAttackWay() 恒有值），SHALL NOT 放宽到「attackWay=0」——后者按 C++ EAttackWay_Building=0 属于确知不匹配（FBAll_Const.h:2066-2068）。

#### Scenario: 配置查询入口不可用时放行

- **WHEN** configLookup 为 null 或 getUnitConfig() 返回 null
- **THEN** SHALL 正常挂载，SHALL NOT 抛异常

#### Scenario: 持有者单位配置缺失时放行

- **WHEN** 被动配置 rangeType=NEAR(1)，UnitConfigManager 查不到该持有者的配置
- **THEN** SHALL 正常挂载，SHALL NOT 抛异常

### Requirement: 拒绝挂载时 SHALL 留下可排查的日志

被射程类型过滤掉时 SHALL 记 debug 日志并包含 passiveSkillId、配置的 rangeType 与持有者的 attackWay，
使联调时能区分「配置不存在」与「被射程过滤」。

#### Scenario: 拒绝时输出诊断日志

- **WHEN** 被动因射程类型不匹配被拒绝挂载
- **THEN** SHALL 记录 debug 日志，内容包含 passiveSkillId、rangeType、ownerAttackWay

## ADDED Requirements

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

PassiveSkillManager.addPassiveSkill SHALL 在创建被动实例之前校验射程类型（对齐 C++ CSSPassiveSkillMgr::AddPassiveSkill，SSPassiveSkillMgr.cpp:111-112）：当被动配置的 rangeType 为 NEAR(1) 或 RANGE(2) 且持有者的攻击方式与之不一致时，SHALL 拒绝挂载并返回 0，SHALL NOT 注册触发索引，SHALL NOT 调用 onAdd。

#### Scenario: 射程类型与持有者攻击方式一致时放行

- **WHEN** 被动配置 rangeType=NEAR(1)，持有者 attackWay=NEAR(1)
- **THEN** SHALL 正常挂载并返回非 0 的 uniqueId

#### Scenario: 射程类型与持有者攻击方式不一致时拒绝

- **WHEN** 被动配置 rangeType=NEAR(1)，持有者 attackWay=RANGE(2)
- **THEN** SHALL 返回 0，SHALL NOT 创建被动实例，SHALL NOT 注册触发索引

#### Scenario: 射程类型为 ALL 时不限制

- **WHEN** 被动配置 rangeType=ALL(0)，持有者 attackWay 为任意值（含 0）
- **THEN** SHALL 正常挂载，SHALL NOT 因射程类型拒绝

### Requirement: 攻击方式未知时 SHALL NOT 误伤

当持有者取不到单位配置、或配置中 attackWay 未下发（值为 0）时，addPassiveSkill SHALL 按「无法判定不匹配」处理并放行，SHALL NOT 判为不匹配而拒绝挂载（对齐 C++ EAttackWay_Building = 0，建筑类单位的攻击方式本身就是 0，FBAll_Const.h:2066-2068）。

#### Scenario: 持有者攻击方式未下发时放行

- **WHEN** 被动配置 rangeType=RANGE(2)，持有者单位配置中 attackWay=0（未下发/建筑）
- **THEN** SHALL 正常挂载，SHALL NOT 以 attackWay 缺失为由拒绝

#### Scenario: 持有者单位配置缺失时放行

- **WHEN** 被动配置 rangeType=NEAR(1)，UnitConfigManager 查不到该持有者的配置
- **THEN** SHALL 正常挂载，SHALL NOT 抛异常

### Requirement: 拒绝挂载时 SHALL 留下可排查的日志

被射程类型过滤掉时 SHALL 记 debug 日志并包含 passiveSkillId、配置的 rangeType 与持有者的 attackWay，
使联调时能区分「配置不存在」与「被射程过滤」。

#### Scenario: 拒绝时输出诊断日志

- **WHEN** 被动因射程类型不匹配被拒绝挂载
- **THEN** SHALL 记录 debug 日志，内容包含 passiveSkillId、rangeType、ownerAttackWay

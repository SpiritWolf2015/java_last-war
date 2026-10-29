## Why

C++ 在给单位挂载被动技能前会先按「射程类型」过滤：CSSPassiveSkillMgr::AddPassiveSkill
（SceneServer/SSBattleMgr/SSPassiveSkillMgr.cpp:111-112）用单位的攻击方式与被动配置的
eRangeType 比对，不匹配就直接 return，不挂载。Java 侧 PassiveSkillManager.addPassiveSkill
缺少这一步。

配置字段本身已经打通：SPassiveSkillCfg.rangeType（XML 键 eEffectiveAttackWay）在共享 POJO 里存在，
CS 侧 CsSkillCfgManager:432 已加载，msgpack 切换后也已真实下发到 SS；但 SS 侧 PassiveSkillConfig
没有承接它，PassiveSkillManager 也没有过滤。结果是近战专属 / 远程专属被动会被挂到攻击方式不匹配
的单位上，属于移植缺口。

## What Changes

- PassiveSkillConfig 新增 rangeType 字段（含 getter/setter），PassiveSkillConfigManager 解码
  SPassiveSkillCfg 时承接。
- 新增枚举 PassiveSkillRangeType（ALL=0 / NEAR=1 / RANGE=2），数值与 C++ EPassiveRangeType
  直接对齐（FBAll_Const.h:2545-2548），不做语义化重命名。
- PassiveSkillManager.addPassiveSkill(owner, passiveSkillId, nowMillis) 在配置 rangeType != ALL 时，
  取 owner 的攻击方式（UnitConfigManager.getConfig(owner).attackWay）比对，不匹配则返回 0（不挂载）
  并记 debug 日志，与 C++ 一致。
- 行为变化（BREAKING）：此前会误挂的被动将不再挂载，属于对齐 C++ 的修正。

## Capabilities

### New Capabilities

- passive-skill-range-type-filter: 被动技能挂载前的射程类型过滤（对齐 C++
  CSSPassiveSkillMgr::AddPassiveSkill 的 eRangeType 校验）。

### Modified Capabilities

（无）

## Impact

- **代码**：scene-server 的 passive 包（PassiveSkillConfig、PassiveSkillConfigManager、
  PassiveSkillManager）与新增枚举类。
- **不改动**：proto、共享 POJO、ConfigPayloadCodec（rangeType 已随 msgpack 下发，无需改协议）。
- **依赖**：PassiveSkillManager 需要能取到 UnitConfigManager（其 getConfig(GameUnit) 已存在；
  UnitConfig.attackWay 目前是首例消费点，此前只被赋值未被读取）。
- **战斗表现**：修复后部分被动不再挂载，需要在 all-in-one 冒烟里确认角色战力与被动触发符合预期。

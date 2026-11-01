## 1. AttackDist 数据源（scene-server）

- [x] 1.1 scene-server/.../config/UnitConfigManager.java：UnitConfig 增加 getBaseAttackDist()
      （baseFp 下标 6，对齐 C++ SSGUParameterMgr.cpp:64），与既有 getBaseMaxHp 同模式。
- [x] 1.2 scene-server/.../gameobject/unit/GameUnit.java：增加 attackDist 字段与读写方法。
- [x] 1.3 写入方：英雄在 BattleService 入场时按 getHeroConfigByTypeId 写入；
      NPC 在 UnitConfigManager 应用配置处与 maxHp / moveSpeed 一并写入。

## 2. 普攻距离判定（scene-server）

- [x] 2.1 scene-server/.../battle/combat/HeroSkillChaseSupport.java：isTargetOutOfRange
      对 NORMAL_ATTACK 且单位 attackDist 大于 0 时改用 attackDist；否则沿用 cfg.getCastRange()。
- [x] 2.2 补定向测试：普攻在 AttackDist 内可施放、超出则进入追击；非普攻仍按 castRange；
      attackDist 为 0 时回退 castRange。

## 3. 施放效果可观测性（scene-server）

- [x] 3.1 在技能开始施放并创建效果处记录 DEBUG 日志：battleId、caster、skillId、
      是否普攻、效果 ID 与类型、目标 objGuid（对齐 C++ TraceHeroSkill 的诊断习惯）。
- [ ] 3.2 跑一次联调，据日志判断特效缺失是配置解析缺失还是通知未下发，结论登记到 tasks 与文档。

## 4. 测试与验证

- [x] 4.1 先导出 JDK 21（export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 且把 bin 加入 PATH）。
- [x] 4.2 跑全量 mvn -pl scene-server test 确认既有测试不回归。
- [ ] 4.3 联调：Unity 复测普攻距离与 C++ 接近；按日志定位特效缺失环节。

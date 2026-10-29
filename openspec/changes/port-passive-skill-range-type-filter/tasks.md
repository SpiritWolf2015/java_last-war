## 1. 配置承接（射程类型进入 SS 侧配置对象）

- [ ] 1.1 新增枚举 PassiveSkillRangeType（ALL=0 / NEAR=1 / RANGE=2，对齐 C++ EPassiveRangeType：FBAll_Const.h:2545-2548），放在 scene-server 的 passive 包
- [ ] 1.2 PassiveSkillConfig 新增 rangeType 字段与 getter/setter（默认 ALL=0）
- [ ] 1.3 PassiveSkillConfigManager 解码 SPassiveSkillCfg 时调用 setRangeType(src.rangeType)（POJO 字段已存在，wire 无需改动）

## 2. 挂载前过滤（对齐 C++ AddPassiveSkill）

- [ ] 2.1 确认 PassiveSkillManager 获取 UnitConfigManager 的方式：优先构造器/字段注入，禁止新增静态获取入口
- [ ] 2.2 新增私有判定方法：rangeType 为 ALL 时放行；否则取 UnitConfigManager.getConfig(owner).attackWay 比较，一致放行、不一致拒绝
- [ ] 2.3 取不到 UnitConfig 或 attackWay 未下发（0）时放行，不得判为不匹配（对齐 C++ EAttackWay_Building=0）
- [ ] 2.4 addPassiveSkill 在创建 PassiveSkillInstance、注册触发索引、onAdd 之前插入过滤；拒绝时返回 0 并记 debug 日志（含 passiveSkillId、rangeType、ownerAttackWay）

## 3. 测试

- [ ] 3.1 配置承接单测：下发的 rangeType 能读到，缺省为 ALL
- [ ] 3.2 过滤分支单测：ALL 放行、NEAR+NEAR 放行、NEAR+RANGE 拒绝、RANGE+NEAR 拒绝
- [ ] 3.3 误伤防护单测：attackWay 未下发（0）放行、UnitConfig 查不到放行且不抛异常
- [ ] 3.4 回归：PassiveSkillChildSightTest 等既有的被动相关测试全部通过

## 4. 验证与文档沉淀

- [ ] 4.1 全量 mvn test BUILD SUCCESS
- [ ] 4.2 all-in-one 冒烟：确认被动挂载正常，抽查 Hero/NPC 的 attackWay 实际取值（该字段此前无消费点，首次被使用）
- [ ] 4.3 按 .codebuddy/rules/移植文档沉淀规则.md 同步 SceneServerAnalysis（details 新增被动射程过滤条目、08 对照表、00 索引）
- [ ] 4.4 openspec validate --changes 通过后归档本 change

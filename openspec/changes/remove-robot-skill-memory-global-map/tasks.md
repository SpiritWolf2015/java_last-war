## 1. 定稿（本轮）

- [x] 1.1 实测违规证据：`RobotSkillMemory.MEM` 静态容器、`of` / `clear`、12+ 调用点、`BattleSession:2190` 清理钩子
- [x] 1.2 确认缺口由 `enforce-battle-layer-isolation` 的 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记，另开 change 不静默放过
- [x] 1.3 定稿 D1 目标形态（战斗级实例状态、按构造注入、禁止兼容桥接）
- [x] 1.4 定稿 D2 调用点两个候选方案、D3 清理钩子、D4 门禁登记移除、D5 分批计划
- [x] 1.5 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（留后续轮次，本轮不勾选、不实施）

- [ ] 2.1 批 0 前置实测：行为树节点构造链、`BattleSession.clear` 时序、objGuid 跨战斗复用情况，定 D2 候选
- [ ] 2.2 批 1：新建战斗级状态承载类，`RobotSkillMemory` 改为实例方法
- [ ] 2.3 批 2：技能条件组节点改注入
- [ ] 2.4 批 3：买道具 / 开局等待组节点改注入
- [ ] 2.5 批 4：`BattleSession` 清理钩子改造
- [ ] 2.6 批 5：删除静态表、`KNOWN_CROSS_BATTLE_STATE_GAPS` 移除登记、全库残留归零
- [ ] 2.7 每批独立定向 / 模块全量 / 全模块回归 + 单独本地 commit（不 push）

## 3. 验证与归档（留后续）

- [ ] 3.1 全部批次完成后：全量回归、`spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate`
- [ ] 3.2 同步 `robot-skill-memory-battle-scope` 主 spec 并归档 change
- [ ] 3.3 归档说明注明：纯 Java 架构重构；若涉及 C++ 语义核对，按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`

（定稿批验证：`openspec validate --strict` valid；纯方案文档按 `fix-battle-spec-purpose-sections` 先例不跑 mvn；后续批次各自追加验证记录）

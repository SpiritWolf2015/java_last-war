## 1. 定稿（本轮）

- [x] 1.1 实测违规证据：`RobotSkillMemory.MEM` 静态容器、`of` / `clear`、12+ 调用点、`BattleSession:2190` 清理钩子
- [x] 1.2 确认缺口由 `enforce-battle-layer-isolation` 的 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记，另开 change 不静默放过
- [x] 1.3 定稿 D1 目标形态（战斗级实例状态、按构造注入、禁止兼容桥接）
- [x] 1.4 定稿 D2 调用点两个候选方案、D3 清理钩子、D4 门禁登记移除、D5 分批计划
- [x] 1.5 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（留后续轮次，本轮不勾选、不实施）

- [x] 2.1 批 0 前置实测：行为树节点构造链、`BattleSession.clear` 时序、objGuid 跨战斗复用情况，定 D2 候选
- [x] 2.2 批 1：新建战斗级状态承载类，`RobotSkillMemory` 改为实例方法
- [x] 2.3 批 2：技能条件组节点改注入
- [x] 2.4 批 3：买道具 / 开局等待组节点改注入
- [x] 2.5 批 4：`BattleSession` 清理钩子改造
- [x] 2.6 批 5：删除静态表、`KNOWN_CROSS_BATTLE_STATE_GAPS` 移除登记、全库残留归零
- [x] 2.7 每批独立定向 / 模块全量 / 全模块回归 + 单独本地 commit（不 push）

## 3. 验证与归档（留后续）

- [x] 3.1 全部批次完成后：全量回归、`spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate`
- [x] 3.2 同步 `robot-skill-memory-battle-scope` 主 spec 并归档 change
- [x] 3.3 归档说明注明：纯 Java 架构重构；若涉及 C++ 语义核对，按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`

（定稿批验证：`openspec validate --strict` valid；纯方案文档按 `fix-battle-spec-purpose-sections` 先例不跑 mvn；后续批次各自追加验证记录）

### 实施验证记录（2026-11-09）

- 批 0 前置实测（2.1）：`GameUnit.getSession()` 返回 `BattleContextView`、`BattleSession` 统一实现、12 节点有 null 兜底、测试用真实 `BattleSession` 子类 → 定 D2 候选②；`clear` 只在 `unregisterUnit` 触发。
- 因禁止静态兼容桥接、12 个调用点必须整组切换，D5 分批计划改为**一次改完**（design D5 已更新）。
- 实施（2.2–2.7）：22 个既有文件 + 1 个新窄接口；详见 design「实施结果」。
- 验证（3.1–3.3）：D6 编译 BUILD SUCCESS；定向 87/0/0、模块 1090/0/0、全模块 BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ diff --check / openspec validate（13-0、89-0）全通过；
  全库 `RobotSkillMemory.of(` / `clear(` / `MEM` 残留归零、`KNOWN_CROSS_BATTLE_STATE_GAPS` 清空。
- 两次过程修正：4 个测试 32 处静态调用改经 session 实例；`BattleContextViewContractTest` 同步窄接口清单与数字。
- 归档与提交（3.3）：见最终本地 commit（不 push，由用户推送）。

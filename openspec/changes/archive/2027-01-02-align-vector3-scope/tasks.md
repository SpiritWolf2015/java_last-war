# Tasks

## 1. 预检与选型

- [x] 1.1 单改 `Vector3` 为 `ProcessPojo` 的连锁：2 处 X1 + `Vector3 refs=3`，
  引用边来自 `UnitMovementState` / `GameUnit`；
  验证：临时改动逐字回退，`git status` 零残留。
- [x] 1.2 核实 `readonly_reasons()` 与 `Vector3WriteDao` 写入点，
  排除「发布后只读化」路径；验证：与设计 D1 一致。
- [x] 1.3 移包到 `battle/model/` 预检：第 14/17/4 步全绿，
  第 3 步仅报 STALE 销项信号；验证：临时改动逐字回退。

## 2. 落地销项

- [x] 2.1 移包 + 84 个 FQN import 同步 + 3 个同包测试补 import；
  验证：`mvnw.cmd -pl scene-server -am test-compile -DskipTests` exit=0。
- [x] 2.2 销项基线与 `MessageHandlerManagerScopeContractTest` 计数锁 5 → 4；
  验证：第 3 步 `allowlist=4 violations=0 stale=0`。
- [x] 2.3 给 `GameUnit.java` 基线条目加 `adapter` 适配期标记（规则 7 既定机制，
  条目数不变、不销项）；验证：`CONTRACT_SCOPE_CHANGED` 消失，
  `CS_ADAPTER_CHANGED_GREEN` 真红仍绿。

## 3. 验收

- [x] 3.1 `python scripts/ci/check_all.py` 全 20 步 `ALL CHECKS PASSED`；
  `mvnw.cmd -q test` 全库 exit=0；`openspec validate --changes --strict` 与 `--specs` 通过。
- [x] 3.2 第 3 步 16 条 / 第 13 步 8 条 calls=10 / 第 14 步 1 条 /
  第 15-20 步计数零变化；5 个 `.proto` 与只读外部源码零改动，不适用知识库回写。
- [x] 3.3 change 归档并本地提交（未 push），归档说明登记 D3 剩余 4 条与
  `adapter` 标记的移除条件。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出 commit hash。

## 4. 归档说明（2027-01-02）

- 复用 `align-framework-session-scope` 的移包模式销项 `Vector3`：保持
  `InBattlePojo` 契约，移到 `battle/model/` 使 `scope_of()` 判 battle；
  规则 7 基线 5 → 4（累计 11 → 4）。
- 选型依据见 design.md D1：改契约会牵连 `BattleValueFactoryDao` 20+ 处工厂调用、
  `GameUnitQueryDao.sanitizeOffset` 与 `GameUnit` 的跨族字段，成本远高于移包。
- `GameUnit.java` 的 `adapter` 适配期标记 SHALL 在后续该条销项时一并移除，
  SHALL NOT 借此提前销项或扩大基线。
- 剩余 4 条（`Position` / `GameUnit` / `Hero` / `NPC`）见 design.md D3；
  全 20 步 ALL CHECKS PASSED、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --specs` 通过。

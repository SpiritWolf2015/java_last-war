# Tasks

> 约定：所有 `mvn` / `python` 命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
> 结构锁测试以注释或方法名携带 `Scenario <编号>`，使 requirement → scenario → test 可追溯。
> 本 change 按实测规模分批：本轮交付门禁层 + 规范层 + 存量基线；代码层逐批销项基线至 0 后归档。

## 1. 门禁先行：让隐性反向依赖可检出（本轮已完成）

- [x] 1.1 在 `scripts/ci/check_layer_hygiene.py` 增加 J5「隐性反向依赖」判据与 `hidden_upper_interfaces()` / `collect_infos()`，对声明 `InBattlePojo` / `InBattleDao` 的类扫字段类型，若类型是无契约 `interface` 且其实现类层次含 `Service` / `Controller` 即报 `VIOLATION`。验证：`python scripts/ci/check_layer_hygiene.py --self-test` 19 断言全 OK；改动前 `--root . --all` 精确报出 `GameUnit`（16 字段）与 `UnitMovementState`（1 字段）两处 J5（Scenario H1 / H2 / L1 / L3）。
- [x] 1.2 增加 `load_allowlist()` / `changed_files()` 与只减不增的 `scripts/ci/layer_hygiene_allowlist.txt`：仅放行「基线内 + 未改动 + 只命中 J5」的文件，STALE 强制销项，J1~J4 仍为纯全量硬门禁。验证：`--self-test` 的 `J5_ALLOWLIST_GREEN` / `J5_CHANGED_FILE_TRUE_RED` / `J5_STALE_TRUE_RED` / `J1_TO_J4_NOT_ALLOWLISTED` 四组真红通过（Scenario H5）。
- [x] 1.3 在 `common/src/test/java/.../layer/LayerHygieneContractTest.java` 增 `s6_hiddenLayerDependencyGate`（Scenario H3 / H5），并把 S1 / S2 / S4 语义锁同步到 J5 与基线机制。验证：`mvn -q -pl common -Dtest=LayerHygieneContractTest test` 6 例通过；真红——删 J5 判据、删 `changed_files` 或删 STALE 即 FAIL。
- [x] 1.4 将 J5 接入 `check_all.py` 第 11 步、`openspec/config.yaml`、`change-review.js`、4 个 agent 检查表、`architecture-principles.md` 检查项 19 与 `BattleSession拆分开发规则.md` 4.1.2（J1~J5 表格行、Why 第 4 条、How to apply）。验证：各执行点 `grep -c "J5"` ≥1；`python scripts/ci/check_docs.py --root .` 通过（Scenario H3）。

## 2. 目标契约与规范同步（本轮已完成）

- [x] 2.1 产出 4 份 delta spec（新增 `hidden-layer-dependency-gate`，修改 `battle-session-real-slimming` / `battle-unit-session-binding` / `battle-layer-contract`），锁定「单位不持有能力域句柄」「按实现类层次判定隐性依赖」「临时基线只减不增」。验证：`openspec validate --changes eliminate-pojo-service-backrefs` exit 0。
- [x] 2.2 在 `design.md` / `proposal.md` 记录实测规模（1131 处调用点 / 202 文件）、ThreadLocal 与 per-unit 归属表两种尝试的失败结论（1338 例 / 176 失败）、目标方案 D2 与交付边界 D2a，以及刻意偏离 C++ `m_pcBattle` 的理由。验证：artifacts 与代码现状一致，无「已消除字段」的虚假描述。

## 3. 代码层：分批显式化并销项基线

- [x] 3.1 **批 1（`UnitMovementState#moveHolder`，已销项 1 条基线）**：新建 `scene-server/.../battle/world/UnitCapabilityProvider.java`（`InBattleService`、battle 级、`HashMap`、owner=`BattleActorRuntime` 单虚拟线程、A10 / J1~J5 / 规模规范合规）承接 FORCE 位移持有者回调；`BattleUnitMovementService` 构造注入 provider 并改 3 处读写；`BattleAssembler` 装配 provider；`GameUnitUtils` 删除 `setMoveHolder` / `getMoveHolder` 静态入口；`UnitMovementState` 删 `moveHolder` 字段与 import；同步 `BattleLayerContractTest` / `BattleUnitCapabilityGatewayParityTest` / `ConsumerSiteNarrowingTest` 三处结构锁（含 `Scenario L3` 引用）；从 `layer_hygiene_allowlist.txt` 销项 `UnitMovementState.java`。验证证据：`mvn -pl scene-server -am test-compile` exit 0；`check_layer_hygiene.py --root . --all` 仅剩 `GameUnit.java` 1 条 ALLOWLISTED、violations=0、无 STALE；`check_all.py` 12 步 `ALL CHECKS PASSED`；全量 `mvn test` `BUILD SUCCESS`。
- [x] 3.2 **批 2（`GameUnit` 能力域字段 16 -> 14：`Lifecycle` / `Outbound`）**：`UnitCapabilityProvider` 增加 `bindBundle` 与 `getLifecycle` / `getOutbound`；`BattleAssembler` 装配期绑定并把 provider 注入 `BattleUnitCombatService` 与 `BattleEffectFactory`；`BattleEffectFactory` 把 provider 传给 `SkillEffectFactory` / `PassiveSkillInstance`；`LeadingEffect` / `SummonSkillEffect` / `Skill` / `PassiveEffectRelive` 构造注入 provider 并改用其 getter；`BattleSkillFactory` / `PassiveEffectUtils` / `PassiveSkillInstance` 传递 provider；`GameUnit` 删 2 字段与赋值；`GameUnitUtils` 删 2 个 typed getter；同步 `ConsumerSiteNarrowingTest` / `BattleUnitCapabilityGatewayParityTest` / `LeadingEffectTest` 等结构锁与测试构造点。**基线机制同步升级**：`check_layer_hygiene.py` 的 `load_allowlist` 改为 `fields=N`，`evaluate` 按 J5 命中字段数只减不增判定（支持分批销项、阻断新增），自测改名 `J5_FIELD_COUNT_INCREASE_TRUE_RED`；`config.yaml` / 规则文档 / 语义锁同步。验证证据：`mvn -pl scene-server -am test-compile` exit 0；`check_layer_hygiene.py --root . --all` 输出 `16 -> 14 fields`、violations=0；`check_all.py` 12 步 `ALL CHECKS PASSED`；全量 `mvn test` `BUILD SUCCESS`。
- [x] 3.3 **批 3（`GameUnit` 能力域字段 14 -> 2）**：12 个 `GameUnitUtils` typed getter 改为委托本场聚合句柄 `unit.getBattleSession()`（3 个带 standalone 兜底的逐字保留），签名不变、调用点零改动；`GameUnit` 删除对应 12 个窄接口字段、赋值与 import；同步 `ConsumerSiteNarrowingTest` / `RuntimeObjectContextNarrowingTest` 的结构锁断言。验证证据：`mvn -pl scene-server -am test-compile` exit 0；J5 输出 `16 -> 2 fields`、violations=0；`check_all.py` 12 步 `ALL CHECKS PASSED`；全量 `mvn test` `BUILD SUCCESS`。
- [x] 3.4 **批 4（最后 2 个字段 `aiController` / `buffManager`，基线销项至 0）**：`UnitCapabilityProvider` 增加 per-unit `buffManagers` / `aiControllers` Map 与懒创建 `getBuffManager`（按本场 `getEffectFactory()` 或 standalone 工厂）；`BattleCapabilityBundle` 持有并装配期绑定 provider；`GameUnitUtils` 增 `capabilityOf` / `getBuffManager` / `getAiController` / `setAiController` 静态入口；`GameUnit` 删除最后 2 个窄接口字段、`buffManager` 初始化与 import；89 处 `unit.getXxx()` 调用点改为 `GameUnitUtils` 静态入口；同步 `BattleLayerContractTest` 的失效 verify 与 S5 结构锁（Scenario L3）。**架构结论**：16 个能力域窄接口字段都是同一个 `battleSession` 聚合句柄的重复引用，全部消除；保留唯一聚合句柄 `battleSession`（对齐 C++ `CSSGameObject::m_pcBattle`，由 `battle-unit-session-binding` spec 保护），`isUpperLayer()` 的 `BattleCapabilityBundle` 豁免据此保留，delta spec 已同步为「仅保留一个聚合句柄、不重复持有」。
- [x] 3.5 从 `layer_hygiene_allowlist.txt` 销项 `GameUnit.java`：J5 先报 STALE 强制销项，销项后 `check_layer_hygiene.py` 全库 violations=0、基线为空（Scenario H5）。

## 4. 集成验证与归档（本轮验证已完成；归档待基线清零）

- [x] 4.1 `python scripts/ci/check_all.py`（12 步）、全量 `mvn test`、`openspec validate`、`git diff --check`，记录命令、exit code、用例数与 commit hash。验证证据：check_all.py 12 步 exit 0（ALL CHECKS PASSED），第 11 步输出 2 条 ALLOWLISTED、violations=0、20 断言自测；全量 mvn test exit 0 / BUILD SUCCESS（1338 例，0 failures / 0 errors）；openspec validate exit 0；git diff --check exit 0。
  **批 4 终态补验（2026-12-10）**：`check_all.py` 12 步 exit 0（第 11 步 `layer-hygiene: mode=all scanned=1297 violations=0`、基线为空）；
  全量 `mvn test` exit 0 / BUILD SUCCESS（1338 例）；`openspec validate --changes eliminate-pojo-service-backrefs` exit 0；`git diff --check` exit 0。
- [ ] 4.2 同步 delta spec 到主 spec、归档 change、本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」。

## Workflow follow-up

- 归档由主 agent 单点执行，且 SHALL NOT 在基线未清零前归档（避免把「可检出但未消除」记为「已对齐」）。
- P1/P6 结构变更按停服更新发布，不走热更 patch；`HOTSWAP_PATCH_MODE=1` 下应被第 6 步阻断。

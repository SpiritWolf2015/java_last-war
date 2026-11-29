# Tasks

## 1. 实测与产物（批 1 开工前）

- [x] 1.1 全库实测四层类静态常量范围：66 类 / 194 个，按模块分布落 design D1
- [x] 1.2 实测 `Hero` 14 常量全部生产 / 测试调用点
- [x] 1.3 实测 `HeroAiController` / `HeroRobotAiController` 全部调用点与多态升级路径
- [x] 1.4 实测 `Serializable` 分布与 `transient` 扩散清单
- [x] 1.5 实测 scene-server 契约声明覆盖：611 顶层类 / 204 声明 / 407 游离 / 62 实质业务类
- [x] 1.6 定位 CI 漏报根因：`BattleLayerContractTest` 声明即纳入、
  `check_di_contract_coverage.py` DI 构造点 + 后缀白名单、`fourLayerClassesHoldNoCrossBattleState`
  只拦静态可变字段
- [x] 1.7 新建 change 产物 `.openspec.yaml` / proposal / design / spec delta

## 2. 立规范与五处强制执行点

- [x] 2.1 `.codebuddy/rules/BattleSession拆分开发规则.md` 补 4.1.2「四层架构卫生（J1~J4）」
- [x] 2.2 `openspec/config.yaml` 的 context / design / tasks rules 注入 J1~J4
- [x] 2.3 `.codebuddy/workflows/change-review.js` 的 architecture-principles 维度注入
- [x] 2.4 4 个 agent 检查表注入（architecture-reviewer / rule-compliance-reviewer /
  java-implementer / hotswap-reviewer）
- [x] 2.5 `openspec/architecture-principles.md` A10 检查项同步
- [x] 2.6 `openspec/specs/battle-pojo-anemia/spec.md` 的「10 步」口径改为 11 步

## 3. CI 门禁与基线

- [x] 3.1 新建 `scripts/ci/check_layer_hygiene.py`：J1 / J2 / J3 / J4 四项判据、`--all`、
  `--self-test` 七组十二断言真红、allowlist 子集校验 + STALE 销项
- [x] 3.2 新建 `scripts/ci/layer_hygiene_allowlist.txt`，登记批 1 之外的全部存量违规
- [x] 3.3 接入 `scripts/ci/check_all.py` 第 11 步，步骤总数 10 → 11，脚本清单与文件存在性校验同步
- [x] 3.4 新建 `common/src/test/.../LayerHygieneContractTest.java` 源码语义锁（第 9 步自动纳入）
- [x] 3.5 门禁自测与全量扫描绿灯（`violations=0 stale=0`）

## 4. 批 1：Hero 试点

- [x] 4.1 新建 `gameobject/unit/HeroConsts.java` 承载 14 个常量，逐字保留值与 C++ 对齐注释
- [x] 4.2 删除 `Hero` 的 14 个常量字段；生产 + 测试调用点全部改为 `HeroConsts.Xxx`
- [x] 4.3 删除 `Hero#heroAi` 的 `transient`，订正 `:38-44` 注释
- [x] 4.4 `HeroAiController` → `HeroAiState implements InBattlePojo`（Lombok 纯状态、零手写方法）
- [x] 4.5 `HeroRobotAiController` → `HeroRobotAiState`（继承基类契约、Lombok 纯状态、
  去掉 `implements InBattleService` 与 `AI_TICK_INTERVAL_MS`）
- [x] 4.6 新建 `HeroAiStateUtils` 承载 15 个状态变更 / 行为树方法与 `AI_TICK_INTERVAL_MS`，
  方法体语义等价
- [x] 4.7 全部调用点机械改写：类名 / 返回类型 / `instanceof` / 方法调用 / 测试
- [x] 4.8 `AIController` 等批 1 之外的存量登记基线，代码不动

## 5. 验证与真红

- [x] 5.1 定向测试：`HeroTest` / `HeroRobotAiControllerTest` / `BattleLayerContractTest` /
  `LayerHygieneContractTest` / 相关 AI 与 goods 测试
- [x] 5.2 全量 `mvn clean test`
- [x] 5.3 `python scripts/ci/check_all.py` 11 步 ALL CHECKS PASSED
- [x] 5.4 门禁 `--self-test` 七组十二断言真红全绿
- [x] 5.5 六点真红：逐点破坏 → FAIL → 恢复 → GREEN，最终 `git status` 不变
- [x] 5.6 `openspec validate --changes --strict` / `validate --specs` / `git diff --check`
- [x] 5.7 EOL / 编码 / 行尾空白复核（既有 md 改动前后行尾一致）

## 6. 收尾

- [x] 6.1 勾选本文件全部已完成任务
- [x] 6.2 单独本地 commit（不 push），change 保持 ACTIVE 等批 2+
- [x] 6.3 归档动作本身留待全部批次完成、基线清零、同步主 spec 之后执行，本批不勾

## 后续批次（本 change 保持 ACTIVE，逐批独立 commit）

- [x] 7.1 批 2：按模块收口 J1 剩余 66 类 / 202 常量（实测口径，含 12 处折行声明）
- [x] 7.2 批 3：J2 / J3 游离 AI / Manager / Controller 类（含 `AIController`）
- [x] 7.3 批 4：J4 `GameUnit` / `UnitMovementState` / effect / skill / buff / `BattleSession` transient
- [x] 7.4 基线清零 → 脚本改纯全量硬门禁 → 同步主 spec → 归档

## 批 1 验证证据（2026-11-29，JDK 21）

- `python scripts/ci/check_layer_hygiene.py --self-test`：exit 0，`cases=12 failed=0`。
- `python scripts/ci/check_layer_hygiene.py --root . --all`：exit 0，
  `scanned=1252 allowlist=86 violations=0 stale=0`。
- `mvn -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest=*ContractTest test`：exit 0，
  契约门禁用例全绿（含新增 `LayerHygieneContractTest` 4 例、`BattleLayerContractTest` 全例）。
- `mvn clean test`：exit 0，8 模块 reactor BUILD SUCCESS（1518 用例口径不变）。
- `python scripts/ci/check_all.py`：exit 0，11 步 `ALL CHECKS PASSED`；其中第 3 步
  `violations=0 stale=0`、第 4 步 `points=154 violations=0`、第 5 步 `violations=0`、
  第 10 步 `violations=0`、第 11 步 `violations=0 stale=0`。
- 六点真红：P1 J1 / P2 J4 / P3 J2 / P4 J3 / P5 S3 / P6 S1 逐点字节级破坏 → 对应门禁或
  `LayerHygieneContractTest` FAIL → 字节级恢复 → GREEN；`git status unchanged: True`。
- `openspec validate --changes --strict`：1 passed / 0 failed。
- `git diff --check`：通过，工作副本 Java / md 行尾复核（纯 CRLF / 纯 LF 分别保持）。
- 本地 commit hash：`3a79a60e`（批 1 主提交；本条证据回填为紧随其后的小提交，
  测试树与主提交内容一致）。

## 批 2 验证证据（2026-11-29，JDK 21）

- `python C:/tmp/j1_migrate.py step1`：J1 66 文件 / 202 常量块，解析完整性 `MISSING=0`；
  同名不同值冲突 2 个包（repository / config）拆组，最终 42 个 `XxxConsts`。
- `python C:/tmp/j1_migrate.py step2`：生成 42 个 Consts 类、改写 99 个 Java 文件、
  450 处常量引用；`mvn test-compile` 全 reactor 通过（补 4 处 import、1 处实例变量访问）。
- `mvn clean test`：exit 0，8 模块 reactor BUILD SUCCESS。
- `python scripts/ci/check_all.py`：exit 0，11 步 `ALL CHECKS PASSED`；第 11 步
  `scanned=1294 allowlist=26 violations=0 stale=0`（基线 86 → 26，J1 全部销项）。
- 六点真红：P1 契约类加回常量 / P2 新代码带常量 / P3 基线 STALE / P4 基线未登记 /
  P5 删 J1 判据 / P6 基线子集错配，逐点字节级破坏 → 门禁 FAIL → 恢复 → GREEN，
  `git status unchanged: True`。
- `openspec validate --changes --strict`：1 passed / 0 failed。
- `git diff --check`：通过；改动的 Java / md 行尾按纯 CRLF / 纯 LF 分别保持。
- 本地 commit hash：见本批 5 个模块提交与 1 个收尾提交（`git log`）。

## 批 3 验证证据（2026-11-29，JDK 21）

- `AIController` → `AiBehaviorService` 全库改名：17 个 Java 文本替换、3 个文件重命名、
  旧类名零残留；`AIControllerChaseBoundaryTest` / `AIControllerNpcStrategyTest` 同步。
- J2 实测 16 个游离类：central-server 9 / common 3 / scene-server 4；13 个显式补契约，
  3 个 `Jdbc*Repository` 经 `AbstractJdbcRepository` 继承 `ProcessDao`。
- `check_di_contract_coverage.py` 新增 `scope_for_constructed_type()`：装配类手写 `new`
  构造点作用域以声明契约族优先、包路径兜底；`DiContractCoverageContractTest` S2 补语义锁。
- 补契约后暴露 4 个 J1：`AiBehaviorConsts` / `LeaderboardConsts` / `GateTokenConsts` /
  `CacheManagerConsts` 共迁出 7 个常量（LOGGER 保留原类并豁免）。
- 契约归属纠正：三个 Manager（Buff / Skill / StatusEffect）与 `UnitRegistry` 从临时
  `InBattleDao` 绕路回归 `InBattleService`——dao 路线会因方法签名引用 `BuffInstance` /
  `Skill` / `StatusEffect`（均为 `InBattleService`）触发 dao→service 连锁违规，且被
  `assertNoUpperLayerTypes` 字段检查短路掩盖。按「按职责补契约」与 DIP 新建无契约窄接口
  `BuffManagerAccess`（9 个方法签名）解耦 `GameUnit`（`InBattlePojo`）字段，
  `BuffManager implements InBattleService, BuffManagerAccess`。
- `LayerHygieneContractTest` 新增 S5 语义锁，锁定批 3 契约归属与窄接口解耦落点。
- 基线 `26 → 10`：J1 / J2 / J3 全部销项，仅剩 10 条 J4（留批 4）。
- `mvn clean test`：exit 0，8 模块 reactor BUILD SUCCESS。
- `python scripts/ci/check_all.py`：exit 0，11 步 `ALL CHECKS PASSED`；第 3 步
  `violations=0 stale=0`、第 4 步 `points=155 compliant=137 exempt=18 violations=0`、
  第 5 步 `violations=0`、第 11 步 `scanned=1300 allowlist=10 violations=0 stale=0`。
- 六点真红：P1 J2 契约声明 / P2 pojo 窄接口解耦 / P3 UnitRegistry 层归属 /
  P4 基线 STALE / P5 DI scope 契约族优先 / P6 J2 判据自测，逐点字节级破坏 →
  对应门禁或 `BattleLayerContractTest` FAIL → 字节级恢复 → GREEN，
  `git status unchanged: True`。
- 第 6 步 hotswap structural diff 为 report 模式，列出的 P1 / P6 变更即本批
  `implements` / 字段 / 类名改动，按停服更新发布，不走热更 patch。
- `openspec validate --changes --strict`：1 passed / 0 failed；
  `openspec validate --specs`：139 passed / 0 failed；`git diff --check`：通过。
- 本地 commit hash：见本批本地提交（`git log`）；change 保持 ACTIVE，待批 4 / 批 5。

## 批 4 验证证据（2026-11-29，JDK 21）

- `Serializable` / `Externalizable` 在 scene-server `src/main/java` 零命中（全库实证无
  Java 原生序列化路径）；J4 实测 10 文件 / 47 个 `transient` 字段，另有 `Hero.java`
  一行 Javadoc 说明文字（非字段，不计入）。
- 10 个文件按「只删 `transient` 修饰符、保留其它修饰符 / 注释 / 折行 / CRLF」机械改写，
  共删 47 处；`layer_hygiene_allowlist.txt` 10 条 J4 全部销项，基线清零为仅注释头；
  `LayerHygieneContractTest.s2` 去掉 `entries >= 1` 断言以允许基线为 0。
- `python scripts/ci/check_layer_hygiene.py --root . --all`：
  `scanned=1300 allowlist=0 violations=0 stale=0`；`--self-test` 12 断言全绿。
- `mvn clean test`：exit 0，8 模块 reactor BUILD SUCCESS。
- `python scripts/ci/check_all.py`：exit 0，11 步 `ALL CHECKS PASSED`。
- 六点真红：P1 / P2 加回 transient / P3 基线 STALE / P4 删 J4 判据 / P5 破坏 S2
  清零断言 / P6 删 J1 判据，逐点字节级破坏 → 门禁或 `LayerHygieneContractTest`
  FAIL → 恢复 → GREEN，`git status unchanged: True`。
- `git diff --check`：通过；改动的 Java 保持纯 CRLF，md / 基线文件保持纯 LF。
- 本地 commit hash：见本批本地提交（`git log`）。

## 批 5 验证证据（2026-11-29，JDK 21）

- `check_layer_hygiene.py` 删除 `load_allowlist` / `evaluate` 基线对比与 STALE 分支，
  改为纯全量硬门禁：任何 J1~J4 违规直接报 VIOLATION 并以非零码阻断；`--self-test`
  12 断言改为 `VIOLATION_TRUE_RED` / `NO_VIOLATION_GREEN` / `COMBO_ALL_RULES_BLOCKED`。
- 删除 `scripts/ci/layer_hygiene_allowlist.txt`（存量清零后机制下线，避免永久后门）；
  `LayerHygieneContractTest` S1/S2 改写为锁定「无基线文件、无销项分支、违规即阻断」。
- 同步规则 4.1.2、`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、
  `architecture-reviewer` / `rule-compliance-reviewer` 与 delta spec 的基线口径；
  新建主 spec `openspec/specs/layer-hygiene/spec.md`（4 Requirement / 8 Scenario）。
- `openspec validate --specs`：140 passed / 0 failed；
  `openspec validate --changes --strict`：1 passed / 0 failed。
- `mvn clean test`：exit 0，8 模块 reactor BUILD SUCCESS。
- `python scripts/ci/check_all.py`：exit 0，11 步 `ALL CHECKS PASSED`；第 11 步
  `layer-hygiene: mode=all scanned=1300 violations=0`（无 allowlist / stale 口径）。
- 六点真红：P1 注入 J4 / P2 注入 J1 / P3 破坏纯全量违规判定 / P4 删 J4 判据 /
  P5 恢复基线文件 / P6 门禁重现 STALE 字样，逐点字节级破坏 → 门禁或
  `LayerHygieneContractTest` FAIL → 恢复 → GREEN，`git status unchanged: True`。
- `git diff --check`：通过；改动的 Java 保持纯 CRLF，md / yaml / js / py 保持各自原行尾。
- 归档：`openspec/changes/enforce-layer-hygiene/` →
  `openspec/changes/archive/2026-11-29-enforce-layer-hygiene/`；活动列表清空。
- 本地 commit hash：见本批 2 个本地提交（`git log`）；change 已归档，未 push。

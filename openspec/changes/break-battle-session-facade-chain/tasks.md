# Tasks（v3 · 声明层断链，收缩目标）

> 用户 2026-12-04 裁定「A：收缩目标连续做完声明层断链」。连续执行模式：一次做到底、
> 可拆多个本地 commit、逐批验证、最后统一归档；中途不再打断询问。仅本地 commit，
> **SHALL NOT `git push`**。
> v1 L1（2-getter 收窄）与 v2 L2~L5（5 个 GAP 承载者逐字迁移 → 删契约壳）均经全库实测证伪；
> 本版据实收缩为声明层 / 注入源层断链，**`BattleSession` 方法数不减是合法终态**（design v3 D6）。
> 每批固定 SOP：实测 → 改代码 → 源码锁真红 → 编译 → 定向测试 → 全量 `mvn test` →
> `python scripts/ci/check_all.py`（12 步）→ 本地 commit。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线（已完成）

- [x] 0.1 全库实测：`BattleSession` 2571 物理行 / 290 public 方法 / 1697 有效行，
      `implements BattleContextView`；`BattleContextView extends BattleUnitContext, BattleGuideAccess`；
      `BattleUnitContext` 聚合 14 个窄接口；`BattleResidualCapabilityFacade` 568 行 / 99 委托 /
      唯一字段 `BattleContextView session`；`BattleAssembler` 中 `residualFacade` 24 处、`session` 18 处。
- [x] 0.2 v1 L1 证伪：`BattleOutboundGateway` 20 方法非 16；`BattleNotifyGatewayImpl` 38 高层方法
      委托晚构造 service；`SightNotifyService` / `BattleNotifyService` / `BattleSpawnSystem` 重依赖高层方法。
- [x] 0.3 v2 L2~L5 证伪（L1 前置实测）：`BattleSession` 契约方法含门禁 / 覆写 / 自调用 /
      `bindBattleContext(this)` / 真实实现，非「失去调用点即可删的薄委托壳」；5 个 GAP 承载者早构造
      与其依赖的晚构造 service 成环；`GuideBattleSession` 多态锁定。决定：收缩为声明层断链，
      方法体瘦身不可达（design v3 Context / D6）。
- [x] 0.4 生成 `.openspec.yaml` / `proposal.md` / `design.md` / 2 个 spec delta / `tasks.md`；
      逐版订正至 v3；`openspec validate --changes` 通过。
- [x] 0.5 报告文件规范化：`docs/topics/38-BattleSession断链重构实测报告.md`（NN- 前缀 + 四字段
      front matter + 登记 `00-索引.md`）；删除原报告；`check_docs.py` 零违规。
- [x] 0.6 基线全量 `mvn test` 与 `check_all.py` 12 步 ALL PASSED（`6f60335b` 基线 /
      `7a229320` 批次 0 / `0e7cbe98` v2 订正）；0 行 Java 改动。

## 1. L1 · 能力发布承载者

- [x] 1.1 新建 `BattleUnitCapabilitySource`（`battle/world/`，`implements BattleUnitContext,
      BattleGuideAccess, InBattleService`）：唯一字段 `final BattleSession session`；15 个窄接口
      全部方法逐字委托回 session（参数校验 / 线程门禁 / 单行委托 / 自调用重载语义由 session 保持）；
      单文件单顶层类型，A10 合规（无嵌套 / lambda / 方法引用 / switch / 匿名类）；J1~J4 合规；
      in-battle 作用域，不引入并发原语；有效行 <2000。
- [x] 1.2 `BattleAssembler` 新增字段与早构造（`BattleAssembler.java:174` 位置，替代门面位置），
      保持 `session.attachServices(this)` 时序不变；此批 `BattleSession` 仍 `implements BattleContextView`，
      保证逐批可编译。
- [x] 1.3 编译验证 `mvn -pl scene-server -am clean compile -DskipTests`；记录 exit code。
- [x] 1.4 本地 commit（不 push）。

## 2. L2 · 换注入源

- [x] 2.1 逐处登记 `BattleAssembler` 里 24 处 `residualFacade` 与窄接口 `session` 能力源实参的
      替换目标（全部 → `unitCapabilitySource`）；A1 白名单用途的 `session`（生命周期 / GATE /
      装配 / 多态 / `session.getPlayerBattleStatsProvider()`）逐字保留。
- [x] 2.2 把上述实参替换为 `unitCapabilitySource`；`unitFactory` 注入源换为 capabilitySource；
      构造参数类型逐字不变，编译期 DAG 零环。
- [x] 2.3 `BattleSession.addEffect` 的 `effect.bindBattleContext(this, this, this, this, this)`
      改传 capabilitySource（经 `attachServices` 注入的能力源字段）；`SkillEffect` /
      `FlyEffect` 绑定语义逐字不变。
- [x] 2.4 编译 + 定向回归（`BattleFacadeBehaviorParityTest` / `BattleUnitEventBridgeServiceTest` 等）
      + 全量 `mvn test`；记录用例数与 hash。
- [x] 2.5 写 design L2 批次结论，本地 commit（不 push）。

## 3. L3 · 根对象脱身 + 删门面 / 冗余聚合层

- [x] 3.1 `BattleSession` 去掉 `implements BattleContextView`；删除全部仅因 implements 而存在的
      冗余 `@Override`；209 个 public 方法逐字保留。
- [x] 3.2 删除 `BattleContextView.java` / `BattleResidualCapabilityFacade.java`；
      清理生产代码 import 与 javadoc 引用；`BattleUnitContext` 按 D7 保留并重新定位。
- [x] 3.3 `BattleAssembler` 删除 `residualFacade` 字段与构造行；全库
      `grep -rn "BattleResidualCapabilityFacade\|BattleContextView"` 生产代码零命中。
- [x] 3.4 编译 + 定向回归 + 全量 `mvn test`；记录证据。
- [x] 3.5 写 design L3 批次结论，本地 commit（不 push）。

## 4. L4 · 源码锁演进与真红

- [x] 4.1 15 个源码锁中 `BattleContextView` / `BattleResidualCapabilityFacade` 引用改为
      `BattleUnitContext` / `BattleUnitCapabilitySource` / 窄接口 mock（`mock(BattleContextView.class)`
      → `mock(BattleUnitContext.class)`）；门面计数断言改为 capabilitySource 计数；
      SHALL NOT 降低断言强度。
- [x] 4.2 新增/演进终态锁：验证「全库无 `BattleResidualCapabilityFacade`、无 `BattleContextView`、
      `BattleSession implements` 为空、单位句柄注入源为 `BattleUnitCapabilitySource`」；
      注入旧写法（回添 `implements` / 回添门面 / 单位侧注入 session）FAIL（RED=1），恢复 GREEN=0。
- [x] 4.3 全量 `mvn test` 8 模块 + `python scripts/ci/check_all.py` 12 步（重点第 3 步线程归属 /
      第 4 步 DI 契约 / 第 5 步热更形态 / 第 11 步 J1~J4 / 第 12 步规模）；
      单独复核 `check_hotswap_shape.py --all` 与 `check_java_size.py --all`；记录证据与 hash。
- [x] 4.4 写 design L4 批次结论，本地 commit（不 push）。

## 5. L5 · 收尾、验证与归档

- [x] 5.1 全库实证复核：`git status --short` 确认改动清单；生产代码
      `grep -rn "BattleResidualCapabilityFacade\|BattleContextView"` 零命中；
      `BattleSession implements` 为空；capabilitySource 有生产构造点（非仅测试）；
      `BattleSession` 契约方法一个未删（293→294，+1 getCapabilitySource 接线 getter，D6 边界）。
- [x] 5.2 全量 `mvn test`、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` 全部通过；记录命令 / exit code / 用例数 / commit hash。
- [x] 5.3 逐条勾齐本 tasks.md，核对 scenario → 测试 → 验收项可追溯、无孤儿测试。
- [x] 5.4 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，归档说明中注明理由；并注明「方法体瘦身不可达」实证结论（D6）。
- [x] 5.5 `openspec` 归档：同步 delta spec 到主 spec（`battle-session-capability-chain-decoupling`
      新建、`battle-context-residual-closure` 演进）、归档 change 目录、本地 commit（不 push）。

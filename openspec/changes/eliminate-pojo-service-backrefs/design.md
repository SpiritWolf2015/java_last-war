# Design

## Context

动机见 `proposal.md`。当前形态（`2026-12-10` 实测）：

- `GameUnit`（`InBattlePojo`）有 16 个能力域句柄字段，构造器把 `BattleCapabilityBundle` 逐字段赋给它们；`UnitMovementState`（`InBattlePojo`）有 `MoveHolder moveHolder` 字段。17 处字段、2 个 pojo 类。
- `BattleCapabilityBundle implements InBattleService`，同时实现 17 个能力域窄接口；`AiBehaviorAccess` / `BuffManagerAccess` 的实现类 `AiBehaviorService` / `BuffManager` 也是 `InBattleService`；`MoveHolder` 的实现类 `SkillEffect` 是 `InBattleService`。19 个窄接口本身都不带契约标记。
- 调用点：438 处 / 104 个 `src/main` 文件，其中 314 处走 `GameUnitUtils.getXxx(unit)` 静态 typed getter、93 处直接 `unit.getXxx()`；81 个测试类含相关结构锁。
- 唯一检查 pojo 反向依赖的 `BattleLayerContractTest.isUpperLayer()` 按 `InBattleService.isAssignableFrom(字段类型)` 判定，并显式豁免 `BattleCapabilityBundle`；`check_layer_hygiene.py` 的 J1~J4 无依赖方向判据，`suffix_of` 也不覆盖 `*Access` / `*Gateway` / `*Lookup`。
- `BattleAssembler` 是 battle 级集中装配点，已持有 `bundle` 与全部窄接口实参；`BattleUnitFactory` 只把 bundle 透传给 `Hero` / `BattleNpc` 构造器。
- `BattleThreadContext` 明确 SHALL NOT 持有战斗根对象，且项目无 ThreadLocal 式的「当前 battle」静态上下文；`battle-layer-isolation-gate` 与 A9 禁止跨战斗全局反查入口。

## Goals / Non-Goals

**Goals:**
- pojo 层（`GameUnit` / `UnitMovementState`）零 service / controller 层类型引用（含经窄接口的间接引用）。
- 能力域取用语义不变：本场战斗实例、standalone 单位回退无状态 service、判空语义。
- 新增可回归门禁判据，撤销 `isUpperLayer` 的单点豁免，规范 / spec / 代码 / 执行点四者一致。

**Non-Goals:**
- 不改 C++ 语义、不改线格式、不改线程模型与 command 通道。
- 不重排 `BattleSession` 职责、不拆分 `BattleCapabilityBundle` 本身。
- 不引入 ThreadLocal、静态 provider、`getInstance()` 或任何跨战斗反查结构。
- 不做热更 patch 兼容（P1/P6 结构变更按停服更新发布）。

## Decisions

### D1 · 能力域实例归 battle 级 service 提供者持有

新建 `scene-server/.../battle/world/UnitCapabilityProvider.java`，`implements InBattleService`，落点对照 `BattleSession拆分开发规则.md` 4.1 的 service 行（`battle/world/*Service` 同类落点）。它在 `BattleAssembler` 装配期以 `bundle`（或 17 个窄接口）构造，提供各能力域取用方法；`BattleUnitFactory` 不再接收 bundle，单位构造链不再传战斗上下文。

per-unit 的 FORCE 位移持有者回调 `MoveHolder` 也由该 provider 以普通 `Map`（key 为 objGuid）持有：它是 battle 级运行态、owner 为 `BattleActorRuntime` 单虚拟线程，符合 `线程归属与零额外加锁规则.md`；不单独建 `*Registry`，因为 Registry 属 dao 层而 `MoveHolder` 背后是 service 实现类，单独建会造成 dao→service 的新反向依赖。

**备选与否决理由**：
- 静态 provider / 按 battleId 反查：违反 `battle-layer-isolation-gate`「SHALL NOT 提供按战斗标识反查其它战斗实例的入口」与 A9。
- 把字段类型换成 `Object` 或 `long` 句柄再强转：规避门禁而非消除依赖，明确否决。
- 把 `GameUnit` 错标为 `InBattleService`：数据载体错标层次、绕过 POJO 贫血判据，明确否决。
- 让窄接口 `extends InBattlePojo` 以「变成同层」：接口所有权与实现层次不符，仍是被 service 实现的抽象，明确否决。

### D2 · 目标方案：能力域由 service 侧显式传递，pojo 不持有句柄

`GameUnitUtils` 的 15 个 typed getter 与相关 set/get 方法迁到 battle 级 `InBattleService` 提供者；调用点所在类经装配 / 工厂构造点注入该提供者并显式传参。SHALL NOT 用静态 provider、按 battleId 反查表、ThreadLocal 隐式上下文或给 pojo 加手写 getter 委托来规避。

**实测结论（本轮）**：全库 `src/main` 438 处 + `src/test` 693 处调用点、202 个文件；测试用 `when(unit.getBattleSession()).thenReturn(...)` 给**每单位**指定不同能力域（含 mock bundle 与窄接口 mock），单一 battle 级上下文无法替代。本轮曾试过 `ThreadLocal` 线程绑定与按 objGuid 的线程内归属表，全量 `mvn test` 均为 1338 例 / 176 失败，证明必须逐单位、逐调用点显式化，属于多批次改造。

**备选与否决理由**：
- 静态 provider / 按 battleId 反查：违反 `battle-layer-isolation-gate` 与 A9。
- `BattleThreadContext` 持有战斗根对象 / 加 ThreadLocal：其类注释 SHALL NOT 持有战斗根对象，且线程级单一值无法承载每单位不同绑定。
- 把字段类型换成 `Object` / `long` 句柄、给 pojo 加手写 getter 委托、把 `GameUnit` 错标 `InBattleService`：均为规避门禁而非消除依赖，明确否决。

### D2a · 本轮实施状态：门禁层先行 + 存量基线

本轮交付 J5 判据、执行点、规范与语义锁；存量以 `fields=N` 登记在 `scripts/ci/layer_hygiene_allowlist.txt`，按 J5 命中字段数只减不增（支持分批销项、阻断新增）、STALE 强制销项。批 1 已销 `UnitMovementState`；批 2 把 `GameUnit` 从 16 降到 14。新增同类反向依赖即被阻断，代码层按模块 / 调用点分批改造，每完成一批销项一条基线，最终清零后归档本 change。

### D3 · 门禁判据落在 J5 + 语义锁，撤销单点豁免

在 `scripts/ci/check_layer_hygiene.py` 增加 **J5：隐性反向依赖**——复用 `analyze()` 已有的类形态表，对每个声明 `InBattlePojo` / `InBattleDao` 的类扫字段类型；若字段类型是无契约接口，且沿 `implements` 关系解析出的实现类层次含 `Service` / `Controller`，报 `VIOLATION`。无实现类接口的放行、同层窄接口放行、真红自测（`/self-test` 新增两组断言）随脚本落地；语义锁写入既有 `LayerHygieneContractTest`。执行点沿用 `check_all.py` 第 11 步（不新增步骤名），同步 `openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、4 个 agent 检查表、`architecture-principles.md` 检查项 19。

`BattleLayerContractTest.isUpperLayer()` 中 `type != BattleCapabilityBundle.class` 单点豁免的删除留代码层批次一并收口。

**备选与否决理由**：新建独立 Python 脚本会多一个 `check_all.py` 步骤与配置面，且 J1~J4 已有完整的类形态解析基础，扩为 J5 成本最低；只改 `BattleLayerContractTest` 则 CI 静态侧（第 11 步）仍看不见，无法覆盖「按职责应声明却未声明」的窄接口实现类。

### D4 · 规范与 spec 同步撤销冲突终态

修改 `battle-session-real-slimming`、`battle-unit-session-binding`、`battle-layer-contract` 三份 spec 的 Requirement（delta 见 `specs/`），并同步 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 / 4.1.2（本轮已落地）；81 个测试类中的结构锁断言随代码层批次同步演进。`battle-unit-session-binding` 的 C++ 对齐（`CSSGameObject::m_pcBattle`）作为**刻意偏离**记录在 `proposal.md` Impact：Java 四层契约下 pojo 不能持有 service 聚合实例，而 C++ 的线程模型与零锁约束不受影响。按 `移植文档沉淀规则.md`，本轮无 C++ 语义变更，不回写服务器知识库。

## Architecture Principles Compliance

| # | 状态 | 说明 |
|---|---|---|
| 1 SRP | 满足 | `UnitCapabilityProvider` 只做能力域持有与取用；纯函数留在 `GameUnitUtils` |
| 2 OCP | 满足 | 新增 provider 承载，不改 `BattleCapabilityBundle` 既有能力域实现 |
| 3 LSP | 不涉及 | 不新增子类替换关系 |
| 4 DIP | 满足 | pojo 不再依赖任何能力域抽象；service 侧依赖窄接口而非具体实现 |
| 5 ISP | 满足 | 保留既有 19 个窄接口，不为本轮合并出新的万能接口 |
| 6 LoD | 满足 | 调用点显式传 provider，不经 `unit.getXxx()` 穿透到战斗根对象 |
| 7 CARP | 满足 | 组合注入而非继承 |
| 8 A1 | 满足 | `BattleSession` 不承接任何新逻辑，只保留既有装配 getter |
| 9 A2 | 满足 | provider 由 `BattleAssembler` 装配期构造，无 `getInstance()` / 静态单例 / Spring 注解，XML 配置只在启动期读 |
| 10 A3 | 不涉及 | 不新增虚拟线程 / 异步任务 |
| 11 A4 | 不涉及 | 不触碰服务发现与配置兜底 |
| 12 A5 | 不涉及 | 不触碰连接路由 |
| 13 A6 | 满足 | 调用点签名逐处收敛、语义不变，不删除有调用点的逻辑、不照抄死代码 |
| 14 A7 | 不涉及 | 不触碰 objGuid / effectId 生成 |
| 15 A8 | 不涉及 | 不触碰线格式 |
| 16 A9 | 满足 | 只写 `java_last-war`，C++ / Unity 只读；无跨战斗全局反查结构 |
| 17 A10 | 满足 | 新文件一文件一主体，无嵌套类 / lambda / 方法引用 / `switch` |
| 18 A10 | 满足 | 字段删除、构造器与 `implements` 变更属 P1/P6；按停服更新发布，不走热更 patch |
| 19 A10 / 4.1.2 | 满足 | J1~J4 无新增违规，新增 J5；provider 无 `static final` 常量、无 `transient`、后缀与 `InBattleService` 一致 |
| 20 规模规范 | 满足 | `UnitCapabilityProvider` 有效行远低于 2000 / 200；改动文件不新增超阈值 |

三套契约族不混用：`UnitCapabilityProvider` 只声明 `InBattleService`；依赖沿 controller → service → dao → pojo 单向，pojo 零上层引用。

## Risks / Trade-offs

- [438 处调用点签名改写可能漏改或误改，导致编译失败或语义偏移] → 用 Python 脚本按实测清单机械收敛，每批 `mvn -pl scene-server -am compile` + 定向测试 + `check_all.py` 逐批验证；保留本地 commit 便于按批回滚。
- [81 个测试类含结构锁断言，改字段后大面积真红] → 结构锁与源码同步演进，逐批跑 `-Dtest=*ContractTest` 与触达模块的定向测试，最后全量 `mvn test`。
- [`BattleAssembler` 装配顺序与 DAG] → provider 在 `bundle` 构造之后、依赖它的 service 之前构造，复用既有早构造解环模式；编译期 DAG 零环由装配测试锁定。
- [刻意偏离 C++ `m_pcBattle` 对齐语义] → 在 `proposal.md` Impact 与 `battle-unit-session-binding` delta 中显式留痕；线程模型与零锁约束不变。
- [P1/P6 结构变更] → 明确按停服更新发布；`HOTSWAP_PATCH_MODE=1` 下应被第 6 步阻断。
- [门禁 J5 的保守性] → 静态词法解析不是完整 Java 解析器，跨行字段声明或深层泛型可能漏报；以真红自测 + `BattleLayerContractTest` 反射判据互补复核，SHALL NOT 把 CI 全绿当作无条件证明。

## Migration Plan

1. 先补门禁 J5 与语义锁（此时真红，精确报出 `GameUnit` 16 处 + `UnitMovementState` 1 处，作为「问题可检出」的证明）。
2. 建 `UnitCapabilityProvider` 与 `BattleCapabilityContext`，接 `BattleAssembler` / `BattleActorRuntime` 装配。
3. `GameUnitUtils` 能力域入口委托 provider，签名与 standalone 兜底不变。
4. 删除 `GameUnit` / `UnitMovementState` 的 17 处字段与构造链透传，同步 `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` 与测试构造点；删除 `isUpperLayer` 豁免，同步结构锁测试。
5. 同步规范、配置注入点、workflow、agent 检查表与 `architecture-principles.md` 检查项。
6. 全量 `mvn test` + `python scripts/ci/check_all.py` + `openspec validate`；勾选 tasks、同步 delta spec、归档、本地 commit（不 push）。

回滚：按上述批次保留独立本地 commit，可 `git revert` 逐批回退；门禁与规范为纯增量，不影响运行时行为。

## 批 4 终态订正（2026-12-10）

首轮一次性方案（ThreadLocal / objGuid 归属表）实测 1338 例 / 176 失败后回滚，改按 4 批销项 J5 基线。
批 4 终态与上文「刻意偏离 C++ `m_pcBattle`」「删除 `isUpperLayer` 豁免」「`BattleCapabilityContext`」等描述不一致，
以本节与 4 份 delta spec 为准（历史文字按只增不改留档）：

- `GameUnit` 16 个能力域窄接口字段与 `UnitMovementState#moveHolder` 全部消除，J5 基线销项至 0，全库 violations=0。
- 保留唯一聚合句柄 `battleSession`（`BattleCapabilityBundle`），对齐 C++ `CSSGameObject::m_pcBattle`；
  `BattleLayerContractTest.isUpperLayer()` 的 bundle 豁免据此保留，由 `battle-unit-session-binding` delta 保护。
- 每单位独立运行态由 battle 级 `UnitCapabilityProvider` 按 objGuid 持有，`GameUnitUtils` 静态入口经
  `getEffectChain(unit).capabilityProvider()` 解析本场提供者；`BattleEffectChainAccess` 增加 `capabilityProvider()`。
- 未引入 `BattleCapabilityContext`，未删除 `isUpperLayer` 豁免；迁移计划第 2 / 4 步按此订正执行。
- 本轮为纯重构 / 纯门禁，不涉及 C++ 语义移植，按 `移植文档沉淀规则.md` 不回写服务器知识库。

# Proposal

## Why

1. 战斗内四层架构的 `InBattleController` / `InBattleService` / `InBattleDao` 三类，按目标态应由每场战斗的 `@BattleScope` 编译期 Dagger 图构造为战斗级单例并构造器注入依赖；但现状是「编译期图 + 手写装配器」双轨：`BattleSessionModule.provideBattleSession`（`BattleSessionModule.java:64-86`）里 `new BattleAssembler(...)` + `session.attachServices(assembler)`，`BattleAssembler.java` 手工 `new` 约 82 个战斗内类型，三类契约实例主要由 `new` 产生而非由图构造。
2. 全库实测：声明这三层契约的类 282 个（Service 234 / Controller 27 / Dao 21），`new` 这三类契约实例的边 **756 条 / 169 源文件 / 225 个被构造类型**（字段初始化器 332 条、方法体内 424 条；装配类文件内 131 条、其它文件 625 条）。热点：`GameUnitQueryService` 192 次、`GameUnitWriteDao` 40、`HeroService` 31、`CampRelationService` 30、`GameObjectService` 26。图内目前只有 46 个 `@Provides` 与 40 个 `@Inject` 类，其中仅 14 个是 `InBattle*` 契约类且集中在 controller/入口层。
3. 现有 13 步 CI 门禁没有任何一步以「依赖的构造方式」为判据：`check_di_contract_coverage.py` 只在 `ASSEMBLY_FILE_MARKERS` 命中的装配类文件里提取手写 `new`（`collect_points():209`），且 `classify()` 只判「是否恰好声明一个作用域契约、契约族与 scope 是否匹配」，不判是否经图构造；实测把扫描面放开到全部文件后 `points` 仅 190→235、`violating` 仍为 0。`check_layer_hygiene.py` 的 J1~J9 与 `BattleLayerContractTest` 同样只按契约声明 / 字段类型 / 源码形态判定。因此「声明了契约」与「由 DI 构造」之间的缝隙既合规又无人看守。
4. 这会**显式推翻**归档决策 `archive/2026-11-29-decouple-battle-context-implementations/design.md:239-240`（「SHALL NOT 为了『入图』把整条 tick system 链硬塞进 Dagger 图」）与 `:334`、`archive/2026-12-14-decouple-battle-services-from-root/design.md` D2 的「装配双轨」结论。推翻理由：解环前置条件在这些后续 change 中已大部分完成——8 个 `battle/world` 早构造句柄（6 `*Impl` + 2 `*Handle`）当前构造器无一含 `BattleSession`、已改后置 bind，`BattleContextModule` 15 个 `@Provides` 全部叶子依赖，J9 根对象字段存量已销项至 0；且 `BattleMessageRoutingModule` 的 `@Binds @IntoMap`、`BattleGoodsService` / `BattlePhaseAppService` 的 `@BattleScope` + `@Inject` 已证明单轨形态可跑通。继续维持双轨只会让「四层契约」退化成静态标签。
5. 归档文字按「只增不改」冻结不动，推翻结论与理由记在本 change 的 design；现行执行点（`openspec/config.yaml`、`architecture-principles.md`、`.codebuddy/rules/`、四个 agent 检查表、`change-review.js`、现行主 spec）必须同步，否则 propose/apply 产物与评审维度仍按旧口径生成，与代码互相打架。

## What Changes

- 新增门禁判据：`new <T>` 中 `T` 声明（含继承链）`InBattleController` / `InBattleService` / `InBattleDao` 时 SHALL 报 VIOLATION 并以非零码阻断；判据与 `new` 所在文件、源类层次无关，复用 `check_di_contract_coverage.py` 的 `by_type` 映射与 `check_layer_hygiene.py` 的 `ClassInfo` / `resolve_contracts` 骨架，不新增 CI 步骤；纯全量硬门禁、无基线、无豁免清单，配具名真红自测（含「`new` 值对象 / Pojo 不报违规」绿灯断言）。
- 口径边界（用户澄清后定稿）：判据按**被构造类型**判定，不按「三层类的方法体里有没有 `new` 语句」判定；POJO / 值对象 / 运行期对象（`EffectConfig`、`SkillCastRequest`、`Projectile` 等）与 JDK / 第三方类型的 `new` 保持现状，不工厂化、不重新设计、门禁不触及。
- 削掉 `BattleSessionModule` 9 个 `@Provides(BattleSession)` 的反向依赖（`:96/:108/:120/:132/:144/:156/:168/:180` 与 `:222` 的 `provideMovementAppService`），扩 `BattleContextGraphAcyclicTest` 的 `assertNoReverseDependency` 到 `BattleSessionModule`，补 `@Inject` 构造器 fixture 具名真红。
- 按包族分批把 756 条边收敛为三类处置：A1 类上 `@BattleScope` + `@Inject` 构造器自动入图；A2 依赖 `BattleSeed` / 条件分支 / 接口绑定 / 需二次 bind 者由 `@Provides @BattleScope` 构造；A3 无状态叶子与运行期回调由图提供工厂或 `@Inject`，SHALL NOT 把 `bindDependencies` 参数写进 `@Inject` 构造器。
- 删除 `BattleAssembler.java` 与 `BattleSession.attachServices(...)`，删 `BattleSessionRuntimeFactory` 的 setter 兜底，`BattleSeed` 扩运行期参数（仍为 Lombok `@Getter` 纯 POJO）。
- `BattleSession` 彻底重构：取消 `BATTLE_FACADE_EXEMPT` 豁免与 `check_layer_hygiene.py` 的 `J2_EXEMPT_NAMES`，按四层拆分 1219 行 / 192 字段，取消 21 个 service getter，图外调用者改为注入对应子域。
- 测试夹具统一收敛到 `BattleSessions.createComponent(new BattleSeed(...))`，逐类替换约 82 个测试，最后删除 `TestBundles` / `TestCapabilitySource`。
- 同步现行执行点：`openspec/config.yaml` 的 context / design rules、`openspec/architecture-principles.md` A2 与检查项 9/19、`.codebuddy/rules/BattleSession拆分开发规则.md` 与 `禁止手写进程级单例.md`、`.codebuddy/workflows/change-review.js`、四个 agent 检查表、`openspec/specs/di-contract-coverage/spec.md` 与 6 处主 spec 的 attachServices 描述。

## Capabilities

- `battle-single-track-di`（新增）：战斗内 controller / service / dao 的单一构造来源与门禁判据。

## Impact

- 生产代码：`scene-server/src/main/java/.../battle/di/`、`battle/manager/BattleSession.java`、`battle/manager/BattleSessionRuntimeFactory.java`，以及 169 个含违规 `new` 边的源文件。
- 门禁与规范：`scripts/ci/check_di_contract_coverage.py`、`check_layer_hygiene.py`、`openspec/config.yaml`、`openspec/architecture-principles.md`、`.codebuddy/rules/`、`.codebuddy/agents/`、`.codebuddy/workflows/change-review.js`。
- 测试：`scene-server/src/test` 约 82 个测试类与 2 个夹具，以及 `BattleContextGraphAcyclicTest`。
- 发布：改字段 / 构造器签名 / `implements` 会触发 `check_hotswap_structural_diff.py` 的 P1/P6 结构变更清单，日常 report 不阻断、`HOTSWAP_PATCH_MODE=1` 阻断，故本 change 各批次只能停服更新，SHALL NOT 走 patch 发布。

# Proposal

## Why

归档 change `2027-01-02-semanticize-process-query-daos` 的 `design.md` D4 断言
「按主键化在当前目标态下架构不可达」：`Process*Dao` 声明 `ProcessDao`（进程级），
按主键定位所需的 `UnitTable` / `GameUnitTableDao` / `BattleDataSource` 是
`@BattleScope` 的 `InBattleDao`，进程级 dao 注入战斗级数据源会撞 Dagger 作用域、
第 14 步 J10 基线与规则 7。

本轮三组实证**推翻了该论证**：

1. `scene-server/target/generated-sources/annotations/.../DaggerBattleRootComponent.java`
   中 `ProcessPositionQueryDao_Factory.create()` 被直接传入
   `NpcService_Factory` / `BattleUnitMovementService_Factory` /
   `HeroSkillChaseService_Factory` / `BattleAiFactory_Factory`；
   `BattleCapabilityModule.java:173` 的 `@Provides @BattleScope
   ProcessGameUnitQueryAccess(ProcessGameUnitQueryDao impl)` 同样在
   `@BattleScope` 的 `BattleComponent` 内。这些 dao 与调用方**本来就在同一战斗图作用域**，
   所谓「进程级」只是 `ProcessDao` 契约标签与 `process/dao/` 包路径口径。
2. 试点 A（`ProcessPositionQueryDao` 保持 `ProcessDao`，仅 `@Inject` 构造注入
   `UnitTable`）：`mvnw.cmd -pl scene-server -am compile -DskipTests` exit=0；
   唯一硬阻塞是第 14 步 `VIOLATION UNDECLARED_CROSS_SCOPE_TARGET UnitTable refs=2`
   （`cross_scope_dependency_allowlist.txt` 只剩 `GameUnit|11|4|owner-thread-writable`，
   只减不增，SHALL NOT 新增条目）。
3. 试点 B（同一 dao 契约改为 `InBattleDao` 并注入 `UnitTable`）：编译 exit=0，
   第 14 步 `refs=135 targets=39 allowlist=1 violations=0`（同族化后跨族引用消失）；
   唯一违规是第 3 步规则 7 `VIOLATION CONTRACT_SCOPE_MISMATCH ... declared=battle
   measured=process`（`scope_of()` 按包路径判 process，与 `InBattleDao` 契约族错位，
   基线只减不增）。

因此真实阻塞是**契约族标签 / 包路径口径与第 14 步基线**，不是 Dagger 作用域；
按主键化存在可达路径，但需先做契约同族化 + 作用域口径对齐的专项里程碑。

## What Changes

- 新建本论证 change，记录三组实证、D4 的订正结论、三条后续路径的连锁成本量化
  与推荐顺序；**不修改任何生产代码、门禁脚本、基线或主 spec**。
- 归档文字按「只增不改留档」冻结：已归档 `semanticize-process-query-daos/design.md`
  的 D4 原文 SHALL NOT 改写，本 change 作为订正记录与之并存，并在归档说明里互相指向。
- 在 `design.md` 给出「契约同族化 + 移包对齐 `scope_of()`」的可达路径与需要同步调整的
  第 20 步判据面、第 14 步基线、规则 7 基线、第 4/18 步 DI 门禁清单。

## Capabilities

无（纯论证与只读试点，`.openspec.yaml` 设 `skip_specs: true`）。

## Impact

- 代码：零改动；5 个 `.proto` 与只读外部源码零改动。
- 门禁：零改动，全 20 步与全库测试保持绿（试点为临时改动并逐字恢复）。
- 文档：仅新增本 change 的规划产物；按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  无 C++ 语义变更，不适用知识库回写。

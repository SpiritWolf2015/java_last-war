# battle-single-track-di Specification

## Purpose

把战斗内 controller / service / dao 的构造来源固化为单一可判定契约：三类实例 SHALL 由 `@BattleScope` 编译期 Dagger 图构造并构造器注入，SHALL NOT 由 `new` 产生，手写装配器 SHALL 退场；门禁 SHALL 按被构造类型的契约族判定，值对象 / POJO / JDK 类型的运行期创建 SHALL NOT 被误判。

## Requirements

### Requirement: 三层契约实例 SHALL NOT 由 new 产生，SHALL 由 BattleScope 图构造

`new <T>` 中 `T` 声明（含 `extends` 继承链）`InBattleController` / `InBattleService` / `InBattleDao` 时 SHALL 报 VIOLATION 并以非零码阻断，判据与 `new` 所在文件、源类所属层次无关；这三类实例 SHALL 由每场战斗的 `@BattleScope` 子组件经 `@Inject` 构造器或 `@Provides @BattleScope` 构造为战斗级单例并构造器注入依赖，跨战斗 SHALL NOT 共享；手写装配器与 `attachServices` SHALL 退场。

#### Scenario: S1 new 三层契约类被拦截，值对象与 JDK 类型放行

- **WHEN** 运行门禁全量扫描 8 个模块 `src/main/java`，任一文件出现 `new HeroService()` 或 `new` 一个继承契约基类的子类；同一批文件里另有 `new EffectConfig(...)`、`new SkillCastRequest(...)` 与 `new StringBuilder()`
- **THEN** 前者 SHALL 报 `VIOLATION no-new-of-in-battle-layer` 并以非零码失败，后者 SHALL NOT 报该违规
- **AND THEN** 删掉门禁判据 SHALL 令 `--self-test` 的 `NEW_OF_INBATTLE_SERVICE_TRUE_RED` / `INHERITED_CONTRACT_TRUE_RED` FAIL，逐字恢复后 GREEN

### Requirement: 门禁 SHALL 为纯全量硬门禁且具备真红自测与源码锁

判据 SHALL 接入既有 `check_all.py` 第 4 步，SHALL 为无基线、无豁免清单、无销项分支的纯全量硬门禁，SHALL 具备具名真红自测并同步到现行执行点。

#### Scenario: S2 无基线形态与真红覆盖

- **WHEN** 对未登记文件制造一处 `new` 三层契约类、或检查 `check_di_contract_coverage.py` 是否新增 CI 步骤、读取基线文件、提供可扩充豁免清单或 STALE 销项分支；并检查 `check_all.py` 第 4 步是否以 `--enforce-no-new` 接入硬门禁
- **THEN** 前者 SHALL 直接报 `VIOLATION` 并以非零码阻断，后者 SHALL 确认复用 `by_type` 映射与沿 `extends` 链的契约族解析、无新增步骤与无基线形态，且 `check_all.py` 第 4 步 SHALL 带 `--enforce-no-new`
- **AND THEN** `--self-test` 的 `NEW_OF_INBATTLE_SERVICE_TRUE_RED` / `NEW_OF_POJO_GREEN` / `INHERITED_CONTRACT_TRUE_RED` 三组具名 CASE SHALL 覆盖「真红」「绿灯」「继承链」三类形态，规范条款 SHALL 同步落到 `openspec/config.yaml` 的 context / design rules、`.codebuddy/workflows/change-review.js`、四个评审 / 实施 agent 检查表与 `openspec/architecture-principles.md` 检查项

### Requirement: 编译期图 SHALL 保持零环且装配时序语义 SHALL 等价

把整条 tick system 链纳入 `@BattleScope` 图时 SHALL 先削掉 `BattleSessionModule` 中 `@Provides(BattleSession)` 的反向依赖，SHALL NOT 把 `bindDependencies` 参数写进 `@Inject` 构造器；`BattleContextGraphAcyclicTest` 的 `assertNoReverseDependency` SHALL 覆盖 `BattleSessionModule` 全部 provider，往任一 provider 注入 `BattleSession` SHALL 触发 `[Dagger/DependencyCycle]` 真红；`bindCommandExecutor`、`BattleActorRuntime`、两次 `attachServices` 的既有先后语义 SHALL 由图构造顺序与初始化阶段保证，并 SHALL 有 tick 分发 / 广播 / 心跳 / command 入队的行为等价性测试。

#### Scenario: S3 入图后零环与时序等价

- **WHEN** 运行 `mvn -pl scene-server -am clean compile` 与 `BattleContextGraphAcyclicTest`，并临时给任一 `BattleSessionModule` provider 的参数加上 `BattleSession`
- **THEN** 正常形态 SHALL 编译成功且零环断言通过，注入形态 SHALL 编译期报 `[Dagger/DependencyCycle]` 且静态源码锁 FAIL
- **AND THEN** tick 分发 / 广播 / 心跳 / command 入队的既有定向测试 SHALL 全部通过

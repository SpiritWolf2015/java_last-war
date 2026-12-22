# di-contract-coverage Specification

## Purpose
定义编译期 DI 图构造对象的可观察契约：以 `@Provides` / `@BindsInstance` / Seed 字段 / `@Inject` 构造器四类构造点为锚点静态解析源码，图构造的业务对象 SHALL 恰好实现且只实现进程级 Process* / TCP 会话级 TcpSession* / 单场战斗内级 InBattle* 三套作用域契约之一，作用域 SHALL 与 DI 作用域匹配；门禁以 origin/main 增量 ratchet + 存量 allowlist + STALE 销项落地，弥补现有 LayerContractTest 只做「声明即纳入」形态校验、检不出漏声明的缺口。

## Requirements

### Requirement: DI 构造点 SHALL 静态解析并作为契约覆盖率锚点

`scripts/ci/check_di_contract_coverage.py` SHALL 扫描各模块 `src/main/java`，从剔除注释后的源码提取 `@Provides` 方法返回类型、`@BindsInstance` 参数类型、`*Seed` 类的 `private final` 字段类型、`@Inject` 构造器所在类四类构造点，取并集去重；SHALL NOT 依赖运行时反射判定「是否由图构造」。JDK / 第三方 / 集合 / protobuf 生成类（无项目内源文件）、纯接口、图装配类（Seed / Module / RootComponent / Configuration / GraphEntry / Factory / Component / Assembler / Wiring / Bootstrap 或带 `@Module` / `@Component` / `@Subcomponent`）SHALL 豁免，SHALL NOT 手工登记豁免类别之外的类。

#### Scenario: S1 门禁 SHALL 接入统一入口且步骤编号一致

- **WHEN** 检查 `scripts/ci/check_all.py`
- **THEN** SHALL 引用 `check_di_contract_coverage.py`、含 `[4/11] di-contract coverage` 与 `[10/11] docs information architecture` 编号，且 SHALL NOT 残留 `[9/9]` 旧编号

#### Scenario: S2 判据 SHALL 覆盖增量、豁免与销项

- **WHEN** 检查门禁脚本与 `di_contract_allowlist.txt`
- **THEN** SHALL 含 `origin/main` 基线、`STALE` 销项、`scope-mismatch` 作用域匹配、`ASSEMBLY_NAME_MARKERS` 装配豁免，且 allowlist SHALL 只经 STALE 销项收缩、SHALL NOT 新增放行条目

### Requirement: 未声明契约的 DI 构造对象 SHALL 被阻断

门禁 SHALL 全量扫描构造点：未实现任一契约且非豁免的对象，若不在 allowlist SHALL 报 `MISSING` 并使检查失败；若其所在文件相对 `origin/main` 有变更 SHALL 报 `CHANGED` 并使检查失败，即使已登记 allowlist；已实现契约但家族与 DI 作用域不匹配 SHALL 报 `scope-mismatch` 并失败。allowlist 中不再对应任一未合规构造点的条目 SHALL 报 `STALE` 并失败，防止清单变成永久后门。

#### Scenario: S3 当前仓库 SHALL 零违规零 stale

- **WHEN** 以仓库根执行门禁默认模式
- **THEN** exit SHALL 为 0，输出 SHALL 含 `violations=0 stale=0`

#### Scenario: S4 未声明契约的 DI 构造对象 SHALL 失败

- **WHEN** 迷你仓库里 `@Provides` 返回一个未 implements 任何契约的类
- **THEN** exit SHALL 为 1 且输出 SHALL 含 `MISSING`

#### Scenario: S5 声明进程级契约后 SHALL 通过

- **WHEN** 该类补 `implements ProcessService`
- **THEN** exit SHALL 为 0

#### Scenario: S6 契约作用域错配 SHALL 失败

- **WHEN** 进程级构造点的类实现 `InBattleService`
- **THEN** exit SHALL 为 1 且输出 SHALL 含 `scope-mismatch`

#### Scenario: S7 增量 ratchet 与 STALE 销项 SHALL 生效

- **WHEN** 向 allowlist 注入不存在的条目，或改动已登记的存量未合规文件
- **THEN** 分别 SHALL 报 `STALE` / `CHANGED` 且 exit 1；恢复后 SHALL exit 0

### Requirement: 手写 new 构造点 SHALL 按可枚举判据纳入且三层契约实例 SHALL 由 BattleScope 图构造

`check_di_contract_coverage.py` SHALL 从显式装配类里的 `new Xxx(` 提取覆盖率构造点，仅纳入项目内有源文件、以 `Service` / `Dao` / `Registry` / `Manager` / `Facade` / `Repository` / `Coordinator` / `Table` 结尾的业务对象，SHALL 排除 handler / task / POJO / 第三方 / JDK / 集合 / 生成类 / 纯接口 / 装配类自身；作用域 SHALL NOT 用裸 `/battle/` 子串，SHALL 按模块与包路径反推；单轨目标态下门禁 SHALL 另按被构造类型的契约族（含 `extends` 继承链）检出 `new` 三层契约实例并报 `VIOLATION no-new-of-in-battle-layer`，`InBattleController` / `InBattleService` / `InBattleDao` 三类实例 SHALL 由 `@BattleScope` 编译期 Dagger 图经 `@Inject` 构造器或 `@Provides @BattleScope` 构造并构造器注入，SHALL NOT 由 `new` 产生，值对象 / POJO / JDK 类型的运行期创建 SHALL NOT 被误判。 该判据 SHALL 由 `check_all.py` 第 4 步以 `--enforce-no-new` 接入纯全量硬门禁，违规 SHALL 以非零码阻断。

#### Scenario: S8 手写 new 构造点 SHALL 被捕获且作用域不误判

- **WHEN** 迷你仓库里装配类 `new` 出一个业务 Service 或业务 Table，类型源文件在 `central-server/.../battle/` 业务域包，跑门禁自测
- **THEN** 该类型 SHALL 被捕获为 DI 构造点、作用域 SHALL 判为 `process`（非 `battle`），未声明契约时 SHALL 报 `MISSING`

#### Scenario: S9 非 DI 对象 SHALL NOT 被纳入构造点

- **WHEN** 装配类里 `new` 出 `*Handler` / `*Task` / POJO / 第三方 / JDK 对象
- **THEN** 它们 SHALL NOT 进入构造点集合，门禁 SHALL NOT 因这些对象报违规

#### Scenario: S10 门禁自身 SHALL 有可回归自测且 STALE 销项生效

- **WHEN** 跑门禁 `--self-test`（手写 new 捕获 / scope 不误判 / STALE 销项三个 CASE），并向 allowlist 注入已合规条目
- **THEN** 自测 SHALL 全绿，注入的条目 SHALL 报 `STALE` 且 exit 1，恢复后 SHALL exit 0

#### Scenario: S11 表类构造点 SHALL 被捕获且作用域与契约匹配

- **WHEN** 战斗级 `*Table` 构造点未声明任何作用域契约（迷你仓库以装配类 `new` 复现）
- **THEN** 门禁 SHALL 把它计为覆盖率构造点并报 `MISSING`；补齐战斗内 dao 层契约后 SHALL 通过且作用域 SHALL 判为战斗内；单轨目标态下该表 SHALL 由 `@BattleScope` 图构造，SHALL NOT 由 `new` 产生

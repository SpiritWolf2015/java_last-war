# di-contract-coverage Specification

## Purpose
定义编译期 DI 图构造对象的可观察契约：以 `@Provides` / `@BindsInstance` / Seed 字段 / `@Inject` 构造器四类构造点为锚点静态解析源码，图构造的业务对象 SHALL 恰好实现且只实现进程级 Process* / TCP 会话级 TcpSession* / 单场战斗内级 InBattle* 三套作用域契约之一，作用域 SHALL 与 DI 作用域匹配；门禁以 origin/main 增量 ratchet + 存量 allowlist + STALE 销项落地，弥补现有 LayerContractTest 只做「声明即纳入」形态校验、检不出漏声明的缺口。

## Requirements

### Requirement: DI 构造点 SHALL 静态解析并作为契约覆盖率锚点

`scripts/ci/check_di_contract_coverage.py` SHALL 扫描各模块 `src/main/java`，从剔除注释后的源码提取 `@Provides` 方法返回类型、`@BindsInstance` 参数类型、`*Seed` 类的 `private final` 字段类型、`@Inject` 构造器所在类四类构造点，取并集去重；SHALL NOT 依赖运行时反射判定「是否由图构造」。JDK / 第三方 / 集合 / protobuf 生成类（无项目内源文件）、纯接口、图装配类（Seed / Module / RootComponent / Configuration / GraphEntry / Factory / Component / Assembler / Wiring / Bootstrap 或带 `@Module` / `@Component` / `@Subcomponent`）SHALL 豁免，SHALL NOT 手工登记豁免类别之外的类。

#### Scenario: S1 门禁 SHALL 接入统一入口且步骤编号一致

- **WHEN** 检查 `scripts/ci/check_all.py`
- **THEN** SHALL 引用 `check_di_contract_coverage.py`、含 `[4/10] di-contract coverage` 与 `[10/10] docs information architecture` 编号，且 SHALL NOT 残留 `[9/9]` 旧编号

#### Scenario: S2 判据 SHALL 覆盖增量、豁免与销项

- **WHEN** 检查门禁脚本与 `di_contract_allowlist.txt`
- **THEN** SHALL 含 `origin/main` 基线、`STALE` 销项、`scope-mismatch` 作用域匹配、`ASSEMBLY_NAME_MARKERS` 装配豁免，且 allowlist SHALL 保留实测存量集合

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

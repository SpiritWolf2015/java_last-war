# Proposal

## Why

里程碑 B / M2-5 第十个子批：基线剩 53 条时，`CentralRuntimeBootstrap` 单文件仍占
20 条 assembly 构造边，其中 10 条是 `Jdbc*Repository` 的同构有参构造
（全部 `new JdbcXxxRepository(jdbcTemplate)`）。里程碑 design D2 的
M2-3d 已把这批列为「需先论证 `@BindsInstance` 运行期值形态」的遗留项。

实证：10 个实现类全部 `implements ProcessDao`、构造器单参 `JdbcTemplate`、无 `@Inject`；
`JdbcTemplate` 是 `common.compat` 的自有等价类型，未声明三族契约。
若直接以 `@BindsInstance JdbcTemplate` 作为 DI 锚点，第 4 步
`check_di_contract_coverage.py` 的 `BINDS_INSTANCE_RE` 会把它登记为构造点并要求
`no-layer-contract` 豁免，违反「SHALL NOT 通过把文件加进 allowlist 放行新增违规构造点」；
若给它补契约，则第 18 步 `layer_types()` 会把它纳入判定面，全库 2 处生产
`new JdbcTemplate(...)` 又变成新违规构造边。

## What Changes

- 新建 `CentralRepositoryComponent` 编译期子图：`@Component.Builder` 以 `@BindsInstance`
  绑定 `javax.sql.DataSource`（JDK 接口，`external-or-generated` 合法豁免），
  provision 10 个 `ProcessDao` 仓储。
- 10 个 `Jdbc*Repository` 构造器改接收 `DataSource` 并标 `@Inject`，dao 内部
  `new JdbcTemplate(dataSource)` 构造自有模板；`JdbcTemplate` 保持无契约的
  compat 类型，不进入第 18 步判定面。
- `CentralRuntimeBootstrap` 抽出 `dataSource(config)`，10 处手写 `new` 改为
  子图 provision 转发，类级 Javadoc 同步订正为 10 个子图 provision。
- 定向测试按两种构造器形态适配（图构造实现接收 `DataSource`，其余接收
  `JdbcTemplate`），基线销 10 条（53 → 43），主 spec 新增 S24 Requirement。
- `RUNTIME_OWNER_CREATIONS` 有限具名例外保持 20 条不变，语义锁 S19 计数锁
  与 `RUNTIME_OWNER_LIMITED_GREEN` 真红计数不变。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「中心服原生 JDBC 仓储 SHALL 由 `@BindsInstance`
  运行期数据源子图构造」Requirement 与 S24 Scenario。

## Impact

- 代码：1 个新编译期子图 + 10 个 `ProcessDao` 实现 + 1 个装配入口 + 3 个定向测试；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步新增 10 个 `inject@` 构造点（全部 `ProcessDao` / process 合规）与
  1 个 `binds@DataSource` 外部豁免；第 18 步 hits 与 allowlist 同降 10 条；
  第 3 步 16 条 / 第 13 步 8 条 / 第 14 步 refs=155 / 第 15、16、17 步保持绿。
- **BREAKING**：10 个构造器参数类型由 `JdbcTemplate` 改为 `DataSource` 属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁与装配收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-29）

- M2-5 第十个子批，销 10 条（53 → 43）；全 18 步 exit=0（hits=43 / allowlist=43）、
  全库测试通过、`openspec validate --changes --strict` / `--specs` 通过，
  5 个 `.proto` 零改动。
- 本机 `python` 仅为 WindowsApps 占位别名，本批用临时免安装 Python 3.13.1
  （不落仓库、不改工程环境）复现了 `check_all.py` 全 18 步与全库语义锁测试；
  第 18 步另按脚本 `measure()` 同等口径做了静态等价核验（见 design.md D4）。

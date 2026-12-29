# Design（中心服仓储有参构造边子图化）

## Context（实证）

第 18 步基线剩 53 条时，`central-server` 占 22 条 assembly，其中
`CentralRuntimeBootstrap.java` 单文件 20 条；10 条 `Jdbc*Repository` 全部是
`new JdbcXxxRepository(jdbcTemplate)` 同构形态。逐类核对结果：

| 项 | 实测 |
|---|---|
| 契约声明 | 10/10 `implements ... ProcessDao`，`scope_of()` 判 process |
| 构造器 | 10/10 单参 `JdbcTemplate`，其中 9 个 `super(jdbcTemplate, Xxx.class)`，1 个字段赋值 |
| `@Inject` | 0/10 |
| 生产调用点 | 10/10 仅在 `CentralRuntimeBootstrap` |
| 测试调用点 | 6 处显式 `new` + 1 处 `getConstructor(JdbcTemplate.class)` 反射覆盖 12 个实现 |

## Decisions

### D1 运行期值的绑定类型选择（本批关键裁定）

`check_di_contract_coverage.py` 的 `collect_points()` 把 `@BindsInstance` 参数类型
登记为 `binds@` 构造点，`classify()` 要求其源文件声明三族契约或以
`external-or-generated` 豁免；`@Provides` 返回类型同样被 `PROVIDES_RE` 登记。
因此运行期值 SHALL 选「JDK / 第三方接口」或「已声明契约的值对象」作为种子，
SHALL NOT 选 `JdbcTemplate` 这类无契约的本工程 compat 类型：

- `@BindsInstance DataSource` → `javax.sql.DataSource` 无本工程源文件，
  `path is None` 走 `external-or-generated` 豁免，与既有
  `ConnectionManagerComponent` 的 `EventLoopGroup` 同形态。
- 10 个 `@Inject` 构造器接收 `DataSource`，dao 内部 `new JdbcTemplate(dataSource)`；
  `JdbcTemplate` 不以 `BUSINESS_SUFFIXES` 结尾、不声明六类契约，
  既不进第 4 步 `new@` 构造点，也不进第 18 步 `layer_types()` 判定面。
- SHALL NOT 给 `JdbcTemplate` 补 `ProcessDao` 契约来「过门禁」：那会把
  `all-in-one/config/DataSourceConfig.java` 与 `CentralRuntimeBootstrap.java`
  的 2 处 `new JdbcTemplate(...)` 变成新的第 18 步违规构造边，与基线
  「只减不增」冲突。

### D2 子图形态与装配入口

`CentralRepositoryComponent` 为 `@Singleton @Component` 接口，10 个 provision 方法 +
`@Component.Builder` 嵌套接口（H1 的 `@Component.Builder` 精确例外）+ 静态 `create(DataSource)`
转发，与 `ConnectionManagerComponent` / `HandlerRegistryComponent` 一致。

`CentralRuntimeBootstrap.start()` 里 `jdbcTemplate(config)` 改为 `dataSource(config)`
返回 `DriverManagerDataSource`，同一数据源既构造 `JdbcTemplate`（供
`GuideStepDao.configure` 使用）又 `create(dataSource)` 建子图；10 处赋值改为
`repositoryComponent.jdbcXxxRepository()`，装配顺序与 `init()` / `configure()` 时序不变。

### D3 测试适配

`JdbcStatusRepositoryTest` / `SqliteEntityTableBootstrapTest` 的显式 `new` 改传
`DataSource`；`CentralJdbcRepositoryTest` 的 S1 反射覆盖 12 个实现，其中
9 个已改 `DataSource` 构造、余下 3 个仍为 `JdbcTemplate` 构造，
故按构造器形态分流（先试 `DataSource`，无该构造器再用 `JdbcTemplate`）。
S2/S3 的 schema 与接口完整性断言不受影响。

### D4 验证口径与执行点

- 第 4 步：新增 10 个 `inject@` 构造点全部合规；`binds@DataSource` 外部豁免；
  `di_contract_allowlist.txt` 仍为空，SHALL NOT 追加条目。
- 第 18 步：`hits` 与 `allowlist` 同降 10 条（53 → 43），无 `UNDECLARED_DI_NEW` /
  `STALE`；`RUNTIME_OWNER_CREATIONS` 20 条、`NAMED_ASSEMBLY_FACTORIES` 4 条不变，
  `DiSingleTrackContractTest` S19 计数锁与 `RUNTIME_OWNER_LIMITED_GREEN` 真红无需改动。
- 本机 `python` 仅为 WindowsApps 占位别名、无解释器；本批以临时免安装的
  Python 3.13.1（置于系统临时目录、不落仓库）复现 `check_all.py` 全 18 步与
  依赖 Python 的语义锁测试，全 18 步 exit=0。另按脚本 `measure()` 的同等口径
  （六类契约类型集合 × `new <Type>(` 构造边 × 两个有限例外集合 × 基线比对）
  做静态等价核验，结果同为 `hits=43 / allowlist=43 / violations=0`；
  该环境限制 SHALL NOT 被解读为门禁可跳过。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖方向由装配入口单向指向 dao、子图只承担构造、
基线只减不增、新文件一主体且仅含 `@Component.Builder` 精确例外。
不新增 Spring 注解、不新增业务单例、不改 BattleSession、不改消息 ID / 线格式、
不动只读外部源码；构造器参数变化属 P1 结构变更，发布走停服更新。

# Design（中心服业务服务有参构造边子图化）

## Context（实证）

第 18 步基线剩 43 条时，central 侧 12 条；本批逐条核对 10 条
「编译期可表达」的有参构造边：

| 构造边 | 契约 / 构造器形态 | 参数 |
|---|---|---|
| `AiRobotIdentityService` | `ProcessService`，显式构造器 | `AiRobotNameCfgManager`（`@Inject` 无参） |
| `AsyncPersistenceManager` | `ProcessService`，显式构造器 | `StatusRepository` 接口 |
| `CsCfgFanoutService` | `ProcessService`，显式 3 参构造器 | 2 个 `@Inject` 配置表 + `ConfigPayloadCodec` |
| `GuildManager` / `InventoryManager` | `ProcessService`，Lombok `@RequiredArgsConstructor` | 各 3 个仓储接口 |
| `QuestManager` | `ProcessService`，Lombok `@RequiredArgsConstructor` | 3 个仓储接口 + `StatusCache` 接口 |
| `HeroOwnershipService` | `ProcessService`，显式 4 参构造器 | 仓储接口 + 2 个配置表 + `String` 运行期值 |
| `MatchAiFillWaitConfig` | `ProcessService`，已有 `@Inject` | 两个 `int` 运行期值 |
| `MatchMgr` | `ProcessService`，已有 `@Inject` | `MapLogicCfgManager` + `MatchAiFillWaitConfig` |
| `UserStatusService` | `ProcessService`，显式 5 参构造器 | 仓储 / 缓存接口 + `AsyncPersistenceManager` + 2 个配置表 |

## Decisions

### D1 接口参数的绑定形态（与上批 D1 一脉相承）

接口参数 SHALL 由 `@BindsInstance` 直接绑定到子图，SHALL NOT 改成具体 `Jdbc*Repository`
类型（会把 service → dao 的依赖方向固化为具体实现，违反 A2 / DIP），
SHALL NOT 用 `@Provides` 转发接口后在装配入口 `new` 具体类（第 18 步违规）。

第 4 步 `BINDS_INSTANCE_RE` 会把绑定类型登记为 `binds@` 构造点：
接口类型经 `is_interface()` 走 `interface` 豁免；`int` / `String` 类型分别是
原语与外部类型，`add()` 对 `String` 直接排除、`int` 因无本工程源文件走
`external-or-generated` 豁免。实测第 4 步 `allowlisted=0 violations=0`，
`di_contract_allowlist.txt` 无需追加条目。

### D2 运行期值的限定符

`String fallbackHeroIds` 无 qualifier 唯一绑定；两个 `int` 同类型，
SHALL 以 `@Named("aiFillWaitMinSeconds")` / `@Named("aiFillWaitMaxSeconds")`
在 `@BindsInstance` 方法参数与 `MatchAiFillWaitConfig` 的 `@Inject` 构造器参数上
对称声明，SHALL NOT 改成包装类型或值对象绕过。配置值仍由
`configXml.intConfig / textConfig` 从同一 `ServerConfig` 快照读取，默认值与
`MatchAiFillWaitConfig` 的非法值兜底语义不变。

### D3 构造器形态与测试兼容

- 3 个 Lombok `@RequiredArgsConstructor` 改为**签名完全相同**的显式 `@Inject`
  构造器，字段顺序与赋值逐字对齐；`@Slf4j` 保留，测试里 10 余处 `new` 零改动。
- `CsCfgFanoutService` 保留 3 参构造器供既有测试使用，新增 2 参 `@Inject`
  构造器构造无状态 `ConfigPayloadCodec`（无契约的 compat 工具类型，不进第 18 步判定面）。
- `@Named` 只加在参数上，不改 `MatchAiFillWaitConfig` 的签名与校验逻辑。
- `CentralServiceConfiguration.userStatusService(...)` 改为子图 provision 后成为
  零调用死方法，按 A9 删除，类级 Javadoc 同步订正为两个子图的分工。

### D4 未纳入本批的 2 条与后续路径

- `CentralProcessGraphEntry|CentralActorExecutor`：参数为 `DispatchCommandSink`，
  其唯一实现 `ActorCommandSink` 在 `initializeGraph()` **构建根组件之后**才由
  `globalActor` 派生，编译期图无法表达该时序；SHALL NOT 塞进本子图。
  后续子批按第九批 design 的四条依据逐条论证「图入口 / 每模块独立 owner 通道」
  是否属 `RUNTIME_OWNER_CREATIONS` 有限具名例外，或改造根组件的 `@Provides`
  转发，SHALL NOT 靠扩豁免清单绕过。
- `BattleAchievementFacade|AchievementManager`：字段初始化的一次性 `new`，
  属第九批 design 的 C 类（无状态服务 / 算法对象的一次性 new），
  后续子批按 A9 死代码判定或改注入，SHALL NOT 混入具名例外集合。

### D5 验证口径与执行点

- 第 4 步：新增 10 个 `inject@` 构造点全部 `ProcessService` / process 合规，
  14 个 `binds@` 锚点走接口 / 原语 / 外部豁免；`di_contract_allowlist.txt` 仍为空。
- 第 18 步：`hits` 与 `allowlist` 同降 10 条（43 → 33），无 `UNDECLARED_DI_NEW` /
  `STALE`；`RUNTIME_OWNER_CREATIONS` 20 条、`NAMED_ASSEMBLY_FACTORIES` 4 条不变，
  `DiSingleTrackContractTest` S19 计数锁与 `RUNTIME_OWNER_LIMITED_GREEN` 真红无需改动。
- `mvnw.cmd -pl central-server -am compile` 由 Dagger 注解处理器在图构建期校验
  14 个绑定与 10 个 `@Inject` 构造器的可解析性；全 18 步、全库测试与
  `openspec validate` 由临时免安装 Python 3.13.1 复现（不落仓库）。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：service 仍只依赖 dao 接口、子图只承担构造、
基线只减不增、新文件一主体且仅含 `@Component.Builder` 精确例外。
不新增 Spring 注解、不新增业务单例、不改 BattleSession、不改消息 ID / 线格式、
不动只读外部源码；构造器签名不变，发布形态不受本批影响。

# Proposal

## Why

里程碑 B / M2-5 第十一个子批：上批把 10 条 `Jdbc*Repository` 有参构造边收进
`CentralRepositoryComponent` 后，central 侧仍剩 12 条基线，其中 11 条是有参装配期
构造边（10 条 `ProcessService` + 1 条 `CentralActorExecutor`）。
`CentralRuntimeBootstrap` 里 9 条与 `CentralServiceConfiguration` 里 1 条的参数形态
以「仓储 / 缓存接口 + 运行期配置值」为主，属于里程碑 design D2 中
M2-3d「需先论证 `@BindsInstance` 运行期值与具名承载者形态」的遗留项。

实证（逐类核对，见 design.md D1）：10 个被构造类全部 `implements ProcessService`，
配置管理器与 `MatchMgr` / `MatchAiFillWaitConfig` 已有 `@Inject` 构造器，
3 个 Manager 由 Lombok `@RequiredArgsConstructor` 生成构造器；
接口参数若改成具体 dao 类型会破坏 service → dao 的依赖方向（A2 / DIP），
若给接口补 `@Provides` 转发又需要在装配入口手写 `new` 具体类，与第 18 步冲突。

## What Changes

- 新建 `CentralBusinessComponent` 编译期子图：`@Component.Builder` 以
  `@BindsInstance` 绑定 11 个仓储 / 缓存接口、`String fallbackHeroIds` 与
  两个带 `@Named` 的 `int` 配置值，provision 10 个 `ProcessService` 业务对象。
- 10 个业务类补 `@Inject`：3 个 Lombok 类改显式构造器（签名不变）、
  `CsCfgFanoutService` 保留 3 参构造器并新增 2 参 `@Inject` 构造器、
  `MatchAiFillWaitConfig` 参数加 `@Named`，其余构造器直接标 `@Inject`；
  测试调用点零签名破坏。
- `CentralRuntimeBootstrap` 在 repository provision 后构建子图并改为 provision 转发；
  `CentralServiceConfiguration` 删除零调用收益的 `userStatusService(...)` 工厂方法，
  类级 Javadoc 同步订正。
- 基线销 10 条（43 → 33），`RUNTIME_OWNER_CREATIONS` 有限具名例外保持 20 条不变，
  主 spec 新增 S25 Requirement。
- `CentralProcessGraphEntry|CentralActorExecutor` 与 `BattleAchievementFacade|AchievementManager`
  两条未纳入本批，理由与后续路径见 design.md D4。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「中心服业务服务 SHALL 由运行期值绑定的编译期子图构造」Requirement 与 S25 Scenario。

## Impact

- 代码：1 个新编译期子图 + 10 个 `ProcessService` 实现 + 1 个装配入口 +
  1 个 service 工厂；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步新增 `inject@` 构造点与 `binds@` 接口 / 原语锚点，
  `di_contract_allowlist.txt` 仍为空；第 18 步 hits 与 allowlist 同降 10 条；
  第 3 步 16 条 / 第 13 步 8 条 / 第 14 步 refs=155 / 第 15、16、17 步保持绿。
- **BREAKING**：构造器签名与测试调用点零改动，注解形态变化不属 P1 / P6 结构变更，
  发布形态不受本批影响。
- 文档：纯 Java 架构门禁与装配收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-29）

- M2-5 第十一个子批，销 10 条（43 → 33）；全 18 步 exit=0（hits=33 / allowlist=33）、
  全库测试通过、`openspec validate --changes --strict` / `--specs` 通过，
  5 个 `.proto` 零改动。
- 本机 `python` 仅为 WindowsApps 占位别名，沿用上批的临时免安装 Python 3.13.1
  （系统临时目录、不落仓库）复现全 18 步与依赖 Python 的语义锁测试。

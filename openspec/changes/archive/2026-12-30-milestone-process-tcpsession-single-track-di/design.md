# Design

## Context

实测口径（2026-12-27）：`check_di_contract_coverage.py` 的 `collect_points()` 以
`@Provides` / `@BindsInstance` / Seed 字段 / `@Inject` 构造器四类 DI 构造点为锚点，
并在文件名含 `ASSEMBLY_FILE_MARKERS`（Bootstrap / Configuration / GraphEntry /
Factory / Module / Assembler / Wiring）的文件里额外提取手写 `new`；
`no_new_of_in_battle_layer()` 按**被构造类型**的契约族（含 extends 继承链）判定，
`NO_NEW_LAYER_CONTRACTS = {"InBattleController", "InBattleService", "InBattleDao"}`；
`check_all.py` 第 4 步以 `--enforce-no-new` 使其成为硬门禁。

三族实现类规模：`ProcessController` 9 / `ProcessService` 81 / `ProcessDao` 48 /
`ProcessPojo` 13；`TcpSessionController` 1 / `TcpSessionService` 1 / `TcpSessionDao` 4 /
`TcpSessionPojo` 2；合计 159 个非 pojo 上层实现类中 18 个带 `@Inject`。

## Goals / Non-Goals

**Goals**：两族 controller/service/dao 的构造点收敛到编译期图或具名 owner 承载者；
单轨判据扩展为纯全量硬门禁；零契约业务类补齐恰好一个作用域契约；全 17 步与全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改三族契约声明与包路径；
不把 pojo / 值对象 / JDK / 第三方类型的运行期创建纳入禁止面；
不改线程归属 16 条框架合法边界；不新增 Spring 容器注解。

## Decisions

### D1 装配期与运行期二分（M2-1 补充裁定：判据独立成脚本，SHALL NOT 改动第 4 步）

- **装配期 / 进程级单例语义**：SHALL 由 Dagger 图构造（`@Inject` 构造器或
  `@Provides @Singleton`），SHALL NOT 由 `new` 产生。
- **运行期动态实例**（每 TCP 连接会话、每战斗 actor、每模块独立 owner 通道）：
  SHALL 由具名承载者（dao / 图入口）按主键创建，
  以 `RUNTIME_OWNER_CREATION` 具名例外登记（有限集合，SHALL NOT 扩成可扩充豁免清单），
  与 `BattleInbox` / `ProcessGlobalInbox` 框架自身线程模型同源。

### D2 分批顺序（里程碑 → 子 change）

| 序 | 子 change | 内容 |
|---|---|---|
| M2-1 | `enforce-single-track-di-no-new` | 扩展 `NO_NEW_LAYER_CONTRACTS` + 具名例外 + 只减不增基线 + 语义锁 + 执行点 |
| M2-2 | `wire-common-di-single-track` | common 模块装配期 new 收敛到图 |
| M2-3 | `wire-central-scene-di-single-track` | central-server / scene-server 装配期 new |
| M2-3d | `wire-parameterized-di-single-track` | central 21 条 + scene 8 条有参 / 动态构造边，
需先论证 `@BindsInstance` 运行期值与 `RUNTIME_OWNER` 具名承载者形态 |
| M2-4 | `wire-minor-modules-di-single-track` | 其余 5 个模块装配期 new |
| M2-5 | `close-runtime-di-exceptions` | 运行期动态实例逐批收口到具名承载者并销项 |
| M2-6 | `finalize-single-track-di` | 基线清零、纯全量硬门禁、同步主 spec、归档本里程碑 |

每个子 change 独立跑第 4 步 `--enforce-no-new`、定向测试、单独本地 commit（不 push）。

### D3 Risks / Trade-offs

- Dagger 图构造要求无环、依赖可在图内解析；现有 `BattleAssembler` 已退场、
  `BattleGraphInitializer` 用后置 bind 解环，改造 SHALL 复用该先例，
  SHALL NOT 靠 setter 注入绕循环依赖。
- 装配期手写 `new` 收敛为 `@Provides` 会增加构造点数，
  `DiContractCoverageContractTest` 等语义锁计数 SHALL 同步。
- 静态词法检测保守，误报 SHALL 按规则补例外并同步脚本，SHALL NOT 放宽门禁。

## Architecture Principles Compliance

1. A2 / A4 / A5 / A10 满足（依赖方向、单一职责、基线只减不增、一文件一主体）。
2. 检查项一至二十三走查：不新增 Spring 注解、不新增业务单例、
   不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码。
3. 执行点：config.yaml、change-review.js 维度、四个 agent、
   `check_all.py` 第 4 步 `--enforce-no-new` 与新增源码语义锁。

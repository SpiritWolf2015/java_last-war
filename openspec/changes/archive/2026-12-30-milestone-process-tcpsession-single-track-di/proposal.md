# Proposal

## Why

用户实证追问：进程级与 TCP 会话级的 ctrl-service-dao 是否都走 DI 框架构造，
有没有像 InBattle 级别那样 `new` 出来不走 DI 的情况。

实证（2026-12-27）：**没有等价的单轨约束**。
`禁止手写 Java 原始进程级单例.md` 第 6 节只给 `InBattleController/Service/Dao`
定了 `@BattleScope` 编译期图构造、禁 `new`；`check_di_contract_coverage.py` 的
`NO_NEW_LAYER_CONTRACTS` 明确只含这三个契约，注释写着「值对象 / POJO / JDK 类型的
运行期创建不受约束」。其 283 个「DI 构造点」来自 4 类 DI 锚点 + **装配类文件里的
手写 `new`**（`ASSEMBLY_FILE_MARKERS`），即装配期显式 `new` 本身算合法构造点，
不等价于 Dagger `@Inject` / `@Provides`。

实测 159 个 `Process*` / `TcpSession*` 实现类中仅 **18 个**带 `@Inject`；
手写 `new` 构造点分布：

| 契约族 | 装配文件 new | 非装配文件 new |
|---|---|---|
| `ProcessController` | 5 / 1 文件 | 19 / 12 文件 |
| `ProcessService` | 64 / 21 文件 | 36 / 25 文件 |
| `ProcessDao` | 47 / 10 文件 | 26 / 24 文件 |
| `TcpSessionController` | 0 | 2 / 2 文件 |
| `TcpSessionService` | 0 | 1 / 1 文件 |
| `TcpSessionDao` | 0 | 3 / 3 文件 |

典型：`BattleService` 无 `@Inject`，由装配文件 `new`，构造器里还
`new AiHeroSelectTickSystem(this, unitConfig)`（该类连契约都没声明，DI 覆盖门禁也不认）；
本轮新建的 `SessionTable` / `SessionLifecycleService` 由 `VirtualThreadServerFramework` `new`，
`ClientSession` / `ServerSession` 由 dao 层 `new`。

## What Changes

- **新增单轨判据**（M2-1 D1 订正）：新增 `check_di_single_track.py` 与
  `check_all.py` 第 18 步，检出六类契约的手写 `new` 构造边并以只减不增基线逐批销项；
  既有第 4 步 `--enforce-no-new` 的 InBattle 纯全量硬门禁 SHALL 保持一字不改。
- **区分装配期与运行期**：进程级单例语义的类 SHALL 由编译期图构造
  （`@Inject` 构造器 / `@Provides @Singleton`）；每 TCP 会话 / 每战斗动态创建的实例
  SHALL 由具名 owner 承载者（dao / 图入口）按主键创建，并登记为**具名例外**
  （与 `BattleInbox` / `ProcessGlobalInbox` 框架自身线程模型同源），
  SHALL NOT 扩成可扩充豁免清单。
- **补齐声明**：`AiHeroSelectTickSystem` 一类零契约业务类 SHALL 按职责声明恰好一个
  作用域契约，纳入 DI 覆盖率门禁。
- **执行点**：`openspec/config.yaml`、`change-review.js` 维度、四个 agent、
  `.codebuddy/rules/禁止手写进程级单例.md`、`openspec/architecture-principles.md` 检查项。

## Capabilities

### Modified Capabilities

- `single-track-di-closure`：新增「三族 controller/service/dao SHALL 由编译期 DI 图构造」Requirement
  与 Scenario（本里程碑归档时同步主 spec）。

## Impact

- 代码：约 65 个装配 / 业务文件、Dagger `@Module` / `@Provides` 补充、
  `check_di_contract_coverage.py` 与基线、源码语义锁；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步构造点数会随图构造增加而变动，SHALL 同步语义锁计数；
  第 3 步 16 条、第 13 步 8 条、第 14 步 refs=155、第 15/16/17 步保持绿。
- 架构：触及 A2（依赖方向）、A4（单一职责）、A5（开闭）、A10（一文件一主体）。
- **BREAKING**：构造器签名与 `@Inject` / `@Provides` 关系变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁与装配收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- 里程碑完成：M2-1~M2-6 全部归档，M2-5 由 24 个子批把单轨基线 201 条逐批销至 0，
  末批 4 条归位 `@BattleScope` 编译期图；M2-6 删除基线文件并将第 18 步转为
  无基线、无销项分支的纯全量硬门禁。
- 最终实测口径：第 18 步 `hits=0 violations=0`，`RUNTIME_OWNER_CREATIONS` 22 条 /
  `NAMED_ASSEMBLY_FACTORIES` 4 条；第 14 步 refs=159（基线 45 条）、
  第 3 步 16 条 / 第 13 步 8 条；全 18 步 exit=0、全库测试 exit=0、
  `openspec validate --changes --strict` / `--specs` 通过（210 个 spec）。
  纲要正文里的 refs=155 为 2026-12-27 起批时口径，按「只增不改留档」不改写。
- 主 spec：`single-track-di-gate` 累计 S12~S40，`single-track-di-closure` 已创建；
  5 个 `.proto` 与只读外部源码零改动，全部提交留在本地未 push。

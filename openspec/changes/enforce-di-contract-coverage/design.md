# Design：以 DI 构造点为锚点的契约覆盖率门禁

## 实测真值（开工前全库盘点）

| 口径 | 数 | 说明 |
|---|---|---|
| 早期粗测（未剥注释、未限定构造器） | 并集 115 / 项目内 112 / 已合规 24 / 未合规 88 | 把 Javadoc 里的 `@Inject` 字样也算进构造点，高估 |
| **门禁正式口径**（剥注释 + `@Inject` 构造器限定） | **points 87 / compliant 17 / exempt 11 / violating 59** | `check_di_contract_coverage.py --report` 输出，作为本 change 真值 |
| 四类构造点 | `@Provides` 42 / Seed 字段 37 / `@BindsInstance` 6 / `@Inject` 类 65（去重后 87） | 13 个 Module、6 个 Seed、65 个含 `@Inject` 的文件 |
| 外部 / 生成 / 集合豁免 | 3 | 无项目内源文件 |
| 存量 allowlist | 59 条 | `--generate-allowlist` 生成，逐条注明类型与理由 |

存量未合规 59 个里，典型三类：业务状态中心（`BattleManager` / `MatchmakingService` / `AuthService`）、
进程级配置表（9 个 `*ConfigManager`）、战斗内 handler（`Ask*MessageHandler` 等）。
按用户裁定「装配类+第三方+接口豁免」后，Seed / Module / Configuration / 接口 / 外部类自动豁免 11 个，
其余 59 个登记 allowlist，本轮 SHALL NOT 一次性补齐。

## 决策

**D1 · 锚点选 DI 构造点，不选「全库类」**。全库扫每个类判断「该不该实现契约」无法判定
（工具类 / 枚举 / 值对象 / 生成类混杂）；DI 构造点是图上真实存在的业务对象集合，判据清晰。
静态解析四类来源，SHALL NOT 依赖运行时反射（编译期 Dagger 在 Class 上不留标记）。

**D2 · 豁免按类别，不逐个人工登记**。装配类（图构造点而非业务对象，
对齐 `禁止手写进程级单例.md` §5）、纯接口、无项目内源文件的 JDK / 第三方 / 集合 /
protobuf 生成类自动豁免；`enum` / `record` 不豁免（`DeploymentMode implements ProcessPojo`
已是先例）。用户裁定第 3 项「装配类+第三方+接口豁免」据此落地。

**D3 · 作用域匹配**。构造点来源为 `*SingletonModule` / Seed / `@BindsInstance` 或路径不含
`/battle/` → `process`；路径含 `/battle/` → `battle`。实现契约的家族 SHALL 恰好等于
构造点作用域，否则报 `scope-mismatch`。三套契约互斥与依赖单向仍由既有
`*LayerContractTest` 校验，本门禁补的是「有没有声明」与「声明得对不对」。

**D4 · 增量 ratchet + 存量 allowlist + STALE 销项**（用户裁定第 2 项）。
与 spotless 的 `ratchetFrom=origin/main` 同构：`git diff --name-only origin/main -- '*.java'`
取变更文件集；相对基线无变更的文件里，存量未合规构造点由 allowlist 放行；
**一旦文件被改动，其中未合规构造点一律阻断**，不给「改到这个文件却靠 allowlist 蒙混」留后门。
allowlist 条目若不再对应任一未合规构造点 SHALL 报 `STALE` 并失败，逼逐批收缩。

**D5 · allowlist 随 `--root` 定位**。`root/scripts/ci/di_contract_allowlist.txt`，
而非脚本同目录。首次实现时迷你仓库复用了真实仓库的 59 条导致全部误判 STALE
（`DiContractCoverageContractTest` S5 真红捕获），改为随 root 后修复。

**D6 · 接入 `check_all.py` 第 4/9 步**。放在 `check_battle_no_lock.py` 之后，
与静态源码扫描类门禁同组；8 步扩为 9 步，全部标签同步改编号。

**D7 · 契约测试 + 真红**。`DiContractCoverageContractTest` S1-S6 静态锁定接入与判据，
并在 `@TempDir` 迷你仓库真实执行脚本验证「未声明被拦 / 声明放行 / 作用域错配被拦」；
另在真实仓库做 R1（STALE）、R2（CHANGED ratchet）、R3（恢复全绿）三项备份-破坏-恢复验证。

**D8 · 关闭时序实证后降级并发容器**。`CentralRuntimeBootstrap.close()` 顺序为
`shutdownGraph()`（停全局 actor + `awaitTermination`）→ `connector.shutdown()` →
`asyncPersistenceManager.stop()` → **`battleManager.destroy()`**，actor 线程退出后主流程
才遍历 `battleMap`；唯一周期写入方 `BattleCleanupTask` 经
`CentralProcessGraphEntry.registerPeriodicTask` 在全局 actor 单线程；
`createRoom` / `createBattleRoom` 生产调用点零命中。因此 4 个 `ConcurrentHashMap` →
`HashMap`、`AtomicLong roomIdGenerator` → `long` 自增安全。

**D9 · 取消「CS handler 收口」批次（用户 2026-11-26 裁定）**。开工前实证发现
`MatchmakingService` / `FinishBattleHandler` / `CreateBattleResponseHandler` /
`BattleReconciliationService` 的 `battleManager` 字段全库零注入点，各自靠
`!= null` / `== null` 空保护短路；运行日志 `BATTLE_FLOW` / `BATTLE_FINISH` /
`CreateBattleResponse` / `Async state timeout` / `Cleaning up expired battle`
全部 0 命中，`BattleManager destroyed` 有命中。即：并发容器「不必要」成立，但原因是
**相关流程从未生效**而非「已收口」。收口不再是去并发容器的必要前提；若顺带补注入会
一次性激活从未真机跑过的建战 / 结算 / 回滚路径，属重大行为变更，SHALL NOT 夹带在
本 change。按 `移植文档沉淀规则.md` 规则 5，缺口以独立活动 change
`wire-central-battlemanager-dependencies` 登记，本 change 不改这四个类的注入路径。

**D10 · 同步规则文档的执行点描述**。按「文档类约束必须有强制执行点」的要求，
在 `BattleSession拆分开发规则.md` §4.2 补「覆盖率」为第五项校验并登记新脚本；
在 `禁止手写进程级单例.md` 补执行点段落，说明图构造对象由
`check_di_contract_coverage.py` 判定。改前 SHALL 实测各 md 行尾并保持原行尾。

## Risks

- **正则静态解析不是完整 Java 解析器**：跨行折行的 `@Provides` 签名、深层嵌套泛型可能漏报。
  缓解：与 `check_hotswap_shape.py` 同属保守检测，门禁输出 `points=` 可被复核；漏报会导致
  allowlist 少登记而非误阻断，新写代码若形态规整仍会被拦。
- **ratchet 依赖 `origin/main` 可达**：CI 需 `fetch-depth: 0`（已由 spotless 前置保证）；
  `git diff` 失败时退回空集，退化为「全量扫描 + allowlist」，仍不会漏掉新增构造点。
- **降级并发容器依赖关闭时序**：若后续 change 给 `BattleManager` 接上注入、
  重新引入连接虚拟线程写入，SHALL 先按 command 通道收口，SHALL NOT 直接恢复并发容器
  （对齐 `战斗内线程安全与零额外加锁规则.md` §10.4 精神）。此约束写入后续 change。

## Migration Plan

1. 门禁 + allowlist 先落地（新代码即合规，存量 59 条登记）；
2. `BattleManager` 补契约 + 降级，allowlist 销项 1 条（59 → 58）；
3. 其余 58 条按模块分批补齐契约、逐条销项，每批单独本地 commit；
4. 全部销项后把门禁从「ratchet + allowlist」切为全量硬阻断（参考
   `hotswap_shape_allowlist.txt` 209 → 0 的先例）；
5. 独立的 `wire-central-battlemanager-dependencies` change 负责接线与真机联调，
   与本 change 解耦。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单 1-18 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP 单一职责 | 满足。门禁脚本只做 DI 构造点解析与判据，`check_all.py` 只做步骤编排，`BattleManager` 只改契约声明与集合类型。 |
| 2 | OCP 开闭原则 | 满足。新增门禁以独立脚本接入，未改既有 8 步的判据；新增 capability 不改主 spec。 |
| 3 | LSP 里氏替换 | 不适用。无继承体系新增；`ProcessService` 是空标记接口。 |
| 4 | DIP 依赖倒置 | 满足。`BattleManager` 依赖空标记契约而非具体层实现；门禁依赖源码形态而非运行时容器。 |
| 5 | ISP 接口隔离 | 满足。`BattleManager` 恰好实现一个空标记契约；三套契约互不继承、零方法。 |
| 6 | LoD 迪米特法则 | 满足。门禁只读取源码文本与 git diff，不深入 Dagger 生成物；`BattleManager` 对外方法签名零改动。 |
| 7 | CARP 组合复用 | 满足。无继承复用；`RunnableCommand` / `ActorCommandSink` 既有收口件本轮不改动。 |
| 8 | A1 BattleSession 边界 | 不涉及。零战斗逻辑改动，未触碰 `BattleSession`。 |
| 9 | A2 单例 / 无 Spring | 满足。`BattleManager` 仍由 Dagger 图 `@Singleton` 提供，未引入 `getInstance()` / 容器反查 / Spring 注解。 |
| 10 | A3 虚拟线程 | 不涉及。未起任何线程；降级依据的是既有全局 actor 单线程模型。 |
| 11 | A4 无静默降级 | 满足。未合规构造点显式失败；`git diff` 失败仅退回更严的全量扫描；本 change 不激活未验证流程、不补注入。 |
| 12 | A5 路由唯一归属 | 不涉及。未触碰消息路由与连接注册表。 |
| 13 | A6 完整移植 / 无死代码 | 不涉及 C++ 语义（纯工程化）；`createRoom` / `createBattleRoom` 零生产调用点仅作为降级依据记录在案，不在本轮删除。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。未改 proto / 序列化 / msgpack。 |
| 16 | A9 外部源码只读 | 满足。本轮未对 `cpp_lastwar` / `unity_lastwar` 做任何写操作。 |
| 17 | A10 一文件一主体 / 禁 lambda 等 | 满足。`DiContractCoverageContractTest.java` 恰好一个顶层类型（内层 `RunResult` 为测试辅助，测试代码按规范豁免形态门禁），无 lambda / 方法引用 / enum-switch；新增门禁脚本为 Python，不受 Java 形态约束。 |
| 18 | A10 P1/P5/P6 结构变更 | 已标注。`BattleManager` 新增 `implements`（P6 类层次变更）与字段类型变更（P1）；本 change 按停服更新发布，SHALL NOT 走热更 patch；`check_hotswap_structural_diff.py` 默认 report 模式只报告不阻断。 |

三套四层契约：`BattleManager` → `ProcessService`（进程级 service）；恰好一个契约、
不混用 `InBattle*` / `TcpSession*`、依赖沿 controller → service → dao → pojo 单向；
由 `CentralServerLayerContractTest` 与新门禁双重覆盖。

## 无 C++ 语义变更声明

本 change 为纯工程化门禁与契约治理，不涉及 C++ 语义移植，按
`移植文档沉淀规则.md` 第 4 节「SHALL 在归档说明里注明无 C++ 语义变更，
不同步对应服务器知识库」执行。

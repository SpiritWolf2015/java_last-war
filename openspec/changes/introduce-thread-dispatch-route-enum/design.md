# Design

## Context

现状实测（见 proposal.md - Why）：投递入口 6 种异构形态；`check_cross_thread_dispatch.py:32` 的 `DISPATCH_NAMES` 只认 4 个方法名；8 条 `cross_thread_dispatch_allowlist.txt` 的第 4 字段是自然语言线程归属说明；49 个 `*Command` 类分布在 scene 23 / central 18 / balance 5 / login 1 / common 2；`@MessageHandler` 82 处 import，`MessageHandlerManager.java:97` 已有注解值桥接先例。

项目已有的可复用骨架：三套作用域契约族（`common/layer/process`、`common/layer/tcpsession`、`battle/layer`）与 `check_thread_ownership_no_lock.py:67` 的 `scope_of()`；`MessagePeer` 枚举 + `MessageHandler(peer=...)` 的「按发送方分表 + 冲突检测」；`MessageHandlerManager.checkNoConflict` 的 `(namespace, msgId)` 唯一归属；`MessageHandlerScanner` / `MessageDeserializerScanner` 的注解扫描注入；`check_all.py` 第 13 步的只减不增投递基线。

本 change 是跨 8 模块的新架构模式，属于「Cross-cutting change / new architectural pattern」，故需 design。

### 改造前实测基线（任务 0.1 复核，2026-12-26，HEAD `917a31c0`）

- `check_cross_thread_dispatch.py`：`DISPATCH_NAMES` = `submitCommand` / `offerCommand` / `executeInBattle` / `executeInProgressBattle`；`ORIGINS` = `cross-thread` / `framework` / `in-battle`；`MAX_KNOWN_IN_BATTLE_ENTRIES = 0`；`--self-test` 10 个用例全 OK。
- `cross_thread_dispatch_allowlist.txt`：8 条登记，`scanned=10`（8 文件 / 10 个调用点），`violations=0`；第 4 字段 `<线程归属说明>` 现为自然语言，是本 change 要替换成枚举值的字段。
- 49 个 `*Command.java` 按模块：scene-server 23 / central-server 18 / balance-server 5 / common 2 / login-server 1。
- 6 种投递形态实测命中数：`commandSink.accept(new` 29、`commandSink.submit(` 8、`globalActor.submit(` 11、`session.offerCommand(` 5、`threadContext.offerCommand(` 3、纯异步 `executor.submit(` 1（词法计数含声明行与注释外的全部出现，非调用点精确数）。
- 第 3 步线程归属基线 32 条；第 4 步 DI 覆盖 `points=283 compliant=239 exempt=44 allowlisted=0`；第 14 步 `refs=155 targets=54 allowlist=46`；第 5 步 `--self-test` 七类真红全 OK。以上为改造前基线值，本 change 全程 SHALL 保持不变。

### 任务 0.2 / 0.3 复核结论

- `MessageHandlerManager.resolvePeer()`（`MessageHandlerManager.java:97`）确为「注解优先、接口回退」桥接先例，注释明确记录了「注解只是元数据、不桥接就全落默认值」的历史坑；`checkNoConflict()`（`:114`）按 `(peer, msgId)` 两级索引做 fail-fast，同一 handler 重复注册幂等。
- `@MessageHandler` 的 `import` 实测 82 处有效（src/main 75 + src/test 7）；全库 `.java` 命中 84 是因为 `.git/c5_backup/` 下另有 2 份非源码备份，与 design 的 82 处口径一致。
- `MessagePeer`（`common/annotation/MessagePeer.java`）是网络对端枚举（GC/GS/CS/SS/BS/LS），与本次的「作用域对」方向枚举语义完全不同，SHALL NOT 合并或混用；方向枚举落在 `common/actor/` 而非 `common/annotation/`。
- `check_thread_ownership_no_lock.py:89` 的 `scope_of()` 三作用域判定：scene-server 命中 `BATTLE_PKGS` 为 battle、否则 process；common 命中 `SESSION_MARKERS` 为 tcpsession、否则 process；其余模块恒 process。方向枚举的 `from` 作用域 SHALL 与此口径交叉校验。
- `check_hotswap_shape.py --self-test` 七类真红全 OK（含 `LAMBDA_STILL_H2` 与各类 switch 真红）；`check_hotswap_structural_diff.py` 的 `P1`（方法/字段增删、签名修改）、`P5`（枚举常量增删）、`P6`（extends/implements 变更）由 `--patch-mode` 阻断，默认报告。本 change 新增枚举（P5）、注解元素（P1）、投递重载（P1）确认属结构变更，发布走停服更新、不作 hotfix patch。

## Goals / Non-Goals

**Goals**：投递方向可判定且与 `scope_of()` 共用一套作用域口径；方向在投递点声明、命令类零改动；handler 注解桥接而非仅挂载元数据；第 13 步判据从「按文件」升级为「按 (route, 文件)」且不新增基线条目；结论挂到既有执行点；`check_all.py` 全 14 步与全库测试保持绿。

**Non-Goals**：不改消息 ID、协议线格式、5 个 `.proto` 与 C++ 对齐结论；不改 32 条线程归属基线与 16 条框架合法边界的分类；不启动 common 9 / robot-client 7 的框架线程收敛改写；不引入 Spring 容器注解或容器反查；不新增 actor 池 / per-battle actor；不把方向枚举与 `MessagePeer` 合并。

## Decisions

### D1 枚举按「作用域对」命名，落 `common/actor/`

新增 `common/actor/ThreadDispatchRoute.java`（单文件单主体枚举）：`NETTY_TO_TCP_SESSION` / `TCP_SESSION_TO_PROCESS` / `PROCESS_TO_BATTLE` / `BATTLE_TO_PROCESS` / `PROCESS_TO_IO`。取值对应 `scope_of()` 的 process / tcpsession / battle 三作用域契约族，SHALL NOT 写具体线程名（Netty event loop、每连接虚拟线程、全局 actor、battle actor 是实现细节）。枚举是编译期常量元数据、非 DI 构造对象、不进四层契约族（与 `common/annotation/MessagePeer.java` 同形态），落在 `common/actor/` 与 `ProcessGlobalCommand` / `ProcessGlobalInbox` 同包，属进程级框架骨架而非战斗内 `model/world/system/service/facade` 目录，故 4.1 的战斗内落点规则不适用；4.2 的"实现类恰好声明一套契约"对非 DI 构造的枚举不触发。

### D2 方向由投递点声明，命令类零改动

不向 49 个 `*Command` 构造器加参数。采用统一投递 API：在各模块的命令通道窄接口与上下文上增加 `submit(ThreadDispatchRoute route, ProcessGlobalCommand command)` / `offerCommand(ThreadDispatchRoute route, BattleCommand command)` 重载，方向与「谁在投递」绑定，CI 可用投递点文件的包路径经 `scope_of()` 反推 `from` 做交叉校验。

新增文件（均单文件单主体、落在既有骨架包内）：
- `common/actor/ThreadDispatchRoute.java`（枚举，D1）
- `common/actor/ThreadRouteValidator.java`（进程级校验器，`ProcessService`，按 `scope_of()` 等价口径校验 `from`；不持有运行态）
- `scene-server/.../process/GlobalActorCommandSink.java`、`central-server/.../bootstrap/ActorCommandSink.java`、`balance-server/.../global/GlobalActorCommandSink.java`、`scene-server/.../battle/manager/BattleThreadContext.java` 为**修改**既有文件，不新建。

`ProcessGlobalCommand` / `BattleCommand` 接口与全部命令实现类 SHALL 零改动，避免 P1 结构变更扩散到 49 个类。

### D3 handler 侧注解桥接复用 `resolvePeer()` 先例

`@MessageHandler` 增加带默认值的 `dispatch()` 元素（默认 `TCP_SESSION_TO_PROCESS`，与 `peer()` 默认 GS 同思路）；`SimpleMessageHandler` 增加 `default ThreadDispatchRoute getDispatchRoute()`；`MessageHandlerManager` 新增 `resolveDispatch()` 桥接（注解优先、接口回退），并在 `checkNoConflict` 的键里纳入方向，使 `(方向, 命名空间, msgId)` 判唯一归属、歧义报错不误投。SHALL NOT 出现「注解声明了但注册表仍走默认值」的脱节——`MessageHandlerManager.java:97` 的注释已记录这个历史坑。改 `@MessageHandler` 注解属结构变更，但带默认值不破坏 82 处存量 import，逐批补显式值即可。

### D4 第 13 步判据升级，白名单条数不变

`check_cross_thread_dispatch.py` 新增 `ROUTE_UNDECLARED`（投递点未声明方向）、`ROUTE_MISMATCH`（`scope_of()` 与 `route.from()` 不符）、`ROUTE_DUPLICATE`（同一方向+命令类型多个投递点）三类判据，保留 `UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `STALE` / `MAX_KNOWN_IN_BATTLE_ENTRIES=0`；`--self-test` 补具名真红。`cross_thread_dispatch_allowlist.txt` 的 `<线程归属说明>` 字段换成枚举值（8 条不变、`<calls>` 不变、`<origin>` 不变）。判据仍为词法扫描（非完整 Java 解析器），SHALL 在脚本注释里写明保守性。

### D5 遵守 H2/H3：分派不用 switch、不用 lambda 表

方向分派 SHALL 用 `if-else` 或具名顶层策略类（各自独立 `.java` 文件），SHALL NOT 用 `switch` 语法（含箭头 switch）、SHALL NOT 用 `EnumMap<ThreadDispatchRoute, Consumer<...>>` 配 lambda / 方法引用做分派表。这是 `JVM热更友好编码规范.md` §3.1 的硬门禁（`check_hotswap_shape.py`，`check_all.py` 第 5 步），也是本设计最易踩的坑。新增文件 SHALL 一文件一主体、无嵌套类型/匿名类。

### D6 执行点注入与分批顺序

新契约 SHALL 挂到 `openspec/config.yaml` 的 context / design / tasks rules、`.codebuddy/workflows/change-review.js` 的 `cross-thread-dispatch` 维度、四个 agent 检查表、`check_all.py` 第 13 步、`.codebuddy/rules/线程归属与零额外加锁规则.md` §7 与新增源码语义锁 `ThreadDispatchRouteContractTest`。分批见 tasks.md：common 骨架 → 判据与自测 → 投递点按模块分批标方向 → handler 注解桥接 → 语义锁/真红 → 同步 spec 归档。每批独立跑 `check_all.py` 与定向测试、单独本地 commit（不 push）。

### D7 Risks / Trade-offs

- **投递 API 签名变化属 P1**：统一重载会让 6 种形态的调用点分批迁移，期间新旧重载并存；SHALL 保留旧重载到全部迁移完成再删除，避免一次性巨量 diff，且本次发布 SHALL 走停服更新、不作 hotfix patch。
- **词法扫描的保守性**：`ROUTE_MISMATCH` 依赖 `scope_of()` 的包路径判定，跨模块同包或重构移包时可能误报；SHALL 在 design 与脚本注释中承认该口径，误报时按规则补例外并同步脚本，SHALL NOT 直接放宽门禁。
- **枚举值增删属 P5**：新增方向（如未来 `PROCESS_TO_IO` 细分）走停服更新。
- **不与既有基线混淆**：方向枚举只描述命令投递，SHALL NOT 被用来替代 32 条线程归属基线的框架合法边界分类，也不改变 `MessagePeer` 的网络对端语义。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查项 1-19 逐条核对：

1. **SRP**：枚举只表达作用域对；`ThreadRouteValidator` 只做方向一致性校验；判据脚本只管投递入口，互不混职责。
2. **OCP**：新增方向通过枚举取值 + 判据表扩展实现，不修改既有命令类与 handler 业务方法；旧投递重载在迁移期保留。
3. **LSP**：不改命令接口继承链（`ProcessGlobalCommand` / `BattleCommand` 零改动），子类替换性不变。
4. **DIP**：投递点依赖 `GlobalActorCommandSink` / `ActorCommandSink` 等窄接口与枚举，不依赖具体 actor 运行时实现。
5. **ISP**：窄接口只加一个 `submit(route, command)` 重载，`@FunctionalInterface` 的 `ProcessGlobalCommand.execute()` 保持单一抽象方法。
6. **LoD**：方向元数据由注册表桥接后参与判定，SHALL NOT 让业务 service 直接读 handler 注解。
7. **CARP**：方向是值元数据，用组合（注解/参数）而非继承；不新增类层次。
8. **A1**：`BattleSession` 不参与本 change；方向声明落在投递点，不把线程门禁模板复制进业务类。
9. **A2**：不新增 `static INSTANCE` / `getInstance()` / 容器反查 / Spring 容器注解；新增类不由手写装配器构造（枚举非 DI 对象，`ThreadRouteValidator` 由图注入且声明 `ProcessService` 恰好一个契约）；配置仍只在构造期从 XML 读取。
10. **A3**：不起新虚拟线程，`VirtualExecutors` 使用面零变化。
11. **A4**：不加静态兜底或静默降级；队列满仍显式失败（`ProcessGlobalInbox.offer`）。
12. **A5**：`(方向, 命名空间, msgId)` 唯一归属、歧义报错不误投，与既有 `(namespace, msgId)` 判据同构，SHALL NOT 用首个认领者责任链。
13. **A6**：不移植 C++ 逻辑、不引用 `cpp_lastwar` 源码行号，无死代码照抄。
14. **A7**：不触碰 battle 内 ID 语义。
15. **A8**：不改线格式、不混用两种线格式、不动 msgpack 版本。
16. **A9**：只写 `java_last-war`，`cpp_lastwar` / `unity_lastwar` 只读。
17. **A10**：新增文件一文件一主体，无嵌套类型 / 匿名类 / lambda / 方法引用 / 任何 `switch` 语法（D5）。
18. **A10 / P1/P5/P6**：统一投递 API 增重载、注解加元素、枚举新增均属结构变更；`check_hotswap_structural_diff.py` 在 `HOTSWAP_PATCH_MODE=1` 下 SHALL 阻断，本次发布走停服更新。
19. **A10 / 4.1.2**：新增类不在声明契约的类里混排 `static final` 基本类型常量（枚举常量本身是枚举定义，不属 J1 判据的字符串/基本类型常量；如需常量落 `XxxConsts`）；类名后缀与层次一致（`ThreadRouteValidator` 无受控后缀、`*Test` 在 src/test）；无 `transient`；不触 J6/J7/J8/J9（无实体 setter、无业务 Utils、不持有 `BattleSession`）。
20. **A10 / 规模规范**：新增文件均为小类/枚举，远低于 2000 / 200 有效行。
21. **A10 / 4.1.3**：枚举不可变且无裸数组/无写入方法，作为跨契约族引用目标天然发布后只读；不新增跨族依赖计数（`refs=155`），不通过新增基线/加锁/换并发容器放行。

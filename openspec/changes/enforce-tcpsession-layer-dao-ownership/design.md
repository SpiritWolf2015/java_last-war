# Design

## Context

实测口径（2026-12-26）：按 `implements` 直接声明统计，8 个模块共 **4 个** TcpSession* 实现类：

| 层 | 数量 | 形态 |
|---|---|---|
| `TcpSessionController` | 1 | `common/handler/VirtualThreadServerFramework` |
| `TcpSessionService` | 0 | 缺失 |
| `TcpSessionDao` | 3 | `ServerSession` / `ClientSession` / `VirtualThreadPerClientHandler` |
| `TcpSessionPojo` | 0 | 缺失 |

- `VirtualThreadServerFramework`（339 行）持有 `serverSessions`（`Map<Long, ServerSession>`）、
  `activeConnections`（`Map<Long, ChannelHandlerContext>`）、`long sessionIdGenerator`；
  在 `startSessionInOwnerThread` 里 `new ServerSession(...)` + `session.start()`，
  在 `stopSessionInOwnerThread` / `stopAllSessionsInOwnerThread` / `shutdownInOwnerThread` 里
  `session.stop()`，在 `submitMessageInOwnerThread` 里 `session.submitMessage(...)`，
  共 **controller → dao 运行期调用**。同时它 `implements ServerFrameworkStateSink`，
  10 个 `*Command.execute()` 直接调它的 `xxxInOwnerThread()`。
- `MessageContext`（消息 ID + 字节 + 时间戳，3 个手写 getter）全库只被
  `ServerSession` / `ClientSession`（均为 dao）`new` 与读取，是天然 pojo。
- 既有判据：`CommonLayerContractTest.dependenciesAreOneWay` 按 `RANK` 只检查
  **字段 / 构造参数 / 方法签名**的类型级单向；`check_process_layer_access.py`
  只认 `Process*`；`check_layer_hygiene.py` 的 J6/J7 只认 `InBattleEntity`；
  `BattleLayerContractTest` 的单向与贫血判据只认 `InBattle*`。
- 关键门禁约束：
  - `check_thread_ownership_no_lock.py` 的 `scope_of()` 对 common 判 tcpsession 靠
    `SESSION_MARKERS`（`/tcpsession/`、`ServerSession.java`、`ClientSession.java`、
    `VirtualThreadPerClientHandler`、`/session/`）。新类 SHALL 落在
    `common/handler/session/` 包，避免新增契约作用域错位（规则 7 SHALL NOT 扩基线）。
  - `VirtualThreadServerFramework.java` 在契约作用域基线带 `adapter` 标记，
    本轮改动属「调用方适配期」适配性改动，由 `CS_ADAPTER_CHANGED_GREEN` 放行。
  - `check_cross_thread_dispatch.py` 的 `CALL_RE` 只统计 `DISPATCH_NAMES`（offerCommand /
    submitCommand 等），framework 的 `stateChannel.submit(...)` 不在该统计面；
    本轮 10 处 `ThreadDispatchRoute.TCP_SESSION_TO_PROCESS` 标记不变，仅把命令构造参数
    由 `this` 换成 service。
  - `check_cross_scope_dependency.py` 只检**跨族**字段 / 构造参数引用；
    新增 controller→service→dao→pojo 依赖全部同族，`refs=155` 不变。
  - `check_di_contract_coverage.py` 的 `BUSINESS_SUFFIXES` 含 `Service` / `Table`，
    新类 SHALL 恰好声明一个 `TcpSession*` 契约。

## Goals / Non-Goals

**Goals**：补齐 service / pojo 两层；dao 完全拥有 pojo 所有权；service 只经 dao 的
语句式增删改查入口访问状态；调用级 ctrl → service → dao → pojo 单向；
纯全量硬门禁与全 16 步、全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改 `Process*` / `InBattle*` 族；
不改 `ProcessGlobalActorRuntime` / `ProcessGlobalInbox` 命令通道骨架；
不改线程归属 16 条框架合法边界；不新增 `ThreadDispatchRoute` 枚举值；
不把 `MessageContext` 之外的既有值对象强行声明 pojo。

## Decisions

### D1 新建 session 包，service 承接 `ServerFrameworkStateSink`

`VirtualThreadServerFramework` 收敛为纯 `TcpSessionController`：只保留 10 个
`stateChannel.submit(...)` 命令投递、装配 / 注册 / 服务器类型 facade，
删除 `serverSessions` / `activeConnections` / `sessionIdGenerator` 与
`implements ServerFrameworkStateSink`。新建 `SessionLifecycleService`
（`TcpSessionService`，`implements ServerFrameworkStateSink`）承接 10 个命令的
`xxxInOwnerThread()` 主体；命令类构造参数类型不变，`framework` 里的
`new XxxCommand(this, ...)` 统一改传 service。这样命令通道仍是唯一 owner，
且命令执行落点是 service 而非 controller，天然形成 controller → service 单向。

### D2 dao 完全拥有 pojo 所有权

新建 `SessionTable`（`TcpSessionDao`）：唯一持有会话表 / 连接表 / ID 序列，
唯一 `new SessionRecord`（pojo）与 `new ServerSession`（dao 同层构造）。
`SessionMessage`（原 `MessageContext` 迁入 `/session/` 包并声明 `TcpSessionPojo`）
仍由 `ServerSession` / `ClientSession`（dao）`new` 与读取。
controller / service 源码 SHALL NOT 出现 `new <PojoType>(`、pojo 类型字段、
或对 pojo 类型接收者的任何方法调用；dao 的方法签名 SHALL NOT 返回 pojo 类型给上层
（需要状态时返回基本类型 / 不可变快照），避免所有权经返回值外泄。

### D3 类 DB 语句式增删改查入口

`SessionTable` 提供按主键定位的具名入口，形态对齐 SQL 语句：

| 语句 | 入口 |
|---|---|
| INSERT | `insertSession(ChannelHandlerContext)`、`insertConnection(long, ChannelHandlerContext)` |
| UPDATE | `updateConnection(long, ChannelHandlerContext)`、`updateMessage(long, int, byte[])` |
| DELETE | `deleteSession(long)`、`deleteConnection(long)`、`deleteAll()` |
| SELECT | `querySessionActive(long)`、`querySessionCount()`、`queryConnectionCount()`、`queryConnection(long)`、`queryConnections()`、`queryAllSessionIds()` |

`SessionLifecycleService` 的每个 `xxxInOwnerThread()` 只做 1~2 行委托到这些入口；
dao 方法签名 SHALL NOT 出现 `Consumer` / `Function` / `Supplier` / `Runnable` /
`BiConsumer` 等函数式参数（A10 / J7 同源）。

### D4 判据（T1~T4，按 `implements` 识别 TcpSession* 四层）

- **T1 调用级单向**：同族目标按 rank 判定——controller 运行期调用 dao / pojo 业务方法、
  service 调用 controller、dao 调用 service / controller 均违规；
  装配期构造 / 注入按 `ASSEMBLY_CALLS` 排除（与 D1 of Process* 轮同源）；
  跨族引用交给第 14 步 / 规则 7，本判据 SHALL NOT 重复判定。
- **T2 pojo 所有权**：controller / service 源码 SHALL NOT `new` pojo 类型、
  SHALL NOT 声明 pojo 类型字段、SHALL NOT 对 pojo 类型接收者调用任何方法；
  dao SHALL 是唯一创建 / 持有 / 读取 pojo 的层。
- **T3 pojo 贫血**：`TcpSessionPojo` 实现类 SHALL 用 Lombok 生成访问器，
  源码只保留字段、构造器与注解，SHALL NOT 声明手写方法。
- **T4 语句式入口**：dao 层 SHALL 至少各有 1 个 `insert*` / `update*` / `delete*` /
  `query*` 具名方法，且方法签名 SHALL NOT 带函数式接口参数。
- 存量由 `tcpsession_layer_access_allowlist.txt` 以只减不增方式登记
  （`<rel_key>|<judge>|<calls>|<reason>`）；销项至零后 SHALL 删除基线文件，
  转纯全量硬门禁（无基线读取 / 无销项分支），由语义锁与 `--self-test` 锁定形态。

### D5 分批顺序

门禁与语义锁先行 → 基线登记存量 → 新建 `handler/session/` 分层并搬迁状态 →
`MessageContext` 迁包 / 贫血 → 销项至零转纯全量硬门禁 → 回归与归档。
每批独立跑第 16 步门禁、定向测试、单独本地 commit（不 push）。

### D6 Risks / Trade-offs

- 词法静态检测是保守的（非完整 Java 解析器），误报 SHALL 按规则补例外并同步脚本，
  SHALL NOT 放宽门禁。
- `ServerFrameworkStateSink` 实现者由 controller 变 service，10 个命令类零改动；
  `VirtualThreadNettyServer` / `NettyRobotClient` 等调用方仍只依赖 framework 的
  对外 facade 签名，签名 SHALL 保持不变。
- pojo 手写方法删除与接口实现关系变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 不是「全库已零锁」：线程归属 16 条框架合法边界仍按规则 5 保留。

## Architecture Principles Compliance

1. A1 线程边界：不动 owner 命令通道与线程归属，不适用。
2. A2 依赖方向 / DIP：T1 强制调用级单向，满足。
3. A3 异步统一走 VirtualExecutors：本轮不改异步，不适用。
4. A4 单一职责：controller 只投递、service 只编排、dao 独占状态，满足。
5. A5 开闭：基线只减不增逐批销项，不改既有门禁形态，满足。
6. A6 不引入 Java 自造兜底：T4 禁函数式参数，满足。
7. A7 唯一归属：按 `implements` 契约族判定，不适用路由。
8. A8 值对象不可变：pojo 贫血 + dao 内部构造，满足。
9. A9 不照抄死代码：搬迁时删除零调用点状态，满足。
10. A10 一文件一主体、禁 lambda / 匿名类 / switch：新脚本为 Python，
    Java 侧改造 SHALL 遵守，T4 额外禁函数式参数，满足。
11. 检查项一至二十二按 `openspec/architecture-principles.md` 走查：
    本轮不新增 Spring 注解、不新增业务单例、不改 BattleSession、
    不改消息 ID / 线格式、不动只读外部源码。
12. 执行点：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、
    `check_all.py` 第 16 步与新增源码语义锁，满足「规范必须有强制执行点」。

# Proposal

## Why

进程级（`Process*`）已由 change `enforce-process-layer-crud-access` 补齐调用级单向、
pojo 状态变更收口与类 DB 具名增删改查入口（`check_process_layer_access.py`，
`check_all.py` 第 15 步纯全量硬门禁）。TCP 会话级（`TcpSession*`）目前只有
`CommonLayerContractTest` / 各模块 `*LayerContractTest` 的**类型级**单向
（字段 / 构造参数 / 方法签名按 `rankOf()` 判定）与三族通用的 J1~J4 / J10，
且四层实际上并不完整。

实测（2026-12-26）：`TcpSessionController` 1（`VirtualThreadServerFramework`）、
`TcpSessionService` **0**、`TcpSessionDao` 3（`ServerSession` / `ClientSession` /
`VirtualThreadPerClientHandler`）、`TcpSessionPojo` **0**。
`VirtualThreadServerFramework` 作为 controller 直接持有 `serverSessions`
（`Map<Long, ServerSession>` dao 类型）/ `activeConnections` / `sessionIdGenerator`，
并在 owner 线程内 `new ServerSession(...)` + `start()` / `stop()` /
`submitMessage(...)`——controller 越层调用 dao 业务方法，会话状态不在 dao 手里，
访问模式也不是按主键的语句式增删改查。`MessageContext`（消息 ID + 字节 + 时间戳，
3 个手写 getter）只被 2 个 dao `new` 与读取，是天然的 pojo，却未声明任何契约。

10 个 `*Command` 以 `ServerFrameworkStateSink` 为窄接口，把 Netty 连接 / 入站 I/O /
关闭线程的写收口到 `vt-server-framework-state-` owner；该 sink 目前由 controller
自己实现，命令执行即 controller 直接操作 dao 状态。

## What Changes

- **建立缺失的 service / pojo 两层**：新增 `SessionLifecycleService`（`TcpSessionService`）
  与 `SessionRecord` / `SessionMessage`（`TcpSessionPojo`，Lombok 贫血），
  `VirtualThreadServerFramework` 收敛为纯 `TcpSessionController` 命令投递 facade；
  `ServerFrameworkStateSink` 改由 service 实现，10 个命令类形态不变。
- **dao 完全拥有 pojo 所有权**：新增 `SessionTable`（`TcpSessionDao`），唯一持有
  会话表 / 连接表 / 会话 ID 序列，唯一创建与读取 pojo；controller / service 源码
  SHALL NOT `new` pojo、SHALL NOT 持有 pojo 字段、SHALL NOT 调用 pojo 类型接收者的任何方法。
- **类 DB 语句式增删改查访问模式**：`SessionTable` 提供按主键定位的具名入口
  `insertSession` / `insertConnection` / `updateConnection` / `updateMessage` /
  `deleteSession` / `deleteConnection` / `deleteAll` / `querySession*` /
  `queryConnection*` / `queryAllSessionIds` / `query*Count`；service SHALL 只调这些
  入口，SHALL NOT 直接持有或构造 dao 实例，dao 方法签名 SHALL NOT 带函数式参数（A10 / J7 同源）。
- **调用级单向 CI 硬门禁**：新增静态判据脚本与源码语义锁，接入 `check_all.py`
  第 16 步，存量违规用只减不增基线登记并逐批销项至零，现为纯全量硬门禁。
- **执行点注入**：`openspec/config.yaml` 的 context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 的评审维度、四个 agent 检查表、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2 与
  `openspec/architecture-principles.md` 检查项。

## Capabilities

### Modified Capabilities

- `tcp-session-layer-contract`：新增「TCP 会话四层 SHALL 具备调用级单向、dao 完全拥有
  pojo 所有权与类 DB 语句式增删改查访问模式」Requirement 与 Scenario，既有 Requirement 文字不变。

## Impact

- 代码：`common/src/main/java/.../common/handler/` 与新增 `handler/session/` 包；
  新增判据脚本、基线、源码语义锁；10 个命令类不改源码；5 个 `.proto` 与只读外部源码零改动。
- 门禁：`check_all.py` 由 15 步扩为 16 步；第 3 步 16 条线程归属基线、
  第 4 步 283 点、第 13 步 8 条 `<calls>=10`（`stateChannel.submit` 不在该脚本 `DISPATCH_NAMES` 统计面）、第 14 步 `refs=155`（新增依赖全部同族，不新增跨族引用）、
  第 15 步 `mode=full` 均不变。
- 架构原则：触及 **A2**（依赖方向 / DIP）、**A4**（单一职责）、**A6**（不引入 Java 自造兜底）、
  **A10**（一文件一主体、禁 lambda / 匿名类 / 任何 switch）。
- 有意偏离：`VirtualThreadServerFramework` 在
  `thread_ownership_contract_scope_allowlist.txt` 带 `adapter` 标记
  （declared=tcpsession measured=process），本轮只做「调用方适配期」适配性改动，
  SHALL NOT 借此销项、SHALL NOT 扩基线；新类 SHALL 落在 `/session/` 包使
  `scope_of()` 判 tcpsession，避免新增契约作用域错位。
- 文档：纯 Java 架构门禁与分层收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- **BREAKING**：新增层与接口实现关系变化、pojo 方法由 Lombok 生成属
  `JVM热更友好编码规范` P1 / P6 结构变更，发布 SHALL 走停服更新，不作 hotfix patch。

## 归档说明（2026-12-26）

- 纯 Java 架构门禁与分层收尾，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- 新增 service / dao / pojo 层、`ServerFrameworkStateSink` 实现者变更、pojo 方法由 Lombok 生成属 `JVM热更友好编码规范` P1 / P6 结构变更，发布 SHALL 走停服更新、不作 hotfix patch。
- 最终回归：`check_all.py` 全 16 步 exit=0（第 3 步 16 条 / 第 4 步 283 点 / 第 13 步 8 条 calls=10 / 第 14 步 refs=155 / 第 15 步 mode=full / 第 16 步 mode=full）、`./mvnw -q test` 全库通过、`openspec validate --strict` 通过、5 个 `.proto` 与只读外部源码零改动。
- `tcp-session-layer-contract` delta 已同步主 spec（新增「TCP 会话四层 SHALL 具备调用级单向依赖」与「dao SHALL 完全拥有 pojo 所有权且访问模式 SHALL 为类 DB 语句式增删改查」两个 Requirement 及 S7 / S8 Scenario），`openspec validate --specs` 207 项通过。
- 2 条存量违规（dao 层缺语句式入口、controller 越层调 dao）销项至零，基线文件删除，判据转纯全量硬门禁；装配期构造/注入与作用域约束按规则 4.2.2 具名例外处理。

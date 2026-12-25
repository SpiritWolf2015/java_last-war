# Design

## Context

批 I 归档后 `thread_ownership_allowlist.txt` 剩 59 条、`thread_ownership_contract_scope_allowlist.txt` 剩 26 条。`MessageHandlerManager` 同时登记在两份基线里：

1. 线程归属基线 `|process|ConcurrentHashMap|`（`handlersByPeer` 两级 `ConcurrentHashMap`，`table(MessagePeer)` 用 `putIfAbsent` 建表，`checkNoConflict` 做 `(peer, msgId)` fail-fast）。
2. 契约作用域基线 `declared=tcpsession measured=process`：类声明 `implements TcpSessionDao`，而 `scope_of()` 按包路径 `common/handler/` 判 process。

批 I 实测：改动该文件即触发 `CONTRACT_SCOPE_CHANGED`（规则 7 要求对齐契约声明并销项）；把契约改为 `ProcessDao` 后，`check_cross_scope_dependency.py` 检出 `UNDECLARED_CROSS_SCOPE_TARGET MessageHandlerManager refs=4`（`refs` 155 → 159），且 `CommonLayerContractTest.tcpSessionClassesShallDeclareContract` 的 `TCP_SESSION_CHAIN_CLASSES` 清单要求它声明 `TcpSession*` 契约。按用户裁定，批 I 回退该文件，留专门批次。

本批实测 4 处跨族引用：`ServerSession`（`TcpSessionDao`）的字段 + 2 个构造参数、`VirtualThreadServerFramework`（`TcpSessionController`）的字段。`cross_refs()` 只扫描 `info.fields` 与 `info.ctor_params`，**不扫描方法返回类型或方法参数**，因此 `getHandlerManager()` 返回 `MessageHandlerManager` 及 `GateNettyServer` / `SceneCfgSyncService` 等调用方的局部变量声明不构成 J10 跨族引用。

## Goals / Non-Goals

**Goals**：4 处跨族引用经窄接口收口；`MessageHandlerManager` 契约族对齐 `ProcessDao`；销两份基线各 1 条；J10 `refs=155`、DI 283 点、`getHandlerManager()` 返回类型与外部调用点零变化；新增语义锁与真红验证。

**Non-Goals**：不改 `MessageHandlerScanner` / `MessageDeserializerScanner` 的注册时序；不改 `GateNettyServer` / `SceneNettyServer` / `SceneCfgSyncService` 的调用面；不改任何门禁脚本判据或基线计数口径（除本批销项）。

## Decisions

### D1 两个窄接口按 ISP 拆分（主线）

- `InboundHandlerLookup`（无契约标记）：`findHandler(int, List<MessagePeer>)` 与 `getMessageName(int, MessagePeer)`，供 `ServerSession` 只读查找。
- `InboundHandlerRegistry extends InboundHandlerLookup`（无契约标记）：追加 `registerHandler(SimpleMessageHandler)` 与 `processMessage(int, byte[], ChannelHandlerContext)`，供 `VirtualThreadServerFramework` 注册与分发。
- `MessageHandlerManager implements ProcessDao, InboundHandlerRegistry`（经继承获得 `InboundHandlerLookup` 方法）。

继承让 `VirtualThreadServerFramework` 的单个字段既能注册 / 分发，又能作为 `InboundHandlerLookup` 传给 `ServerSession` 构造器，无需两个字段或强转查找侧。

### D2 字段 / 构造参数改窄接口，getter 保持具体类型

`ServerSession` 的字段与 2 个构造参数改为 `InboundHandlerLookup`；`VirtualThreadServerFramework` 的字段改为 `InboundHandlerRegistry`，构造仍 `new MessageHandlerManager(serverType)`。`getHandlerManager()` 返回类型保持 `MessageHandlerManager`，实现里对窄接口字段做一次向下转型（该字段在构造器里由本类创建为 `MessageHandlerManager`，转型恒成立）；`VirtualThreadNettyServer` / `MessageHandlerScanner` / `GateNettyServer` / `SceneNettyServer` / `SceneCfgSyncService` 的调用点逐字不动。

### D3 契约声明对齐与契约测试清单

`MessageHandlerManager` 的 `TcpSessionDao` → `ProcessDao`，与 `scope_of()` 一致；`CommonLayerContractTest` 的 `TCP_SESSION_CHAIN_CLASSES` 由 5 个收敛为 4 个（移除 `MessageHandlerManager`），注释与 Scenario 标题同步改为「四个会话链类」。`MessageHandlerManager` 声明 `ProcessDao` 后由 `CommonLayerContractTest` 的 `IMPLEMENTATIONS`（声明即纳入）自动进入 process 族形态 / 唯一 / 互斥 / 单向判据，无需手工登记。

### D4 容器降级闭环（批 I 回退部分）

跨族引用收口后，`MessageHandlerManager` 可安全改动：按批 I 已论证的做法把 `handlersByPeer` 两级 `ConcurrentHashMap` 降为普通 `HashMap`，`table(MessagePeer)` 的 `putIfAbsent` 改为 `get` + `put`（装配期注册单线程串行），`import` 与局部变量泛型统一由 `ConcurrentHashMap` 收敛为 `HashMap`。字段 `final` 保持，`checkNoConflict` 仍在 `put` 之前执行。文件零违规 API 后第 3 步 `STALE` 判据自然满足，线程归属基线条目 SHALL 销项；SHALL NOT 以「跨族引用已收口」为由跳过容器降级直接销条目（会报 `VIOLATION MISSING`）。

### D5 路线图与回滚

按 2 个子批推进：① 窄接口 + 契约对齐 + 容器降级 + 两份基线销项 + 语义锁计数适配；② 语义锁 / 真红 / 回归 / 归档。每子批独立跑 `common` 全量测试 + 全 14 步门禁 + 本地 commit。回滚按 `git revert` 单个子批 commit；恢复 `TcpSessionDao` 会被 `CONTRACT_SCOPE_MISMATCH` 与语义锁真红拦截。

## Risks / Trade-offs

- **`VirtualThreadServerFramework` 的契约作用域适配期**：该文件亦登记 `declared=tcpsession measured=process`，改动字段即触发 `CONTRACT_SCOPE_CHANGED`。本批按规则 7 的 3.1 子批例外给其条目加 `adapter` 标记（字段由具体实现类适配到窄接口，属仅适配性改动，SHALL NOT 借此销项，后续批次销项时一并移除标记）；该条目仍在 25 条基线内，`CS_ADAPTER_CHANGED_GREEN` 真红锁定该形态。
- **向下转型**：`getHandlerManager()` 里的 `(MessageHandlerManager) handlerManager` 依赖「字段由本类构造且恒为 `MessageHandlerManager`」这一不变量，已在字段注释标明。SHALL NOT 由此扩展出第二套注册表实例。
- **同名类陷阱**：新增窄接口初命名为 `MessageHandlerRegistry`，与 `common/registry/MessageHandlerRegistry`（`ProcessDao`）同名，`collect_infos` 按简单类名索引导致 J10 误判为跨族目标；已改名为 `InboundHandlerRegistry` / `InboundHandlerLookup`，全库零同名。
- **窄接口不被 J10 纳入**：`InboundHandlerLookup` / `InboundHandlerRegistry` 是纯接口、无契约标记，`cross_refs()` 的 `family_of` 返回空，故 4 处引用不再计入跨族依赖；这是判据口径（按契约族判定），不是绕过判据。
- **`TCP_SESSION_CHAIN_CLASSES` 语义收敛**：`MessageHandlerManager` 从「TCP 会话链类」清单移除，改为由 `IMPLEMENTATIONS` 自动纳入 process 族判据；`CommonLayerContractTest` 的 4 个会话链断言不变，契约覆盖仍常态化生效。
- **容器降级与基线销项的先后**：SHALL 先降级容器再从线程归属基线销条目，否则第 3 步报 `VIOLATION MISSING`；`check_all.py` 复核 `used=58` 无缺口且 `stale=0`。
- **未收口项**：其余 58 条线程归属基线与 25 条契约作用域基线、6 条 volatile DTO、central 5 个注册表，SHALL 在 follow-up 如实登记为后续批次。

## Architecture Principles Compliance

- **A1**：作用域归属与契约族一致，跨族依赖经窄接口表达。
- **A7**：按角色拆分只读查找与注册分发两个窄接口。
- **A10**：新增接口一文件一主体、无 lambda / 匿名类 / switch；不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 14 步与本批新增语义锁。

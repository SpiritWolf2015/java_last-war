# Design

## Context

`scene-global-actor-and-di-migration` 的 8.2d-4a 用探针实证了 5 个 TCP 会话链类零契约，
并发现门禁只校验「已声明契约者」的盲区；按用户裁定，该缺口由本 change 单独承接。
本 change 只补契约标记与门禁断言，不动这 5 个类的业务行为。

## Goals / Non-Goals

- Goals：5 类恰好声明一个 `TcpSession*` 契约；启用 `@Disabled` 断言；补「应声明未声明」拦截；
  三套契约作用域互斥、依赖单向由门禁强制
- Non-Goals：不改会话/心跳/路由任何业务逻辑；不改 `scene-global-actor-and-di-migration` 文件；
  不处理 common `share` 下 9 个疑似死代码类与 5 个按接口注入活类（8.2d-2-2 剩余，另一 change）；
  不执行任何归档

## Decisions

### 决策 1：层次归属（按职责推定 + 单向门禁实证调整）

依据类级 Javadoc 与 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2 的
「controller → service → dao → pojo」定义，以及 `openspec/architecture-principles.md`
「三套四层契约」：

| 类 | 职责（Javadoc） | 契约 | RANK |
|---|---|---|---|
| `VirtualThreadServerFramework` | 虚拟线程服务器框架、统一处理框架，持有 serverSessions + handlerManager | `TcpSessionController` | 0 |
| `ServerSession` | 服务器会话，封装一个连接消息处理逻辑 + 状态容器 | `TcpSessionDao` | 2 |
| `ClientSession` | 客户端会话，封装一个客户端连接消息处理逻辑 | `TcpSessionDao` | 2 |
| `VirtualThreadPerClientHandler` | 每连接一个虚拟线程的消息处理器 / 会话映射 | `TcpSessionDao` | 2 |
| `MessageHandlerManager` | 消息处理器注册表，按 (namespace, msgId) 两级索引 | `TcpSessionDao` | 2 |

**为何把 framework 定 Controller、其余定 Dao**：初版「按职责推定」把
`VirtualThreadPerClientHandler` 定 Controller、`ServerSession`/`ClientSession` 定 Dao，
但 `ClientSession` 直接持有 `VirtualThreadPerClientHandler` 作为字段与构造器参数，
构成「下层(Dao) 引用上层(Controller)」，会被 `dependenciesAreOneWay` 判违规。
按用户裁定「调层次避免反向」：把「每连接协议适配」与「会话状态」归为同层 Dao（互引合法），
framework 作为持有全部会话与注册表的**框架入口**归 Controller。

**单向门禁实证**（按 `CommonLayerContractTest.assertNotUpperLayer` 的实际判定口径，
即 `Field.getType()` / `getParameterTypes()` / `getReturnType()`，不做泛型拆解）：
- `ClientSession`(Dao) 字段 / 构造器含 `VirtualThreadPerClientHandler`(Dao) → 同层，合法
- `VirtualThreadPerClientHandler`(Dao) 字段 `ConcurrentHashMap<Long, ClientSession>` →
  `getType()` 为 `Map`，不触发
- `VirtualThreadServerFramework`(Controller) 持有 `ServerSession`(Dao) /
  `MessageHandlerManager`(Dao) → 上层引用下层，合法
- `ServerSession` / `MessageHandlerManager` 中所有 `VirtualThreadServerFramework` 出现
  **均为 `.ServerType` 内部类**（泛型参数 / 字段 / 参数 / 返回），门禁拿到的实际类型是
  `VirtualThreadServerFramework$ServerType`，`TcpSessionController.isAssignableFrom(ServerType)` 为 false
  → 不触发「下层引用上层」
- 结论：该分配下四项门禁（形态 / 唯一 / 互斥 / 单向）可全绿

### 决策 2：门禁盲区修复

在 `CommonLayerContractTest` 增加「应声明未声明」断言：显式枚举 5 个会话链类，
断言每个恰好声明一个 `TcpSession*` 契约；并把原 `@Disabled` 待办测试**启用**为正式门禁。
这样 `IMPLEMENTATIONS = 扫描类 ∩ 已声明契约` 的固有盲区被显式清单补齐 ——
即使某个类将来被误删契约、不再进入 `IMPLEMENTATIONS`，该断言仍会变红。
（未改 `IMPLEMENTATIONS` 的扫描口径，只在其之外补一条针对会话链作用域的显式覆盖断言，
避免扩大改动面。）

### 决策 3：语义锁验红

按 `config.yaml` tasks rules，新增断言 SHALL 声明验红方式：临时从任一会话链类移除
`implements TcpSession*`，`mvn -pl common -Dtest=CommonLayerContractTest test` SHALL 失败；
恢复后 SHALL 通过。实施时以实际跑红 → 恢复 → 跑绿留证。

## Risks / Trade-offs

- `TcpSessionController` 仅 1 个实现类（framework），`TcpSessionService` / `TcpSessionPojo` 本批无实现类：
  这是按「依赖单向不反向」倒推的诚实结果，SHALL NOT 为凑齐四层而给类安插错误契约。
  后续若 TCP 会话链新增 service / pojo 语义的类，SHALL 单独裁定归属。
- 「每个类恰好一个契约」用显式清单断言，清单本身需随会话链类增减维护；
  作为「应声明未声明」盲区的补充是必要的，SHALL NOT 省略。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐项：

1. SRP：5 类职责不变，只加标记接口 → 未触碰
2. OCP：复用既有 4 个 `TcpSession*` 空接口，不新增平行实现 → 满足
3. LSP：不涉及继承 → 不适用
4. DIP：契约为空标记接口、不引入新依赖方向 → 满足
5. ISP：8 个契约保持空标记、不声明方法字段、互不继承 → 满足（核心约束）
6. LoD：不改对象交互 → 未触碰
7. CARP：不涉及继承复用 → 不适用
8. A1（BattleSession 边界）：不涉及 BattleSession → 不适用
9. A2（进程级单例由图持有）：不涉及单例 → 不适用
10. 三套四层契约：5 类恰好声明一套中一个 `TcpSession*`、作用域互斥、单向 → 满足（核心约束）
11. A3（VirtualExecutors）：不新建线程 → 不适用
12. A4（Nacos）：不涉及 → 不适用
13. A5（路由唯一归属）：不改 MessageHandlerManager 路由逻辑 → 未触碰
14. A6（完整复刻 C++ / 不抄死代码）：不涉及 C++ 语义 → 不适用
15. A8（线格式）：不涉及 → 不适用
16. A9（外部源码只读）：本 change 不读 C++/Unity → 不适用

新增类落点：无新增类；改动的 5 个类均在 `common/handler`（既有包，符合 4.2
「每连接虚拟线程上的会话、协议适配、会话状态」范畴），测试在 `common/layer`（既有门禁位置）。

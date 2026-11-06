# 战斗内四层 → 类映射表（任务 1.2 产物）

对应 design.md 的 D4。四个层次契约接口位于 `battle/layer/`，当前均为空标记接口。
原则：战斗内类 SHALL 只实现一个层次契约；进程级 Spring 入口类（`service/`、`util/` 包）不纳入四层契约。

## controller 层 · `InBattleController`

入站消息入口、分发、协议适配。

| 类 | 状态 | 落点 |
|---|---|---|
| `BattleMessageRouter` | 本 change 新建并实现 | `battle/processor/` |
| `BattleMessageOutbound`（出站回包协议适配） | 本 change 新建并实现 | `battle/processor/` |
| 22 个 `*MessageHandler` | 本 change 新建并实现 | `battle/processor/handler/` |
| `VirtualThreadBattleMessageProcessor`（退化后只做投递 + 查表） | 本 change 改动并实现 | `battle/processor/` |

## service 层 · `InBattleService`

非 tick 的业务编排。

| 类 | 状态 | 落点 |
|---|---|---|
| `VirtualThreadBattleMessageHandler`（改造为 `@BattleScope` 战斗级组件） | 本 change 改动并实现 | `battle/handler/` |
| 各 `*AppService` / `battle/system/*Service` / `battle/world/*Service` | 后续 change 逐步补齐 | 既有包 |

## dao 层 · `InBattleDao`

战斗状态访问 / 内存仓储（不引持久化 DAO）。

| 类 | 状态 | 落点 |
|---|---|---|
| （接口先建好，本 change 不触及） | — | `battle/layer/` |
| `UnitRegistry` / `PlayerRegistry` / `BattleSpaceService` | Change 2 补齐 | `battle/world/` |
| 新增状态仓储 | Change 2 新建并实现 | `battle/world/` |

## pojo 层 · `InBattlePojo`

纯数据载体。

| 类 | 状态 | 落点 |
|---|---|---|
| `BattleSeed` | 本 change 改动并实现 | `battle/di/` |
| `BattleInboundMessage`（如新建入站解析结果） | 本 change 新建并实现 | `battle/model/` |
| `BattleInfo` / `BattleUserInfo` / `GameObject` → `GameUnit` → `Hero` / `NPC` 继承体系 | Change 3 补齐并贫血化 | `battle/model/`、`gameobject/` |

## 边界个案定稿（对应 design Open Question 2）

- `BattleSeed`：判定为 pojo 层——它是每场战斗的创建入参值对象，无业务逻辑。
- `GuideBattleSession`：`BattleSession` 子类，属于战斗根对象（facade），不单独声明四层；其差异化能力由 `battle/di/` 的路由表提供。
- `BattleMessageRoutingService` / `BattleMessageParser`：进程级 Spring 入口，**不纳入**四层契约。
- `BattleAssembler` / `BattleComponent` / `BattleSessionModule` / `SpringBridgeModule`：装配元数据，不纳入四层契约。

# Proposal

## Why

战斗内运行态至今没有一个统一的数据源：32 个 `battle/` 包下文件各自持有容器、353 处以实体变量为接收者的 setter 调用直接改 POJO、可写 `Map` 视图被 14 处生产调用点当作事实数据源四处传递，导致「行为与数据分离」只停在四层契约标记上。归档 `2026-11-06-battle-scoped-message-routing` 的 Change 2「内存状态仓储 / 收口变更入口（dao 层）」自规划起一直欠账，本 change 补上它。

## What Changes

- 引入每场战斗唯一的运行态数据源：只有它持有实体引用，实体注册、注销、按主键查询与全量只读遍历统一经它收口；可写容器视图 SHALL NOT 再对外暴露。
- 实体写入改为「主键 + 具名更新函数」形态：业务侧只持主键，不再取出实体后直接改字段；数据源内部存引用，更新即时生效，SHALL NOT 要求显式写回。
- 实体读取改为能力域只读视图：视图是接口类型而非快照拷贝，业务侧看不到状态写入能力；实体之间 SHALL NOT 互相持有对象引用，只存主键。
- 存储为普通内存表：无淘汰、无过期、无额外同步原语，随战斗生命周期创建与整表清空；跨线程 SHALL 只传主键，不得传出实体引用。
- 新增两项可回归卫生判据（实体间对象引用、业务侧直接写实体），并让门禁覆盖新增的表类构造点。
- 修订既有贫血化契约中「经 service 访问状态变更」的口径，使其与 dao 层收口一致。
- **BREAKING**：可写容器视图被删除；353 处直接字段写入调用点、114 处查询入口调用点与部分方法签名需按批改造；每批独立定向回归。

## Capabilities

### New Capabilities

- `battle-state-datasource`: 每场战斗运行态的唯一数据源与变更入口收口，含注册表语义、只读查询、具名更新、生命周期与跨战斗隔离。
- `battle-entity-view-contract`: 可进入数据源的实体身份契约与按能力域分组的只读视图边界，含编译期不可见写入能力、实体间主键引用与接口精简要求。

### Modified Capabilities

- `battle-pojo-anemia`: 「业务逻辑 SHALL 迁入 service 层且行为不变」的调用方口径从「经 service 访问状态变更」改为「经 dao 层收口入口访问状态变更」。
- `layer-hygiene`: 卫生判据从 J1~J5 扩到 J6/J7，覆盖实体间对象引用与业务侧直接写实体。
- `di-contract-coverage`: 手写 `new` 构造点的业务对象后缀枚举补入表类，使新增表类被契约覆盖率门禁捕获。

## Impact

- 代码：`scene-server` 战斗内状态容器、实体 POJO 继承体系、静态工具类、约 21 个含实体写入的源文件与 114 处查询入口调用点；`battle/di/` 的编译期装配模块。
- 门禁与规范：`scripts/ci/check_layer_hygiene.py`（J6/J7 与 `--self-test`）、`scripts/ci/check_di_contract_coverage.py`、`LayerHygieneContractTest`、`openspec/config.yaml` 的 design/tasks rules、`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 / 4.1.2、`.codebuddy/workflows/change-review.js`、4 个 agent 检查表与 `openspec/architecture-principles.md` 检查项。
- 依赖：无新增第三方依赖；`scene-server` 继续显式排除 Caffeine 等可选持久化依赖。
- 触及原则：SOLID 的 SRP / DIP / ISP / LoD，以及 A1（线程边界与职责边界不下沉）、A2（业务单例由编译期图持有、无 Spring 容器注解）、A7（战斗内 ID 对齐 C++）、A9（外部源码只读）、A10（一文件一主体、无 lambda / 匿名类 / switch）。
- **刻意偏离**：C++ `CSSBattle` 直接改 `CSSGameUnit` 成员，Java 侧增加以主键为入口的变更收口层，属四层架构刻意偏离而非 C++ 语义变更；理由是把数据所有权收归 dao 层、使业务侧编译期无法直接写状态。线格式、协议、数值、tick 时序与线程模型均不变。
- 文档：按 `移植文档沉淀规则.md`，本轮无 C++ 语义变更，不回写对应服务器知识库。

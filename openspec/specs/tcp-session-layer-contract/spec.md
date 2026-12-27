# tcp-session-layer-contract Specification

## Purpose

保证 `common/handler` 下的 TCP 会话链类按四层架构恰好声明一个 `TcpSession*` 契约，
并让静态门禁能拦截「应声明而未声明契约」的类，使契约覆盖与单向依赖可长期自动校验。

## Requirements

### Requirement: TCP 会话链类 SHALL 恰好声明一个 TcpSession* 层次契约

`ServerSession` / `ClientSession` / `VirtualThreadPerClientHandler` /
`VirtualThreadServerFramework` / `MessageHandlerManager` 这 5 个每 TCP 连接会话链上的类，
SHALL 各自恰好实现一个 `TcpSession*` 契约接口（四选一），且 SHALL NOT 同时实现
`InBattle*` / `Process*` 任一契约（三套作用域互斥）。契约接口 SHALL 保持空标记，
不因本要求声明任何方法或字段。

#### Scenario: 五个会话链类各声明恰好一个 TcpSession* 契约

- **WHEN** 静态门禁检查 `common/handler` 下的 5 个会话链类
- **THEN** 每个类 SHALL 恰好实现一个 `TcpSession*` 契约，SHALL NOT 出现零契约或双契约

#### Scenario: 会话链类不与其它作用域契约混用

- **WHEN** 静态门禁检查这 5 个类实现的契约集合
- **THEN** 每个类 SHALL 只落在 `TcpSession*` 一套作用域内，SHALL NOT 同时带 `Process*` / `InBattle*` 契约

### Requirement: TCP 会话链层次依赖 SHALL 单向

契约层次 SHALL 按「框架入口在上、会话与注册表在下」分配，依赖 SHALL 沿
controller → service → dao → pojo 单向，下层 SHALL NOT 反向引用上层实现类型。
`VirtualThreadServerFramework.ServerType` 作为框架内部枚举类型，SHALL NOT 被
「下层引用 framework 上层」判定所误伤（门禁只比对实际字段 / 参数 / 返回类型）。

#### Scenario: 层次分配满足单向依赖门禁

- **WHEN** `CommonLayerContractTest.dependenciesAreOneWay` 按 RANK 检查 5 个类的字段 / 构造器 /
  方法签名中的直接类型
- **THEN** SHALL NOT 出现「下层引用上层」违规，门禁四项（形态 / 唯一 / 互斥 / 单向）全绿

### Requirement: 静态门禁 SHALL 拦截应声明未声明契约的会话链类

门禁 SHALL NOT 只纳入「已声明契约的类」；SHALL 显式覆盖「按职责应声明 `TcpSession*` 契约
但未声明」的类，使这类违规会让门禁变红，而非长期静默通过。

#### Scenario: 删除任一会话链类的契约声明后门禁变红

- **WHEN** 从 5 个会话链类中任意一个移除其 `implements TcpSession*` 声明（人为制造违规）
- **THEN** 门禁的「应声明未声明」断言 SHALL 失败（验红），恢复声明后 SHALL 重新通过

#### Scenario: 契约覆盖断言常态化生效

- **WHEN** 运行 `CommonLayerContractTest`
- **THEN** 原 `@Disabled` 的「每个 TCP 会话类 SHALL 恰好实现一个 TcpSession* 契约」断言
  SHALL 已启用并作为正式门禁执行，SHALL NOT 处于 skipped 状态

### Requirement: TCP 会话四层 SHALL 具备调用级单向依赖

TCP 会话 controller / service / dao / pojo 的依赖 SHALL 沿 controller → service → dao → pojo 单向；controller SHALL NOT 在运行期调用 dao 的业务方法，service 调 dao SHALL 只经语句式入口且 SHALL NOT 反向依赖 controller，dao SHALL NOT 依赖上层。装配期由手写启动壳显式构造并注入 dao SHALL 视为合法装配，SHALL NOT 被误判为越层。

#### Scenario: S7 调用级单向 SHALL 可回归

- **WHEN** 全库扫描 TcpSession* 四层实现类的运行期调用点，并恢复任一已收口的越层调用
- **THEN** 第 16 步门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN；装配期构造与注入 SHALL 判为合法

### Requirement: dao SHALL 完全拥有 pojo 所有权且访问模式 SHALL 为类 DB 语句式增删改查

pojo SHALL 完全由 dao 拥有，只有 dao 可以创建、持有与读取 pojo；controller / service 源码 SHALL NOT 构造 pojo、持有 pojo 字段或调用 pojo 类型接收者的任何方法，pojo 的状态访问器 SHALL 由编译期生成、源码只保留字段、构造器与注解。dao SHALL 提供按主键定位的具名 insert / update / delete / query 语句式入口，service SHALL 只经这些入口访问状态，dao 方法签名 SHALL NOT 带函数式接口参数。

#### Scenario: S8 pojo 所有权与语句式入口 SHALL 可回归

- **WHEN** 全库扫描 pojo 构造 / 持有、pojo 手写方法与 dao 语句式入口，并恢复任一已收口的 controller 持有 pojo 或 dao 函数式参数
- **THEN** 第 16 步门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN
- **AND THEN** 其余 15 步门禁、第 16 步纯全量硬门禁与全库测试 SHALL 保持绿

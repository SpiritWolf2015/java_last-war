# Spec Delta

## ADDED Requirements

### Requirement: TCP 会话四层 SHALL 具备调用级单向依赖

TCP 会话 controller / service / dao / pojo 的依赖 SHALL 沿 controller → service → dao → pojo 单向；controller SHALL NOT 在运行期调用 dao 的业务方法，service SHALL NOT 反向依赖 controller，dao SHALL NOT 依赖上层。装配期由手写启动壳显式构造并注入 dao SHALL 视为合法装配，SHALL NOT 被误判为越层。

#### Scenario: S7 调用级单向 SHALL 可回归

- **WHEN** 全库扫描 TcpSession* 四层实现类的运行期调用点，并恢复任一已收口的越层调用
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN；装配期构造与注入 SHALL 判为合法

### Requirement: dao SHALL 完全拥有 pojo 所有权且访问模式 SHALL 为类 DB 语句式增删改查

pojo SHALL 完全由 dao 拥有，只有 dao 可以创建、持有与读取 pojo；controller / service 源码 SHALL NOT 构造 pojo、持有 pojo 字段或调用 pojo 类型接收者的任何方法，pojo 的状态访问器 SHALL 由编译期生成、源码只保留字段、构造器与注解。dao SHALL 提供按主键定位的具名 insert / update / delete / query 语句式入口，service SHALL 只经这些入口访问状态，dao 方法签名 SHALL NOT 带函数式接口参数。

#### Scenario: S8 pojo 所有权与语句式入口 SHALL 可回归

- **WHEN** 全库扫描 pojo 构造 / 持有、pojo 手写方法与 dao 语句式入口，并恢复任一已收口的 controller 持有 pojo 或 dao 函数式参数
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN
- **AND THEN** 其余 15 步门禁、第 16 步纯全量硬门禁与全库测试 SHALL 保持绿

# Spec Delta

## ADDED Requirements

### Requirement: 进程级四层 SHALL 具备调用级单向与类 DB 增删改查访问模式

进程级 controller / service / dao / pojo 的依赖 SHALL 沿 controller → service → dao → pojo 单向；controller SHALL NOT 在运行期调用 dao 的业务方法，service SHALL NOT 反向依赖 controller，dao SHALL NOT 依赖上层。pojo SHALL 只允许由 dao 以按主键定位的具名增删改查入口访问，controller / service 源码 SHALL NOT 对 pojo 类型接收者调用状态变更方法，pojo 的状态访问器 SHALL 由编译期生成、源码只保留字段、构造器与注解。装配期由手写启动壳显式构造并注入 dao SHALL 视为合法装配，SHALL NOT 被误判为越层。

#### Scenario: S6 调用级单向与 pojo 访问收口 SHALL 可回归

- **WHEN** 全库扫描 Process* 四层实现类的调用点、pojo 状态变更调用、pojo 手写方法与 dao 函数式参数，并恢复任一已收口的越层调用或 pojo setter
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN；装配期构造与注入 SHALL 判为合法
- **AND THEN** 其余 14 步门禁、第 15 步纯全量硬门禁与全库测试 SHALL 保持绿，`check_all.py` 第 15 步 SHALL 为纯全量硬门禁

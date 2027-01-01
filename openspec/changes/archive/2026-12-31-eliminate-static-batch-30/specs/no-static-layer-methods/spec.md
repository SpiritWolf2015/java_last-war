# Spec Delta

## ADDED Requirements

### Requirement: 只读纯函数目标 SHALL 由各作用域组件直接注入

无状态纯判定服务去 `static` 与 `@BattleScope` 后，SHALL 保持 `final` 且无
`public void` / mutator 形态，使跨契约族只读性判据为空；各作用域组件
SHALL 经 `@Inject` 构造直接注入该具体类型，命令对象 SHALL 由创建者经构造参数传入，
SHALL NOT 为纯判定服务额外新建窄接口或跨族基线条目。

#### Scenario: S32 纯判定实例入口 SHALL 可回归

- **WHEN** 把已销项入口改回 `static`，或让跨族持有者缺失注入导致运行期拿到 null 依赖，
  或让语义锁断言残留旧构造签名
- **THEN** 第 19 步 SHALL 报违规、命令执行 SHALL 抛 NPE、语义锁 SHALL 失败，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

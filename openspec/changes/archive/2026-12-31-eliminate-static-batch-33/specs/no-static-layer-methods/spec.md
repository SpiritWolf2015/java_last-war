# Spec Delta

## ADDED Requirements

### Requirement: 最大扇入 dao 簇 SHALL 由 dao 实现的窄接口承接

值对象构造 dao 去 `static` 后，SHALL 实现无作用域契约窄接口，其实现类层次
SHALL 为 dao，使 `hidden_upper_interfaces` 不把它登记为层间窄接口；
共享 `@Provides` 与测试夹具 SHALL 覆盖全部调用方，批量替换 SHALL 用
字符串字面量掩码与顶层参数解析，SHALL NOT 误改源码字符串断言。

#### Scenario: S35 最大扇入簇 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让调用方缺失窄接口实例导致运行期 NPE，
  或让语义锁断言残留旧构造签名
- **THEN** 第 19 步 SHALL 报违规、测试 SHALL 失败，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

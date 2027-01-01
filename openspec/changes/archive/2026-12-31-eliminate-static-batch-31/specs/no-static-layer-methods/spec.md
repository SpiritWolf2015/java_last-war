# Spec Delta

## ADDED Requirements

### Requirement: 多组件调用簇 SHALL 经共享窄接口 module 与 provision 链收口

service 簇去 `static` 后，跨族调用方 SHALL 只持有无作用域契约的窄接口；
窄接口 SHALL 由进程级组件与战斗级图各自的 `@Provides` 绑定，进程级组件
SHALL 显式引用共享 module，显式工厂链 SHALL 经组件的 provision 方法取得同一窄接口，
SHALL NOT 在装配期手写 `new` 构造三族契约类。

#### Scenario: S33 共享窄接口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让某个 `@Singleton` 组件缺少共享 module 引用，
  或让显式工厂链绕过 provision 方法
- **THEN** 第 19 步 SHALL 报违规、Dagger SHALL 报 MissingBinding，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

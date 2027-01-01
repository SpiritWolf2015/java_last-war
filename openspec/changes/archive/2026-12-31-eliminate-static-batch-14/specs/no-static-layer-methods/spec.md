# Spec Delta

## ADDED Requirements

### Requirement: 跨族非只读目标 SHALL 经只读窄接口与编译期绑定收口

含 `public void` / `setXxx` 等非只读形态的四层目标被异族调用方持有时，
SHALL 新增无作用域契约的只读窄接口、由目标类实现，并在
`BattleCapabilityModule` 以 `@Provides @BattleScope` 绑定接口到本场实现；
调用方 SHALL 只持有窄接口，SHALL NOT 直接引用实现类型，
SHALL NOT 追加第 14 步跨族基线或第 18 步具名例外。

#### Scenario: S16 只读窄接口实例入口 SHALL 可回归

- **WHEN** 把已销项入口改回 `static`、让调用方重新持有实现类型，
  或移除 `@Provides` 绑定导致 Dagger `MissingBinding`
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规，编译期图 SHALL 检出缺失绑定，
  形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

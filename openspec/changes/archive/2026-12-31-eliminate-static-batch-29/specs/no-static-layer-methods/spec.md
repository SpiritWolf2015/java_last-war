# Spec Delta

## ADDED Requirements

### Requirement: 整簇去 static SHALL 由窄接口承接跨族持有者

无状态纯函数簇去 `static` 与 `@BattleScope` 后，跨族持有者 SHALL 只持有
无作用域契约的窄接口，由各作用域组件的 `@Provides` 绑定到具名承载者；
承载者去 `static` 后 `public void` 会让跨族只读性判据由合规变 MUTABLE，
因此 SHALL NOT 保留跨族具体类字段，SHALL NOT 通过新增跨族基线放行。

#### Scenario: S31 整簇实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让跨族持有者改回具体类字段，
  或让任一作用域组件缺少窄接口 `@Provides` 绑定
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规、Dagger SHALL 报 MissingBinding，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

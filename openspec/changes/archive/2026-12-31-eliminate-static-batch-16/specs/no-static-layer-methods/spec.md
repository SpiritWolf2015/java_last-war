# Spec Delta

## ADDED Requirements

### Requirement: 批量窄接口 SHALL 覆盖字段调用入口并同步切换既有持有者

目标去 `static` 后 `public void` / `setXxx` 会使 `readonly_reasons` 非空，
原本只读豁免的既有跨族引用 SHALL 一并切换为窄接口；窄接口 SHALL 覆盖
通过字段调用的全部入口（不只静态调用点）。创建者 SHALL 注入窄接口并把
字段名传给运行期对象，SHALL NOT 在 main 里 `new` 三族实例。

#### Scenario: S18 批量窄接口与既有持有者 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`、让持有者重新引用实现类型、
  或让窄接口漏掉字段调用入口
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规，编译期 SHALL 报找不到符号，
  形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

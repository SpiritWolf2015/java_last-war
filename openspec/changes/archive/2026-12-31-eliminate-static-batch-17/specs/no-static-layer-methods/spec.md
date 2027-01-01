# Spec Delta

## ADDED Requirements

### Requirement: 大扇入同族目标 SHALL 按契约族分组注入且跨族工厂只传字段名

大扇入 dao 收口时，同族调用方 SHALL 直接注入实现类型，跨族工厂 SHALL
注入窄接口并把字段名传给 main 里的运行期对象；窄接口可由目标类方法签名生成
且 SHALL 覆盖字段调用的全部入口。跨行 `ClassName` 与 `.method(` 形态
SHALL 一并检出，main 创建点 SHALL NOT 追加 `new` 三族实例实参。

#### Scenario: S19 大扇入实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让工厂创建点重新出现
  `new` 三族实例，或让跨行静态调用残留
- **THEN** 第 19 步 / 第 18 步 SHALL 报对应违规，编译期 SHALL 报静态上下文引用，
  形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

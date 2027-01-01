# Spec Delta

## ADDED Requirements

### Requirement: 收口批次 SHALL 先按四维筛选再改造且不得绕过硬门禁

每批 SHALL 先实证「目标契约族 / 调用方契约族 / main 创建点 / 目标发布后只读性」
四项，确认不触发第 14 步跨族非只读引用与第 18 步 `UNDECLARED_DI_NEW`；
撞约束的类 SHALL 留专门子批论证窄接口或调用点迁移，SHALL NOT 靠扩基线、
改判据、追加具名例外或改契约声明放行。

#### Scenario: S12 四维筛选与硬门禁 SHALL 可回归

- **WHEN** 回添任一已销项的 static 方法，或让调用方重新以
  `ClassName.method(...)` 形式调用，或在 main 里手写 new 三族实例
- **THEN** 第 19 步 / 第 14 步 / 第 18 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余门禁与全库测试 SHALL 保持绿

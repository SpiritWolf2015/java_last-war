# Spec Delta

## ADDED Requirements

### Requirement: 静态入口 SHALL 改为实例方法并经 DI 注入

四层类的 `static` 方法 SHALL 改为实例方法，调用方 SHALL 经 `@Inject`
构造器取得图内实例；跨族注入的目标 SHALL 为发布后只读，
SHALL NOT 靠抬高第 14 步基线计数放行。

#### Scenario: S3 实例注入 SHALL 可回归

- **WHEN** 把任一已改造入口改回 static 形式，或让调用方不经构造器注入
  而直接 `new` / 静态调用 dao
- **THEN** 第 19 步 SHALL 报 `STATIC_METHODS_INCREASE` / `UNDECLARED_STATIC_METHODS`，
  第 18 步或编译期图 SHALL FAIL，实例形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

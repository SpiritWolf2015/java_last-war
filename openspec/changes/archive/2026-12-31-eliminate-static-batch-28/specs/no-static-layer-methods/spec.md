# Spec Delta

## ADDED Requirements

### Requirement: 配置载体入口 SHALL 经编译期图注入字段名传递

进程级配置管理器与战斗内纯函数服务去 `static` 后，配置载体（`SkillConfig` 等）
SHALL 由持有者经构造参数传入服务字段名，不得回退为静态入口；
构造委托 `this(...)` SHALL 保持构造体首句，测试侧跨行 / 全限定名创建点
SHALL 同步补齐依赖参数与 import。

#### Scenario: S30 配置载体实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让配置工厂链断点导致运行期拿到
  null 依赖，或让测试创建点残留旧构造签名
- **THEN** 第 19 步 / 第 18 步 SHALL 报对应违规、测试编译 SHALL 失败，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

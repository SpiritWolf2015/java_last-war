# Spec Delta

## ADDED Requirements

### Requirement: common 侧局部配置读取器 SHALL 由子图构造

common 侧 6 处局部 `ServerConfigXml` SHALL 由 `StartupComponent` provision 取得，
生产零引用且与 `DeploymentModeFactory` 重复的 `DataAccessConfig` SHALL 按 A9 删除；
对应只减不增基线条目 SHALL 销项。

#### Scenario: S17 common 运行期例外 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 这些 common 源码 SHALL 无手写 `new <契约类型>(`

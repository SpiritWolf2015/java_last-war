# Spec Delta

## ADDED Requirements

### Requirement: 手写启动壳的 common 启动对象 SHALL 由子图构造

7 个 `*Application.java` SHALL 由 `StartupComponent` 的 provision 方法取得
`ServerStartup` / `DeploymentModeFactory` / `ServerConfigXml`，
SHALL NOT 手写 `new` 构造；对应只减不增基线条目 SHALL 销项。

#### Scenario: S16 启动壳 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 7 个 `*Application.java` SHALL 无手写 `new <契约类型>(`

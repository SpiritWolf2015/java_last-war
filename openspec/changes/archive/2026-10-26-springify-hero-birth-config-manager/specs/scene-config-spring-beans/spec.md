## ADDED Requirements

### Requirement: 进程级单例的注入字段 SHALL NOT 使用 `new` 兜底初始化

使用方声明进程级单例依赖时，SHALL 写成纯注入字段（`@Autowired private XxxConfig xxx;`），
SHALL NOT 出现 `@Autowired(required = false) private XxxConfig xxx = new XxxConfig();`
这类“字段初始化 + 注入”并存形态。

`required = false` 与 `new` 兜底的组合会造成两套入口：容器里那份 bean 与字段初始化出来的手工实例
并存，配置加载时机重新变得不可观测。

#### Scenario: 容器场景只存在容器实例

- **WHEN** Spring 上下文装配 `BattleService`
- **THEN** `heroBirthConfig` / `battlePhaseDurations` 字段 SHALL 是容器中的 bean 实例
- **AND** 字段声明处 SHALL NOT 存在 `= new Xxx()` 初始化
- **AND** 构造阶段有副作用的类（如 `HeroBirthConfigManager` 在构造里 `load()`）SHALL 只加载一次，
  SHALL NOT 出现重复的加载 / 告警日志

#### Scenario: bean 缺失时快速失败而非静默退化

- **WHEN** 容器中缺少该 bean
- **THEN** 上下文启动 SHALL 失败并报出装配错误
- **AND** SHALL NOT 静默回退到字段初始化出来的手工实例

#### Scenario: 无容器场景显式注入，不依赖字段兜底

- **WHEN** 单测直接 `new BattleService()` 且用例触达该依赖
- **THEN** 用例 SHALL 显式 `new` 一份真实配置或 mock 后反射注入该字段
- **AND** 被测类 SHALL NOT 依赖字段初始化提供默认值

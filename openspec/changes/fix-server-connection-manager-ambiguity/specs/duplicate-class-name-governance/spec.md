## ADDED Requirements

### Requirement: 聚合场景下同类型多实例依赖必须按名限定

注入方 SHALL 用 `@Qualifier` 指定目标 bean 名：当多个模块的配置类定义了**同类型的多个 bean**
（如各服务角色专属的 `ServerConnectionManager`）时，SHALL NOT 依赖按类型自动解析；
新增加入聚合容器（all-in-one）的模块 SHALL 检查其注入点是否已按名限定。

#### Scenario: 按类型注入遇到多个同类型 bean

- **WHEN** 同一 Spring 容器内存在多个同类型 bean（如 scene / gate / central 三个连接管理器）
- **THEN** 注入方 SHALL 用 `@Qualifier` 指向本角色的 bean 名，
  SHALL NOT 使用 `@Primary` 掩盖歧义（会让其它注入点静默取到错误角色的实例）

#### Scenario: 独立部署与聚合部署行为一致

- **WHEN** 某注入点加了 `@Qualifier`
- **THEN** 独立部署（该 bean 唯一）与 all-in-one 聚合部署（多个同类型 bean）SHALL 都能正确解析，
  且解析到的实例角色与模块归属一致

#### Scenario: bean 歧义的验收方式

- **WHEN** 修复 bean 歧义类缺陷
- **THEN** SHALL 以真实启动聚合应用作为验收，SHALL NOT 仅以全模块单测通过作为完成依据
  （单测无法覆盖容器启动期的按类型解析歧义）

# log-message-language Specification

## Purpose
TBD - created by archiving change normalize-log-messages-to-english. Update Purpose after archive.
## Requirements
### Requirement: 运行时日志输出 SHALL 使用英文

日志框架各级别消息模板、`System.out` / `System.err` 运维输出与面向运维排查的异常消息文字 SHALL 使用英文；
新增或修改代码时 SHALL NOT 新增中文日志消息。

覆盖范围：`log` / `logger` / `LOGGER` 的 trace / debug / info / warn / error 消息模板字符串，
以及 `new XxxException("...")` 中给运维看的说明文字。

#### Scenario: 新增日志埋点

- **WHEN** 新增一条 `logger.info` / `warn` / `error`
- **THEN** 消息模板 SHALL 为英文
- **AND** 字段 SHALL 沿用 `key={}` 形式
- **AND** SHALL NOT 使用中文全角标点

#### Scenario: 修改存量文件的日志行

- **WHEN** 修改含中文日志的存量文件且改动落在这些日志附近
- **THEN** 被触及的中文日志 SHALL 一并改为英文

### Requirement: 日志翻译 SHALL NOT 破坏占位符与参数顺序

日志消息的语言替换 SHALL 保持占位符（`{}`）的数量、顺序与参数列表完全一致，
SHALL NOT 改动日志级别、埋点位置与开关条件。

#### Scenario: 多参数消息翻译

- **WHEN** 翻译 `logger.info("开始匹配: playerId={}, matchId={}", playerId, matchId)`
- **THEN** 结果 SHALL 形如 `logger.info("Start matching: playerId={}, matchId={}", playerId, matchId)`
- **AND** 占位符数量 SHALL 仍为 2，顺序 SHALL 仍为 playerId 在前

#### Scenario: 日志级别不变

- **WHEN** 对某条 `logger.error("中文")` 做语言替换
- **THEN** 级别 SHALL 仍为 error
- **AND** 触发该日志的条件分支 SHALL NOT 变化

### Requirement: 存量中文日志清理 SHALL 收尾验证编译与全量测试

批量替换中文日志后 SHALL 跑受影响模块的测试与全量构建，
并在实机上确认输出无中文、无乱码、参数填充正确。

#### Scenario: 收尾验收

- **WHEN** 全部中文日志替换完成
- **THEN** 复扫 SHALL 得到中文日志消息数 = 0
- **AND** `mvn clean install -DskipTests` 与全量 `mvn test` SHALL 通过
- **AND** all-in-one 启动期与一场战斗的日志 SHALL 无中文且参数填充正确


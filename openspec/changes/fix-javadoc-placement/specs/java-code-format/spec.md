## MODIFIED Requirements

### Requirement: 命名与结构项由 Checkstyle 校验并分批收敛

static final 字段 SHALL 使用 UPPER_SNAKE_CASE（含日志字段 LOGGER）、行宽 SHALL 不超过 120 字符、
if/for/while 的单句循环体 SHALL 带大括号、switch SHALL 带 default、
泛型类型参数 SHALL 为单个大写字母（T / E / K / V / I 等），必要时以 T 结尾；
描述性名字（如 ID）SHALL 收敛为单字母，其语义由中文 Javadoc 说明。
Javadoc 注释 SHALL 紧贴其描述的元素，中间 SHALL NOT 有空行，
且该要求 SHALL 由 Checkstyle 规则执行（不依赖人工 review）。
上述存量违规 SHALL 按 Maven 模块分批收敛，SHALL NOT 一次性全库重写。

#### Scenario: 日志字段命名

- **WHEN** 某文件中存在 static final Logger 字段
- **THEN** 该字段名 SHALL 为 LOGGER，命名为 log 或 logger 时 Checkstyle SHALL 报 ConstantName 违规

#### Scenario: Javadoc 必须紧贴元素

- **WHEN** `/** ... */` 与其描述的字段 / 方法 / 内部类之间存在空行
- **THEN** Checkstyle SHALL 报违规，清理时 SHALL 删除该空行使注释紧贴元素

#### Scenario: 分节与分组标题注释不在本要求范围内

- **WHEN** 单行注释是分节标题或字段分组标题（如 `// ====== Getter和Setter ======`、`// 基础信息`）
- **THEN** SHALL 允许其与后续元素之间保留空行，SHALL NOT 强行紧贴
  （分节标题不等于对单个元素的说明，紧贴会造成误读）

#### Scenario: 行宽上限

- **WHEN** 某行超过 120 字符且不属于长字面量例外
- **THEN** Checkstyle SHALL 报 LineLength 违规

#### Scenario: 分批粒度

- **WHEN** 清理存量代码格式
- **THEN** 每批 SHALL 只覆盖一个 Maven 模块，模块顺序为 scene-server（已完成）→ common（已完成）→
  gate-server（已完成）→ login-server（已完成）→ central-server（已完成）→ balance-server（已完成）→
  robot-client（已完成）→ all-in-one（已完成）；存量清理完成后不再有批次，
  此后 SHALL 由增量门禁（Spotless ratchetFrom=origin/main）覆盖新改动

# comment-and-log-language Specification

## Purpose
Java 源码注释（简体中文）与运行时输出（英文）的 **CI 门禁执行层**：定义双向扫描器
如何按 `.codebuddy/rules/Java注释与日志语言规则.md` 第 4 节例外判定违规、逐文件报出、
以非零退出码阻断。规则层本身（代码与注释 SHALL 写成什么样）见既有 capability
`java-comment-language` 与 `log-message-language`；本 capability 只描述自动化拦截行为。

## Requirements
### Requirement: Java 源码注释与运行时输出的语言 SHALL 由 CI 门禁双向拦截
`.codebuddy/rules/Java注释与日志语言规则.md` 的规则 1（注释用简体中文）与规则 2（运行时输出用英文）SHALL 有自动化执行点；CI 门禁 SHALL 按规则第 4 节例外白名单扫描 8 个模块的 `.java`，对违规逐文件报出并以非零退出码失败，SHALL NOT 因合法技术标识符、C++ 引用、Javadoc 标签、二进制布局片段等例外内容误报。

#### Scenario: 2.1 中文日志或异常消息被拦下
- **WHEN** 日志框架调用（`LOGGER|logger|log` 的 trace/debug/info/warn/error）、`System.out/err` 输出、或 `throw new|new ...Exception/Error(` 的首个字符串字面量含 CJK 汉字
- **THEN** 扫描器 SHALL 报出「文件:行 + 违规字符串」并以退出码 1 失败
- **AND** `check_all.py` 该步骤 SHALL 因失败而中断，不继续跑 mvn

#### Scenario: 2.2 英文说明性注释被拦下
- **WHEN** 某行注释文本不含 CJK、不命中规则第 4 节例外、且含 ≥3 个英文单词并有空格
- **THEN** 扫描器 SHALL 报出「文件:行 + 注释文本」并以退出码 1 失败

#### Scenario: 2.3 规则第 4 节例外不误报
- **WHEN** 注释含 URL / 主机名 / 文件路径 / 配置项键名 / 代码标识符 / 注解 / Javadoc 标签 / `{@code}` / `{@link}` / `<li>` / C++ 或 proto 原始片段与行号 / 二进制字节布局 / 第三方 license 头 / `TODO` `FIXME` / `// ignore` / `// fall through`
- **THEN** 扫描器 SHALL 跳过该行，SHALL NOT 判为违规
- **AND** 生成产物（`target/`、`generated-sources/`）SHALL NOT 纳入扫描范围

#### Scenario: 2.4 全库存量合规
- **WHEN** 对当前全库 1049 个 `.java` 运行扫描器
- **THEN** 中文日志 / 中文异常消息 / 英文说明性注释的违规数 SHALL 为 0（存量 6 处中文异常消息改英文、4 处 `default no-op` 改中文后）
- **AND** 扫描器 SHALL 以退出码 0 结束

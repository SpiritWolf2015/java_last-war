# java-comment-language Specification

## Purpose
TBD - created by archiving change normalize-java-comments-to-chinese. Update Purpose after archive.
## Requirements
### Requirement: Java 源码注释 SHALL 使用简体中文

行注释、块注释与 Javadoc 的描述文字 SHALL 使用简体中文；新增或修改代码时 SHALL NOT 新增英文说明性注释。

覆盖范围：行注释 `//`、块注释 `/* */`、Javadoc 中 `@param` / `@return` / `@throws` / `@deprecated`
标签之后的说明部分。

#### Scenario: 新增方法带注释

- **WHEN** 新增方法并编写 Javadoc
- **THEN** 描述文字 SHALL 为简体中文
- **AND** `@param` / `@return` 标签名 SHALL 保持英文原样，其后的说明文字 SHALL 为中文

#### Scenario: 修改存量文件时触及英文注释

- **WHEN** 修改一个含英文注释的存量文件且改动落在这些注释附近
- **THEN** 被触及的英文注释 SHALL 一并改为中文
- **AND** SHALL NOT 以“历史遗留”为由新增英文注释

### Requirement: 注释中的技术标识与引用原文 SHALL 保持英文原文

上述技术标识与引用原文 SHALL 保持英文、不被翻译，翻译只作用于围绕它们的说明文字。

包括：URL、文件路径、配置项键名、标识符（类名 / 方法名 / 字段名 / 枚举值 / 包名 / 注解名）、
Javadoc 标签名、`TODO` / `FIXME` 标记词、以及引用的 C++ / proto 原始代码片段与其行号。

其中“标识符”包括类名 / 方法名 / 字段名 / 枚举值 / 包名 / 注解名。

#### Scenario: 注释里引用 C++ 原件

- **WHEN** 注释中出现 `// C++ CMatchMgr.cpp:28 UserCreateTeam：...` 这类引用
- **THEN** 文件路径、行号与被引用代码 SHALL 保持原样
- **AND** 引用之后的中文说明 SHALL 保留且不得被删除

#### Scenario: 注释里出现 TODO 标记

- **WHEN** 注释为 `// TODO: Move to FriendRepository with persistence`
- **THEN** `TODO` 标记词 SHALL 保留英文（便于全局检索）
- **AND** 其后的说明文字 SHALL 改为中文

### Requirement: 存量英文注释清理 SHALL 只改注释且按模块分批验证

存量英文注释的批量翻译 SHALL 只改动注释文本，SHALL NOT 改动代码逻辑、字符串字面量
（尤其是日志消息）、注释中引用的 C++ 行号；SHALL 按模块分批提交，每批跑该模块测试，
收尾跑全量构建与测试。

#### Scenario: 批量翻译后的验收

- **WHEN** 一批文件完成注释翻译
- **THEN** `git diff` SHALL 只含注释行
- **AND** 该模块 `mvn -pl <模块> -am test` SHALL 通过
- **AND** 全库复扫时英文注释行 SHALL 归零（例外清单内的行不计）

#### Scenario: 批量改写不得引入假改动

- **WHEN** 使用批量替换工具改写注释
- **THEN** SHALL NOT 改变文件编码与行尾
- **AND** `git diff --stat` SHALL NOT 出现整文件被重写的文件


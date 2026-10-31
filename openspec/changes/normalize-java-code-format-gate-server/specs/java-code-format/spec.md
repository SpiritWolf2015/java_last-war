## ADDED Requirements

### Requirement: 格式清理不得改变代码行为

批次清理 SHALL 只改变排版（缩进、空行、折行、import 组织）与标识符命名，
SHALL NOT 改变控制流、判定逻辑、字符串字面量内容与协议字节。

#### Scenario: 路由与判定逻辑保持等价

- **WHEN** 清理含消息路由判定的模块（如 `gate-server` 按 `(namespace, msgId)` 判定消息归属的代码）
- **THEN** 判定条件与分支 SHALL 保持等价，仅排版发生变化，
  SHALL NOT 出现条件、分支顺序或返回值的改动

#### Scenario: 日志输出文本保持不变

- **WHEN** 重命名字段（如 `log` → `LOGGER`）或对超长行折行时
- **THEN** 日志消息模板等字符串字面量的内容 SHALL 保持不变，
  SHALL NOT 把字符串内部的文本一并替换

#### Scenario: 验证方式

- **WHEN** 一批清理提交前
- **THEN** SHALL 执行该模块编译与该模块测试，被其它模块依赖时 SHALL 额外执行全模块测试，
  并以「中文字符数守恒」等差分校验确认注释内容未被破坏

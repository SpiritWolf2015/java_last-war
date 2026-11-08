# battle-context-naming-consistency Specification

## Purpose

约定战斗内类型改名时的文档同步边界：活主 spec 中的类型引用 SHALL 随改名同步，`scene-server/src` 旧类型名 SHALL 归零；叙述「旧名 → 新名」的 change 文档与已归档 change 文档按历史快照保留，SHALL NOT 为归零而批量改写。

## Requirements

### Requirement: 战斗内类型改名 SHALL 同步活主 spec 的类型引用且代码侧旧名归零
战斗内类型改名时 SHALL 把 `openspec/specs/` 下活主 spec 正文中作为类型名使用的旧名同步为新名，SHALL NOT 在活主 spec 或 `scene-server/src` 中残留旧类型名，SHALL NOT 改变方法签名、继承关系与运行行为。

#### Scenario: 活主 spec 类型引用同步
- **WHEN** 一个战斗内类型被改名且某活主 spec 的 Purpose / requirement / scenario 正文以类型名形式引用了旧名
- **THEN** 该引用 SHALL 同步为新名，且 SHALL NOT 残留旧类型名
- **AND** SHALL NOT 改动该 requirement 的语义与 scenario 结论

#### Scenario: 叙述性旧名与归档文档保留历史
- **WHEN** change 的 proposal / design / tasks 叙述「旧名 → 新名」的过程，或已归档 change 文档中出现旧类型名
- **THEN** SHALL 保持原样作为变更叙述 / 历史快照
- **AND** SHALL NOT 为「全库归零」而批量改写这些叙述与归档文档

#### Scenario: 代码侧零残留且不改行为
- **WHEN** 改名实施完成
- **THEN** `scene-server/src` 下 SHALL NOT 残留旧类型名（含 import、字段、方法签名、Javadoc 与注释文本）
- **AND** 反射 / 字符串形式的类名引用 SHALL 无遗漏，方法签名、继承关系与运行行为 SHALL 保持不变


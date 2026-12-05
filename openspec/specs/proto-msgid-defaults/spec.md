# proto-msgid-defaults Specification

## Purpose

保证 26 个 proto 的消息 ID 字段 default 与 C++ 只读原件逐字一致、构造点显式设置消息 ID，
并用内嵌基线的源码锁防止回退到「靠枚举首值兜底」，同时不改帧头 msgId 与线格式分派方式。

## Requirements

### Requirement: 协议消息 ID 字段 SHALL 与 C++ 原件逐字对齐

26 个 proto 中全部 410 处带 `[default = ...]` 的消息 ID 字段 SHALL 与 C++ `ThirdFunc/ProtoFile/` 同名 proto 的声明一致，SHALL NOT 依赖 proto2 枚举首值兜底。

#### Scenario: 全量对齐

- **WHEN** 逐字段比对 Java `common/src/main/proto/` 与 C++ 只读原件的 26 个 proto
- **THEN** 文件集合、字段集合与类型 SHALL 完全一致，408 处缺失的 default SHALL 与 C++ 逐字一致，行尾与字段结构不变
- **AND THEN** `mvn install -pl common` 重新生成后，生成类的消息 ID 初值 SHALL 等于对应 default 枚举值

### Requirement: 消息构造点 SHALL 显式设置消息 ID

生产代码构造带消息 ID 字段的 protobuf 消息时 SHALL 显式调用 `setMsgid` / `setMsgnum` / `setMgsid`，帧头 msgId 与帧体字段 SHALL 取同一枚举，SHALL NOT 依赖 proto 隐式默认。

#### Scenario: 12 个暴露点闭合

- **WHEN** 构造 `GSToGC.AskRet` 或 11 处 `GCToSS.*` AI 行为消息
- **THEN** SHALL 显式设置 C++ default 对应的消息 ID 枚举，帧头实参、其它字段与下发时机逐字不变
- **AND THEN** 其余既有构造点的显式设置值与 C++ default SHALL 保持一致

### Requirement: 源码锁 SHALL 覆盖全量对齐与显式设置

定向测试 SHALL 读取两侧 proto 与 12 个构造点源码，以真红验证「删除任一 default 或去掉任一显式设置即失败」。

#### Scenario: 回退真红

- **WHEN** 任一消息 ID 字段的 default 被删除或写错，或任一构造点不再显式设置消息 ID
- **THEN** 源码锁 SHALL 失败并指出具体 proto / 字段 / 构造点
- **AND THEN** `mvn test`（8 模块）与 `python scripts/ci/check_all.py` 12 步 SHALL 全绿

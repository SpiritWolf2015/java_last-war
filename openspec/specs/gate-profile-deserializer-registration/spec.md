# gate-profile-deserializer-registration Specification

## Purpose

保证 GC→GS→CS 的改名与改头像消息在 Gate 侧有对应反序列化登记，使转发白名单与解析配置一致、`checkMissingDeserializers` 启动自检通过。

## Requirements

### Requirement: GC 改名与改头像消息 SHALL 在 Gate 侧有反序列化登记

8286 与 8500 SHALL 各有一条 `@MessageDeserializer`，消息类型与 CS 侧 `parseFrom` 一致、模块为 `gate-server`，SHALL NOT 因缺登记触发启动自检失败。

#### Scenario: 登记与转发白名单一致

- **WHEN** 检查 `GateServerDeserializerConfig` 与 `CentralMessageForwarder` 的声明
- **THEN** SHALL 存在 8286 → `GCToCS.ChangeNickName` 与 8500 → `GCToCS.AskChangeheaderId` 两条登记，`module` 均为 `gate-server`
- **AND THEN** `@GcForward` 白名单 SHALL 恰含一次 8286 与一次 8500，且源码锁 SHALL 以真红验证任一登记被删除即失败

### Requirement: 启动自检 SHALL 通过 GateServer 阶段

补齐登记后 all-in-one 的 GateServer SHALL 通过 `checkMissingDeserializers` 并继续编排，SHALL NOT 出现 8286 / 8500 的 `[CONFIG ERROR]`。

#### Scenario: 单进程启动

- **WHEN** 以 `ALL_IN_ONE` 启动并等待编排推进到后续服
- **THEN** 40001 SHALL 完成 bind，日志 SHALL 出现 `Starting GateServer on port: 40001` 且 SHALL NOT 含 `handler=MatchMessageForwarder msgId=8286` / `msgId=8500` 的缺登记报错，按精确 pid 停止后不残留进程
- **AND THEN** 编排后续阶段暴露的范围外自检缺口 SHALL 另开 change 登记，`mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步与 `openspec validate` SHALL 全绿

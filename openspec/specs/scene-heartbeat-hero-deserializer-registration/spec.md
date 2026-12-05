# scene-heartbeat-hero-deserializer-registration Specification

## Purpose

保证 SceneServer 自身注册的心跳与选英雄 handler 有本服模块内的反序列化登记，
使各服的 `checkMissingDeserializers` 自检通过、all-in-one 能完成编排。

## Requirements

### Requirement: SceneServer 自身注册的 handler SHALL 有对应反序列化登记

16385、16505、16506 SHALL 各有 `scene-server` 模块的 `@MessageDeserializer`，消息类型与 handler 的实际期望一致，SHALL NOT 因登记缺失触发启动自检失败。

#### Scenario: 三条登记与消息类型

- **WHEN** 检查 `SceneServerDeserializerConfig` 与 `MessageDeserializerScanner`
- **THEN** SHALL 存在 16385 → `GSToSS.AskPing`、16505 → `GCToSS.TrySeleceHero`、16506 → `GCToSS.SelectHero` 三条登记，`module` 均为 `scene-server`，且按模块可查
- **AND THEN** 源码锁 SHALL 以真红验证任一登记被删除即失败，文件头注释 SHALL NOT 再宣称这些登记已被注释掉

### Requirement: all-in-one SHALL 完成编排并起齐 5 服

补齐登记后启动自检 SHALL 通过，5 个业务端口 SHALL 全部就绪。

#### Scenario: 单进程启动

- **WHEN** 以 `ALL_IN_ONE` 启动并等待编排完成
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 全部 OPEN，且日志 SHALL NOT 含 `Missing deserializers at startup` 或 `[CONFIG ERROR]`，按精确 pid 停止后不残留进程
- **AND THEN** `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步与 `openspec validate` SHALL 全绿

# ss-cfg-deserializer-registration Specification

## Purpose
TBD - created by archiving change fix-robot-ai-cfg-deserializer. Update Purpose after archive.
## Requirements
### Requirement: SceneServer SHALL 为每条 CSToSS 配置下发消息显式登记反序列化器
对每一个注册到 SceneServer 的 `CSToSS.Notify*CfgList` handler，`SceneServerDeserializerConfig` SHALL 存在对应的 `@MessageDeserializer` 条目（`messageId` + `messageType` + `name`）；handler 内部自带的 `byte[] -> parseFrom` 兜底分支 SHALL NOT 被视为登记缺失的替代。

#### Scenario: 配置消息全部登记后启动无 CONFIG ERROR
- **WHEN** 启动包含 SceneServer 的进程（all-in-one 或独立 scene-server）
- **THEN** 启动日志 SHALL NOT 出现任何 `[CONFIG ERROR] ... NO Deserializer found`，覆盖 msgId 16393 / 16394 / 16395 / 16396 / 16404–16420 / 16426

#### Scenario: RobotAI 与 RobotPath 配置经注册表反序列化后结果不变
- **WHEN** CentralServer 扇出 `NotifyRobotAICfgList`(16417) 与 `NotifyRobotAIPathCfgList`(16419)
- **THEN** `RobotAiConfigManager` SHALL 打印 `Load RobotAICfg: ok=609 bad=0 total=609` 与 `Load RobotAIPathCfg: ok=197 bad=0 total=197`，与登记补齐前一致

#### Scenario: 新增配置 handler 时同批次登记
- **WHEN** 后续为 SceneServer 新增 `CSToSS.Notify*` handler
- **THEN** SHALL 同批次在 `SceneServerDeserializerConfig` 补 `@MessageDeserializer`；否则 `checkMissingDeserializers()` SHALL 报 `[CONFIG ERROR]`


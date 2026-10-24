## Context

`common/.../handler/MessageHandlerManager` 启动时会跑 `checkMissingDeserializers()`：
凡是注册了 handler 却没有登记反序列化器的 msgId，都打 `[CONFIG ERROR]`。
反序列化器由 `MessageDeserializerScanner` 从各模块 `*DeserializerConfig` 类上的
`@MessageDeserializer` 注解收集，按 `(messageId)` 索引。

SceneServer 的登记表 `SceneServerDeserializerConfig` 里，CSToSS 配置类消息覆盖了
16393 / 16394 / 16396 / 16404 / 16405–16412 / 16413 / 16414 / 16415 / 16416 / 16418 / 16420，
缺口恰好是 16417 与 16419——即 `port-cs-ss-config-and-hero` 最后一次补登记表时遗漏的两条。

两条消息在 proto 中均已定义（`CSToSS.proto`），handler 与 `RobotAiConfigManager` 也均已就位，
所以本变更是纯登记补齐，不涉及协议、编解码或业务改动。

## Goals / Non-Goals

**Goals：**
- 消除启动时 16417 / 16419 的 `[CONFIG ERROR]`。
- 让这两条消息与其它 14 条配置消息走同一条反序列化链路（入站即得到 protobuf 对象）。

**Non-Goals：**
- 不改 `RobotAiConfigManager` 的解析结果（609 / 197 条须保持不变）。
- 不改 `CsCfgCodecs` 的字节布局。
- 不删除 handler 内的 `byte[]` 兜底分支（保留作防御）。
- 不调整 `checkMissingDeserializers()` 的判定逻辑。

## Decisions

**决策 1：只补登记，不改 handler 的兜底分支。**
理由：兜底分支是防御性代码，对未知来源的 `byte[]` 仍有价值；删除它会让改动面变大且无收益。
登记补齐后入站应走注册表，兜底分支自然不再被触发。

**决策 2：反序列化器命名与其它配置消息保持一致（`NotifyXxxCfgListDeserializer`）。**
理由：`MessageDeserializerScanner` 用 name 做去重与日志标识，保持命名一致便于日志检索。

**决策 3：不改 `module` 属性，沿用 `"scene-server"`。**
理由：与同文件既有条目一致。

## Risks / Trade-offs

- **风险**：登记后消息改由注册表反序列化，若 `NotifyRobotAICfgList` 的 proto 定义与 CS 实际下发
  字节不兼容，会由"handler 内 parseFrom 失败"前移为"入站反序列化失败"，报错位置变化。
  **缓解**：`CsCfgCodecs` 编解码单测与 `RobotAiConfigManager` 加载日志（ok=609 / ok=197）作为验收锚点，
  启动联调须保持这两个数字不变。

## Migration / Rollback

纯新增注解，无数据迁移。回滚即删除两条 `@MessageDeserializer`。

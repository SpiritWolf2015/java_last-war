## Why

`SceneServerDeserializerConfig` 为 CSToSS 的 16 条配置下发消息登记了 `@MessageDeserializer`
（16393/16394/16396、16404–16420），唯独漏掉 16417 与 16419。启动时
`MessageHandlerManager.checkMissingDeserializers()` 因此打印两条 `[CONFIG ERROR]`：

```
[CONFIG ERROR] Handler 'NotifyRobotAICfgListHandler' (ID: 16417, ns: CS) is registered but NO Deserializer found!
[CONFIG ERROR] Handler 'NotifyRobotAIPathCfgListHandler' (ID: 16419, ns: CS) is registered but NO Deserializer found!
```

功能当前并未中断——两个 handler 内部都写了 `message instanceof byte[] bytes -> CSToSS.XXX.parseFrom(bytes)`
兜底分支（`NotifyRobotAICfgListHandler.java:26`、`NotifyRobotAIPathCfgListHandler.java`），
启动时 `RobotAiConfigManager` 仍打印 `Load RobotAICfg: ok=609 bad=0` / `Load RobotAIPathCfg: ok=197 bad=0`。
但这属于"侥幸可用"，有三个实际问题：

1. **启动自检失败**：`[CONFIG ERROR]` 是该自检机制唯一的输出通道，长期挂着会让真正的漏登记被淹没在噪音里；
   而这里恰恰是"handler 已注册但无反序列化器"这一真问题的实例。
2. **走的是兜底分支而非正规链路**：消息以原始 `byte[]` 形式进 handler，绕过了统一反序列化注册表。
   与同批其它 14 条配置消息（均显式登记、进 handler 时已是 protobuf 对象）不一致，
   一旦后续统一反序列化改造或 `byte[]` 在入站侧被提前消费，这两条会静默失效。
3. **口径不一致**：`RobotAICfg` / `RobotAIPathCfg` 是本次 `port-cs-ss-config-and-hero` 新纳入扇出的表，
   漏登记属于该 change 的收尾遗漏，而非历史遗留。

## What Changes

- `scene-server/.../config/SceneServerDeserializerConfig.java` 补两条 `@MessageDeserializer`：
  - 16417 `eMsgToSSFromCS_NotifyRobotAICfgList_VALUE` → `CSToSS.NotifyRobotAICfgList.class`，name `NotifyRobotAICfgListDeserializer`
  - 16419 `eMsgToSSFromCS_NotifyRobotAIPathCfgList_VALUE` → `CSToSS.NotifyRobotAIPathCfgList.class`，name `NotifyRobotAIPathCfgListDeserializer`
- 保留两个 handler 内的 `byte[]` 兜底分支（防御性，不改），但入站路径改为由注册表反序列化。
- 不改动 `CsCfgCodecs` / `RobotAiConfigManager` 的解析逻辑与字节布局。
- 不改动 `MessageHandlerManager.checkMissingDeserializers()` 的行为。

## Capabilities

### New Capabilities

- `ss-cfg-deserializer-registration`：SceneServer 对 CSToSS 配置下发消息的显式反序列化登记约束——
  每条已注册 handler 的配置消息 SHALL 有对应 `@MessageDeserializer`，handler 内的 `byte[]` 兜底
  不得作为登记缺失的替代。

### Modified Capabilities

（无。）

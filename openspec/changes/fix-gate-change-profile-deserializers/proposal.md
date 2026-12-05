# Proposal（补齐 Gate 侧改名/改头像消息的反序列化登记）

## Why

启动 `all-in-one` 到 `GateServer` 阶段失败：

```
[CONFIG ERROR] Handler registered but NO Deserializer found:
  handler=MatchMessageForwarder msgId=8286 ns=GC
  handler=MatchMessageForwarder msgId=8500 ns=GC
IllegalStateException: Missing deserializers at startup: 2 handler(s) without deserializer
```

上一个 change `port-login-profile-completion` 给
`gate-server/.../handler/CentralMessageForwarder.java:37-38` 的 `@GcForward` 补了
8286（`AskChangeNickName`）与 8500（`AskChangeheaderId`），并同步了 CS 侧
`ReportGCMsgHandler` 的解析分支，但漏了 `GateServerDeserializerConfig` 的
`@MessageDeserializer` 登记。`MessageHandlerManager.checkMissingDeserializers` 在启动时
校验每个 handler 的 msgId 必须有反序列化器，于是硬性失败。

## What Changes

- `GateServerDeserializerConfig` 补两条 `@MessageDeserializer`：
  8286 → `GCToCS.ChangeNickName`、8500 → `GCToCS.AskChangeheaderId`，模块均为 `gate-server`。
  消息类型与 CS 侧 `ReportGCMsgHandler` 的 `parseFrom` 一致。
- 新增定向测试/源码锁：锁定注解存在、`messageId`、`messageType`、`module` 与
  `@GcForward` 白名单一致，删除任一条即真红。
- 不改转发白名单、CS 侧解析、proto、线格式与任何业务代码。

## Capabilities

### New Capabilities
- `gate-profile-deserializer-registration`：GC→GS→CS 的改名/改头像消息 SHALL 在
  Gate 侧有对应反序列化登记，保证启动自检通过。

## Impact

- 改动面：`gate-server` 1 个配置类、1 个新增测试，以及 openspec 产物。
- 需重新 build 后启动实测，验收口径是 `checkMissingDeserializers` 无报错且 5 个业务端口全开。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。

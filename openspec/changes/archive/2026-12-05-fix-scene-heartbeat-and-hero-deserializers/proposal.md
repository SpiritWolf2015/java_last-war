# Proposal（补齐 SceneServer 的心跳与选英雄反序列化登记）

## Why

`all-in-one` 编排推进到 `SceneServer` 后仍报：

```
[CONFIG ERROR] Handler registered but NO Deserializer found:
  handler=GsToSsHeartbeatHandler msgId=16385 ns=GS
  handler=AskTrySelectHeroHandler msgId=16505 ns=GC
  handler=AskSelectHeroHandler msgId=16506 ns=GC
IllegalStateException: Missing deserializers at startup: 3 handler(s) without deserializer
```

根因不是"漏写"，而是 `SceneServerDeserializerConfig` 开头有一个整块注释掉的注解区，
把 `AskPingSS`(16385)、`AskEnterBattle`(16386)、`TrySelectHero`(16505)、
`SelectHero`(16506) 四条登记一并注释，理由是"避免 AllInOne 下 Overriding 警告，
它们已在 GateServerDeserializerConfig 注册"。但每服的 `MessageDeserializerScanner`
由各自的 config 集合构造，SceneServer 侧看不到 Gate 侧登记；
`MessageHandlerManager.checkMissingDeserializers` 又是硬门禁，于是启动失败。

## What Changes

- 在 `SceneServerDeserializerConfig` 补 3 条 `@MessageDeserializer`，类型按 scene 侧
  handler 的实际期望：16385 → `GSToSS.AskPing`（GS→SS 心跳）、
  16505 → `GCToSS.TrySeleceHero`、16506 → `GCToSS.SelectHero`，模块均为 `scene-server`。
- 订正文件头注释与注释掉的注解区，避免「注释描述 A、代码做 B」。
- 新增定向测试/源码锁：锁定三条注解的 `messageId` / `messageType` / `module` 与
  `MessageDeserializerScanner` 按模块可查，删除任一条即真红。
- 不改 handler、转发白名单、proto、线格式与任何业务逻辑。

## Capabilities

### New Capabilities
- `scene-heartbeat-hero-deserializer-registration`：场景服自身注册的 3 个 handler
  SHALL 有对应的反序列化登记，保证启动自检通过并起齐 5 服。

## Impact

- 改动面：`scene-server` 1 个配置类、1 个新增测试，以及 openspec 产物。
- 需重新 build 后启动实测，验收口径是 `checkMissingDeserializers` 无报错且
  5 个业务端口全部 OPEN。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。

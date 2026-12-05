# Design（2026-12-05 · 补齐 SceneServer 心跳与选英雄反序列化登记）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 根因 | `SceneServerDeserializerConfig.java:9-40` 的 `/* ... */` 注释块把 4 条 `@MessageDeserializer` 一并注释；文件头注释称"为避免 AllInOne 下 Overriding 警告，它们已在 GateServerDeserializerConfig 注册" |
| 配置现状 | 全文件 35 处 `@MessageDeserializer` 字样，其中 4 处在注释块内；生效约 31 条；`SceneProcessGraphEntry` 的 `ProcessGraphEntry:161` 只贡献 `new SceneServerDeserializerConfig()` |
| scanner 装配 | `SceneRuntimeBootstrap:257-260` 用 `List.of(new CommonDeserializerConfigContribution(), graphEntry)` 构造 `ExplicitDeserializerConfigCollection`，再由它建 `MessageDeserializerScanner`；启动日志 `2 configs, 33 declared, 33 global, 2 modules` |
| 门禁 | `MessageHandlerManager.checkMissingDeserializers`（`:308-336`）先查 `getDeserializer(msgId)` 全局索引，再按 `scene-server` 模块查 `getDeserializer(msgId, moduleName)`；两者皆 null 即报错 |
| 注册机制 | `MessageDeserializerScanner.registerInternal` 写入 global 与 byModule 两级索引，重复 msgId 覆盖并告警；运行时 `MessageDeserializerFactory` 走 `MessageDeserializerRegistry.getDeserializer(module, messageId)` 按模块取用 |
| 16385 冲突 | 4 个 proto 各自定义 16385：`GSToSS.eMsgToSSFromGS_AskPing`、`GCToSS.eMsgToGSToSSFromGC_AskPingSS`、`CSToSS.eMsgToSSFromCS_AskPingRet` 等；`GateServerDeserializerConfig:78` 已登记 `GCToSS.AskPingSS`，但不在 scene 的 config 集合里 |
| 3 个 handler | `GsToSsHeartbeatHandler`（peer=GS，`GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE`，`HeartbeatTime.extract(message, GSToSS.AskPing.getDefaultInstance())`）；`AskTrySelectHeroHandler`（`GCToSS.TrySeleceHero`）；`AskSelectHeroHandler`（`GCToSS.SelectHero`） |
| 消息结构 | `GSToSS.proto:23-27` `message AskPing`（`mgsid` + `int64 time`）；`GCToSS.proto:90-94` `message AskPingSS`（`msgnum` + `int64 time`）；`GCToSS.proto:40-41` 的 `AskTrySelectHero = 16505` / `AskSelectHero = 16506` |
| 手动解析 | `AskPingSS`、`AskEnterBattle` 由 GS 通过 `ReportGCMsg` 转发，在 `SceneReportGCMsgHandler` 手动反序列化，scene 侧无对应 `@MessageHandler`，无需登记 |
| 启动方式 | `python scripts/lastwar.py run` 前台执行 `all-in-one-1.0.0-exec.jar --mode=ALL_IN_ONE`；需 JDK 21 与 Nacos 8848；5 个端口 31001/40001/50001/60001/7001 |

## 决策

### D1 · 按 scene 侧 handler 的实际类型补 3 条登记

在 `SceneServerDeserializerConfig` 追加 3 条 `@MessageDeserializer`：

| msgId | 枚举 | 消息类型 | name |
|---|---|---|---|
| 16385 | `GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE` | `GSToSS.AskPing` | `GsToSsAskPingDeserializer` |
| 16505 | `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE` | `GCToSS.TrySeleceHero` | `AskTrySelectHeroDeserializer` |
| 16506 | `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE` | `GCToSS.SelectHero` | `AskSelectHeroDeserializer` |

16385 选 `GSToSS.AskPing` 而非注释块里的 `GCToSS.AskPingSS`：报错的 handler peer 是 GS、
`HeartbeatTime.extract` 的期望类型也是 `GSToSS.AskPing`；两者字段虽同构，但按模块取用时应
给 scene-server 正确的类型。`AskPingSS` / `AskEnterBattle` 仍不登记（由 ReportGCMsg 手动解析）。

### D2 · 订正注释

文件头注释与注释块会误导后续维护者，SHALL 改为准确描述：哪些由 ReportGCMsg 手动解析故不登记，
哪些因 scene 自身注册 handler 而必须登记；删除被注释掉的注解区。

### D3 · 源码锁与验收

1. 新增定向测试，按 `getAnnotationsByType(MessageDeserializer.class)` 断言三条注解的
   `messageId` / `messageType` / `module` / `name`，并用 `MessageDeserializerScanner` 按模块查；
   删除任一登记即真红。
2. `python scripts/lastwar.py build` 重新生成 exec jar。
3. 带超时启动 `all-in-one` 并轮询 5 个端口：SHALL 全部 OPEN，
   SHALL NOT 出现 `Missing deserializers at startup` 或 `[CONFIG ERROR]`；按精确 pid 停止。
4. `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、`openspec validate` 全绿。

## Risks / Trade-offs

- **[Overriding 警告]** 补登记后 scene 的 scanner 内不应出现同 msgId 覆盖；若出现，
  需按模块分表核对 `CommonDeserializerConfigContribution` 的内容，而不是回退到注释掉登记。
- **[16385 多方向]** 4 个 proto 复用 16385，路由靠 `(namespace, msgId)` 分表；
  本轮只补 scene-server 模块的 GS 方向登记，SHALL NOT 改其它模块的登记或分派表。
- **[范围]** 若启动实测再暴露新的自检缺口，另开 change 登记，不静默扩范围。

## 实施复核（2026-12-05 · 收尾前）

- `SceneServerDeserializerConfig` 删除被注释掉的注解区，订正文件头注释，并追加 3 条
  `@MessageDeserializer`：16385 → `GSToSS.AskPing`、16505 → `GCToSS.TrySeleceHero`、
  16506 → `GCToSS.SelectHero`，模块均为 `scene-server`；补 `GCToSS` import。
- 新增 `SceneHeartbeatHeroDeserializerContractTest`（5 例）：三条注解的
  `messageId` / `messageType` / `module` / `name`、`MessageDeserializerScanner` 按模块可查、
  源码不含旧注释块标记。实测真红：临时删掉 16505 注解块后 `Tests run: 5, Failures: 2`，
  恢复后复跑全绿。
- `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` 全 8 模块 BUILD SUCCESS。
- 启动实测：带超时启动 `all-in-one-1.0.0-exec.jar` 并轮询端口，
  **31001 / 40001 / 50001 / 60001 / 7001 全部 OPEN**；日志中 `[CONFIG ERROR]` /
  `Missing deserializers at startup` / `Unrecognized format specifier` /
  `NoClassDefFoundError` / `Exception in thread` 均为 0，且无 16385 的
  `Overriding deserializer` 警告（D1 的模块分表判定成立）。按精确 pid 停止后端口全释放。
- 验证：`mvn test`（8 模块）exit=0、`check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` 154 passed 0 failed。

## 架构原则对照

- 路由唯一归属：按 `(namespace, msgId)` 与模块分表，不改任何消息 ID 归属。
- 冻结线格式：proto 与线格式零改动。

# Design（2026-12-05 · 补齐 Gate 侧改名/改头像反序列化登记）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 现状 | `GateServerDeserializerConfig.java` 共 252 行，声明式 `@MessageDeserializer` 注解，无 8286 / 8500 条目；类实现 `DeserializerConfigSource` |
| 门禁 | `MessageHandlerManager.checkMissingDeserializers`（`common/.../MessageHandlerManager.java:308-336`）遍历 `handlersByPeer`，`scanner.getDeserializer(msgId)` 与按模块名再查都为 null 即报错；gate 的模块名是 `gate-server` |
| 扫描机制 | `MessageDeserializerScanner` 构造期从显式 `DeserializerConfigSource` 集合读注解，生成只读索引；SHALL NOT 运行时扫描容器 |
| 白名单 | `CentralMessageForwarder.java:37-38` 的 `@GcForward(msgIds=...)` 含 `8286,  // eMsgToGSToCSFromGC_AskChangeNickName` 与 `8500,  // eMsgToGSToCSFromGC_AskChangeheaderId` |
| 枚举与消息 | `common/src/main/proto/GCToCS.proto:67` `eMsgToGSToCSFromGC_AskChangeNickName = 8286`；`:73` `eMsgToGSToCSFromGC_AskChangeheaderId = 8500`；`:135-139` `message AskChangeheaderId`、`:142-146` `message ChangeNickName` |
| CS 侧解析 | `ReportGCMsgHandler.handleChangeNickName`（`:142-149`）用 `GCToCS.ChangeNickName.parseFrom`；`handleChangeHeaderId`（`:151-158`）用 `GCToCS.AskChangeheaderId.parseFrom` |
| 现有源码锁 | `GuideBattleForwardingContractTest` 用 `getAnnotationsByType(MessageDeserializer.class)` 断言 8240 的 `messageId` / `messageType` / `module`，可复用同一模式 |
| 已覆盖缺口 | change 2 的 `UserProfileCompletionTest.routingAndNoFallbackSourceLock` 只锁了 `@GcForward` 的 `8286,` / `8500,`，未锁反序列化登记 |
| 启动方式 | `python scripts/lastwar.py run` 前台执行 `all-in-one-1.0.0-exec.jar --mode=ALL_IN_ONE`；需 JDK 21 与 Nacos 8848；5 个端口 31001/40001/50001/60001/7001 |

## 决策

### D1 · 只补声明式注解

在 `GateServerDeserializerConfig` 追加两条 `@MessageDeserializer`，`module="gate-server"`，
`messageType` 与 CS 侧 `parseFrom` 完全一致，`name` 沿用现有命名风格
（`ChangeNickNameDeserializer` / `AskChangeheaderIdDeserializer`）。
SHALL NOT 新增反序列化器实现类、SHALL NOT 改 `@GcForward` 或 CS 侧分支。

### D2 · 源码锁

新增定向测试，按 `GuideBattleForwardingContractTest` 的模式断言两条注解的
`messageId` / `messageType` / `module`，并交叉断言 `@GcForward` 白名单恰含一次，
任一侧回退即真红。

### D3 · 验收口径

1. `python scripts/lastwar.py build` 重新生成 exec jar。
2. 带超时启动 `all-in-one`：SHALL NOT 出现 8286 / 8500 的缺登记报错，
   GateServer SHALL bind 40001 并继续编排；按精确 pid 停止、无残留端口。
3. `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、`openspec validate` 全绿。

## Risks / Trade-offs

- **[启动时序]** 5 服按依赖图顺序启动，端口全开需要足够等待时间；验收用带超时的
  启动实测而不是静态推断。
- **[范围]** 只补两个登记，不处理其它潜在的 `@GcForward` 与反序列化器不一致项；
  若启动实测暴露新的自检错误，另开 change 登记。

## 实施复核（2026-12-05 · 收尾前）

- `GateServerDeserializerConfig` 末尾追加两条 `@MessageDeserializer`：
  8286 → `GCToCS.ChangeNickName`（`ChangeNickNameDeserializer`）、
  8500 → `GCToCS.AskChangeheaderId`（`AskChangeheaderIdDeserializer`），模块均为 `gate-server`。
  消息类型与 `ReportGCMsgHandler` 的 `parseFrom` 逐字一致。
- 新增 `GateProfileDeserializerContractTest`（4 例）：注解的 `messageId` / `messageType` /
  `module` / `name`、`MessageDeserializerScanner` 按模块可查、`@GcForward` 白名单恰含一次。
  实测真红：临时删掉 8286 注解块后 `Tests run: 4, Failures: 2`，恢复后复跑全绿。
- `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` 全 8 模块 BUILD SUCCESS。
- 启动实测：带超时启动 `all-in-one-1.0.0-exec.jar`，日志出现
  `Starting GateServer on port: 40001` 并继续进入 `Starting SceneServer on port: 50001`，
  8286 / 8500 的 `[CONFIG ERROR]` 为 0；`Unrecognized format specifier` /
  `NoClassDefFoundError` / `Exception in thread` 均为 0。按精确 pid 停止后端口无残留。
- 验证：`mvn test`（8 模块）exit=0、`check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` 153 passed 0 failed。
- 验收口径据实订正：本轮只保证 GateServer 阶段通过，「5 个端口全 OPEN」不作为本轮判定，
  原因见下。

### 越界发现（范围外，仅登记不改）

编排推进到 `SceneServer` 后仍报 `Missing deserializers at startup: 3 handler(s)`，
明细均为 scene-server 的 handler，与 8286 / 8500 无关：

| handler | msgId | ns |
|---|---|---|
| `GsToSsHeartbeatHandler` | 16385 | GS |
| `AskTrySelectHeroHandler` | 16505 | GC |
| `AskSelectHeroHandler` | 16506 | GC |

按 design D3 / Risks 的裁定，SHALL 另开 change 处理，本轮不静默扩范围。

## 架构原则对照

- 路由唯一归属：`@GcForward` 白名单与反序列化登记一一对应，不改任何消息 ID 归属。
- 冻结线格式：proto 与线格式零改动。

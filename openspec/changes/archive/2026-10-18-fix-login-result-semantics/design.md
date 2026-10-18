## Context

LoginServer 是客户端登录链路的第一跳：Unity 客户端（`NetworkManager.ServerType.LoginServer`）连 30001，发送 40961 `GCToLS.AskLogin`，等待 LS 回包后进入选服/连 Gate 流程。

当前状态（Java 版 `LoginMessageHandler`）：
- 认证成功时先发 512 `LSToGC.LoginResult`（`result = userId`），再异步发 513 `LSToGC.ServerBSAddr`；
- 认证失败时发 512（`result = -1` / `-2`）；
- `ServerBSAddr.ServerInfo.ServerState` 固定填 `1`。

C++ 原件语义（`cpp_lastwar/LoginServer`）：512 只在 `PostMsgToGC_NotifyLoginFail` 中发出，成功路径只有 `PostMsgToGC_NotifyServerList`（513）。客户端 `OnNetMsg_NotifySdkLoginResult` 无条件调用 `LoginCtrl.LoginFail()`，所以"成功也发 512"在客户端必然被判成失败。

约束：
- 只改服务端。客户端是已出包的 Unity 工程，其行为（不检查 `result`、无条件 `LoginFail`）视为既定事实。
- 不改动 `common/src/main/proto/LSToGC.proto`，消息结构不变。
- Nacos 服务发现（`awaitTcpReadyInstances` 等 `tcpReady` 门禁）属于既定架构，本次不动。

## Goals / Non-Goals

**Goals:**
- 让 Java 登录服的 512 / 513 下发时机与字段语义与 C++ 原件一致。
- 消除"认证成功却弹重新登录面板"的登录阻断问题。
- 让 BS 服务器列表的状态字段在客户端显示为正常（Fluent）。
- 把这套语义固化为 spec，供后续移植与回归参照。

**Non-Goals:**
- 不修改 Unity 客户端（即使其 `LoginFail` 判定本身不完善）。
- 不调整 `AuthService` 的认证策略（自动建用户/恒成功）— 那是另一条改进线。
- 不改动 Nacos 等待逻辑与超时配置。
- 不重构 `LoginMessageHandler` 的结构或引入新的返回码枚举体系到 proto 中。

## Decisions

**决策 1：成功路径直接删除 `sendLoginResult` 调用，而不是改成发 `result = 0`。**
理由：客户端 `OnNetMsg_NotifySdkLoginResult` 不读 `result`，发 `result = 0` 依然会触发 `LoginFail()`。唯一能让客户端不失败的写法就是不发这条消息，这与 C++ 成功路径"只发 513"完全一致。备选方案"改客户端判 result"被否决，因为客户端不在本次改动范围且已出包。

**决策 2：保留 512 作为失败专用通道，`result` 统一为非 0 错误码常量，不再复用 `userId`。**
理由：协议语义上 512 即"登录失败通知"，`result` 承载错误码。沿用现有非 0 取值（消息类型异常 `-2`、uin 为空 `-1`、认证失败 `-1`）并用具名常量表达，避免在代码里出现裸数字和把内部 `userId` 泄漏到协议字段。当前 `AuthService` 恒返回成功，认证失败分支实际不可达，但保留该分支以对齐 C++ 语义。

**决策 3：`ServerState` 由 `1` 改为 `0`。**
理由：客户端 `SelectServerData.ServerState` 枚举为 `Fluent=0 / Busy=1 / HouseFull=2`，C++ 侧干脆不设置该字段（proto2 默认 0）。填 `1` 会让所有服务器显示为"繁忙"。改 `0` 而不是删掉 `setServerState`，是为了让语义显式可读（Java proto2 生成的 `ServerState` 默认值同为 0，显式写出可防回归）。

**决策 4：新增 capability `login-result-protocol` 而非修改现有 spec。**
理由：`openspec/specs/` 现有 19 个 capability 全部是 sight / 广播相关，没有登录链路的契约。本次是首次把 LS→GC 登录协议语义写成 spec，属于新 capability。

## Risks / Trade-offs

- **[风险] 客户端可能依赖 512 做成功确认** →  mitigation：已核对客户端全部代码，512 唯一处理点是 `OnNetMsg_NotifySdkLoginResult`（无条件 `LoginFail`），无任何"收到 512 即成功"的依赖；C++ 服从不发 512 也能正常进战斗，反向证明 512 非必需。
- **[风险] 后续若需要在成功时回传 userId / token 给客户端，通道缺失** → mitigation：届时应扩展 513 或新增专用消息，而不是复活"成功发 512"这种与客户端冲突的写法；本 spec 会明令禁止该写法。
- **[风险] `robot-client` 若模拟客户端等待 512** → mitigation：已 grep 确认 Java 侧无 512 消费方；如后续机器人需要失败判定，按本 spec 的失败语义对接。
- **[Trade-off] 认证失败分支目前不可达**（`AuthService` 恒成功），改动无法被现有测试覆盖 → 靠 spec 场景 + 编译验证 + 客户端实登验证兜底。

## Migration Plan

1. 修改 `LoginMessageHandler.java`（成功路径删 512、失败路径用具名错误码常量、`ServerState = 0`）。
2. `mvn -pl login-server -am compile -DskipTests` 编译验证。
3. 客户端实登验证：登录后不再弹"请重新登录"，服务器列表状态显示为正常，可进入后续 Gate/BS 流程。
4. 回滚：单文件改动，`git revert` 或直接还原该文件即可，无数据迁移、无配置变更。

## Open Questions

- 是否需要把 `-1 / -2` 换成与 C++ `eEC_*` 对齐的正数错误码体系？本次沿用现有取值，若后续要做错误提示文案映射（`MsgCfg.xml`）再单开变更。
## Why

C++ 登录服（cpp_lastwar/LoginServer）中，`eMsgToGCFromLS_NotifyLoginResult`(512) 是**登录失败专用**消息：只有 `PostMsgToGC_NotifyLoginFail()` 会发它（`SdkConnector.cpp:718`，仅被失败分支 `:621` 调用），登录成功只下发 `eMsgToGCFromLS_NotifyServerBSAddr`(513)（`SdkConnector.cpp:613` → `:703`）。

Java 版 `LoginMessageHandler` 在**成功路径也下发了 512**（`LoginMessageHandler.java:94`），并且把 `userId`（100001 起）当成 `result` 字段值。Unity 客户端 `OnNetMsg_NotifySdkLoginResult()`（`CGLCtrl_GameLogic_MsgHandler.cs:1091`）**不检查 result、无条件**调用 `LoginCtrl.LoginFail()`，广播 `eGameEvent_LoginFail` 后 `LoginWindow.ShowLoginFail()` 打开"重新登录"面板。结果：连 Java 登录服时账号认证明明成功，却立刻弹出"登录失败，请重新登录"；连 C++ 服则完全正常（C++ 从不发 512）。

同处还有一个字段语义错误：`ServerBSAddr.ServerInfo.ServerState` 填 `1` 并注释"正常状态"，但客户端枚举是 `Fluent=0 / Busy=1 / HouseFull=2`（`SelectServerData.cs:13`），服务器列表会被显示成"繁忙"。

## What Changes

- 登录**成功**路径不再下发 512，只下发 513（ServerBSAddr），对齐 C++ 协议语义。
- 512 只在认证失败时下发，且 `result` 填非 0 的错误码语义值，不再复用 `userId`。
- `ServerBSAddr.ServerInfo.ServerState` 由 `1` 改为 `0`（Fluent / 正常）。
- 为上述语义新增 spec capability `login-result-protocol`，作为后续回归与移植的契约。

## Capabilities

### New Capabilities

- `login-result-protocol`: LoginServer → 客户端 的登录结果（512 `LoginResult`）与 BS 地址列表（513 `ServerBSAddr`）的下发时机、字段语义与错误码约定。

### Modified Capabilities

（无。现有 `openspec/specs/` 下均为 sight / 广播相关 capability，本次不涉及。）

## Impact

- `login-server/src/main/java/com/gzc/just/play/last/war/loginserver/handler/LoginMessageHandler.java`（唯一改动文件）。
- 行为影响：Unity 客户端登录流程（客户端代码不改，靠协议语义对齐修复）；`robot-client` 若依赖 512 需按新语义调整（当前未见依赖）。
- 无新增依赖、无 proto 文件改动（消息结构不变，仅下发时机与字段取值改变）。
- 回归验证：login-server 无单测，需 `mvn -pl login-server -am compile` 编译验证 + 客户端实际登录验证。
## 1. 修正 LoginResult(512) 下发时机与取值

- [x] 1.1 在 `LoginMessageHandler` 中定义具名非 0 错误码常量（`RESULT_INVALID_MESSAGE = -2`、`RESULT_EMPTY_UIN = -1`、`RESULT_AUTH_FAILED = -1`），替换 `handle()` 中的裸数字
- [x] 1.2 删除成功路径（`LoginMessageHandler.java:94`）的 `sendLoginResult(ctx, userId.intValue())` 调用，成功时只保留 userId 通道属性设置、成功日志与 513 下发
- [x] 1.3 在 `sendLoginResult` 上补充注释/约束：仅登录失败时调用，`result` 必须为非 0 错误码，禁止传入 userId 或 0

## 2. 修正 ServerBSAddr 状态字段语义

- [x] 2.1 将 `sendServerBSAddr()` 中 `serverInfo.setServerState(1)` 改为 `setServerState(0)`，并把注释改为「0 = Fluent(正常)，客户端 `SelectServerData.ServerState` 枚举」

## 3. 验证

- [x] 3.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn -pl login-server -am compile -DskipTests` 编译通过
- [x] 3.2 客户端实登验证：登录后不再弹出"请重新登录"面板，服务器列表状态显示为正常（非繁忙）

## 4. 收尾

- [x] 4.1 变更归档（`/opsx:archive`），把 `login-result-protocol` 合入 `openspec/specs/`
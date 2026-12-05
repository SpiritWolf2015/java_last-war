# Proposal（全量对齐协议消息 ID 默认值）

## Why

上一轮 `fix-match-matcher-count-msgid` 只补了 `GSToGC.BattleMatcherCount.msgid` 一处
`[default = ...]`，并在 spec 里显式留下「本轮 SHALL NOT 全量补齐其它 proto 字段的缺失 default」
的范围约束。随后全库实测确认：C++ `ThirdFunc/ProtoFile/` 与 Java `common/src/main/proto/`
各 26 个 proto、1619 个字段逐文件一致，但 C++ 有 410 处 `[default = ...]`、Java 只有 2 处，
**408 处全部是「C++ 有、Java 无」的单向偏差**，且全部落在 `msgid` / `msgnum` / `mgsid`
三个消息 ID 字段上（`MsgID` / `MsgNum` / `MsgId` 三种枚举）。

proto2 optional enum 不写 default 时取枚举首值（各方向自己的 `eMsgTo..._Begin`），
401 处与 C++ 期望值不同。目前未出现新的运行时断链，是因为 Java 按帧头 msgId 分派、
189 个构造点里 177 个显式 `setMsgid`、Unity 也按帧头 `case` 分派；但一旦有代码按
C++ 习惯用帧体 `msgid()` 作帧头，或开始读帧体 msgid 分派，401 处会立刻断链。
还有 12 个构造点根本不显式 `setMsgid`，帧体 msgid 已落为 Begin 值。

## What Changes

- 26 个 proto 逐字补齐 408 处消息 ID 字段的 `[default = ...]`，与 C++ 原件一致；
  随后 `mvn install -pl common` 重新生成。
- 12 个未显式设置的构造点补 `setMsgid` / `setMsgnum`（按各自 C++ default 的枚举值），
  分布在 `gate-server`（1 处 `GSToGC.AskRet`）与 `scene-server`（11 处 `GCToSS.*` AI 行为）。
- 新增源码锁：全量比对两侧 proto 的 default、锁定 12 个构造点显式设置，回退即 FAIL。
- MODIFY 主 spec `match-matcher-count`，解除上一轮「SHALL NOT 全量补齐」的过时范围约束。

## Capabilities

### New Capabilities
- `proto-msgid-defaults`：协议消息 ID 默认值全量对齐、构造点显式设置与源码锁。

### Modified Capabilities
- `match-matcher-count`：其「源码锁真红」scenario 的旧范围约束随本轮解除。

## Impact

- 改动面：26 个 `.proto`、`gate-server` 1 个 `.java`、`scene-server` 11 个 `.java`、
  1 个新增源码锁测试、知识库与 openspec 产物。
- 线格式不变：只补 proto2 default 声明与 12 处帧体字段赋值，不改字段结构、
  不改帧头 msgId、不改 `count` / `maxcount` 等其它字段语义与下发时机。
- 需重新生成 protobuf 类并跑 8 模块全量回归 + 12 步门禁；按模块分批验证。
- 仅本地 commit，SHALL NOT `git push`。

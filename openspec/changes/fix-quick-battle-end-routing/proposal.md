## Why

归档 `port-cpp-battle-finish-rules` 时把 tasks 3.3「补 `AskQuickBattleEnd`（16412）GM 快速结束入口」
记为已完成。复核发现**只实现了处理方法，没有接消息路由，该入口从网络不可达**。

```java
// VirtualThreadBattleMessageHandler.java:513
public void handleQuickBattleEnd(Long userId) { ... }   // 实现了，但没人调它
```

全仓 `scene-server/src` 检索 `AskQuickBattleEnd | 16412`，除该方法自身外**零引用**：

- `VirtualThreadBattleMessageProcessor` 无 16412 分支
- `ReportGCMsgHandler` 无 16412 分支
- 唯一另一处 16412 是 `CSToSS.NotifySkillModelSwitchCfgList`（无关）

对照其它战斗消息的接法（如 16395 技能）：`ReportGCMsgHandler#handleUseSkill`（:391）→
`submitPlayerMessageByUser` → `VirtualThreadBattleMessageProcessor` case → handler。
快速结束缺的正是这一段。

C++ 原件：`SSBattleMgr_GCMsg.cpp:285-295` 的 `OnMsgFromGC_AskQuickBattleEnd` 由消息分发进入，
胜者 = 发起者英雄阵营，结束类型 `eBattleEnd_Guide_AskGoHall`。

## What Changes

- 确认 `GCToSS.AskQuickBattleEnd`（16412，`GCToSS.proto:38` / 消息体 :83-87）经 GS `ReportGCMsg`
  封装转发到 SS 的形态，与其它战斗消息保持一致
- 在 `ReportGCMsgHandler` / `VirtualThreadBattleMessageProcessor` 增加 16412 分支，
  路由到 `VirtualThreadBattleMessageHandler#handleQuickBattleEnd`（实现已存在，含"胜者 = 发起者英雄阵营"）
- 补定向测试：消息能从入口走到 `finishBattleById`

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `battle-finish-rules`：新增「GM / 客户端快速结束 SHALL 从网络入口可达」这条需求（既有结束规则本身不变；原 spec 中没有对应需求，故为 ADDED 而非 MODIFIED）

## Impact

- 改 `scene-server/.../battle/handler/` 下的处理器与消息分发（handler 方法本身已实现，无需改）
- 风险低：仅新增一条消息路由；未接前该方法等同死代码
- 回归：`mvn -pl scene-server test`，再 Unity 实测：发 `AskQuickBattleEnd` 能立即收场并弹出结算

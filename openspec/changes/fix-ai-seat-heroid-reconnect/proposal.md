## Why

代码评审（`change-review` WF-3 试点，`battle-hero-variety`）发现并已被对抗验证确认：
**AI 座位在断线重连时，下发的 `heroid` 恒为 0，与同一单位出场的 `obj_type_id` 不一致。**

根因是 Java 侧重连消息的 heroid 完全取自 `BattleUserInfo.characterTypeId`：

```java
// BattleReconnectAssembler.java:87
.setHeroid(info.getCharacterTypeId() != null ? Math.max(0, info.getCharacterTypeId()) : 0)
// :79-82 heroSelected 同样依赖 characterTypeId != null && > 0
```

而 `characterTypeId` **只在玩家主动选英雄路径被回写**（`BattleService.java:253` / `:306` 的
`setCharacterTypeId`）。`battle-hero-variety` 引入的 bootstrap 自动分配
（`BattleHeroTypeAssigner`，`BattleService.java:943-947`）算出 heroTypeId 后只用于出场
（`:1003 setObjTypeId`），**没有回写 `BattleUserInfo.characterTypeId`**。

C++ 侧不存在这个割裂：`SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:235` 的
`pReconnectInfo->set_heroid(m_asBattleUserInfo[i].un32HeroTypeID)` 与出场用的是同一个座位字段；
`ifselected`（`:236`）取 `bIfHeroChoosed`，AI 座位在 `SSBattle.cpp:232/278` 置 TRUE，
因此重连时 heroid 与 ifselected 都不会退化。

proto 契约（`common/src/main/proto/GSToGC.proto:1682-1688`）：
`NotifyReconnectInfo.ReconnectInfo{ heroid = 4; ifselected = 5; }`。

影响面：真人不受影响（选过英雄就有值）；AI 座位重连时 heroid=0、ifselected=false，
客户端若按 heroid 建英雄/头像，会与 `GOAppear` 看到的不一致。仅在断线重连路径触发。

## What Changes

- bootstrap 自动分配出 heroTypeId 后，**回写到对应座位的 `BattleUserInfo.characterTypeId`**
  （真人已选、值 > 0 的不覆盖）
- 回写后 `NotifyReconnectInfo.heroid` / `ifselected` 自动与 `GOAppear` 一致，
  **不改 `BattleReconnectAssembler`**（它读的来源是对的，问题在数据没写回）
- 补定向测试锁住"AI 座位重连能拿到真实 heroid"

## Capabilities

### New Capabilities

- `battle-reconnect-hero-info`：断线重连下发的英雄信息（`heroid` / `ifselected`）
  与出场 `GOAppear.obj_type_id` 的一致性

### Modified Capabilities

（无。`hero-ownership-selection` 只约束"可选英雄与选英雄校验"，不涉及重连下发。）

## Impact

- 改 `scene-server/.../battle/service/BattleService.java`：bootstrap 内 `:951` 调用
  `applyAssignedHeroTypeIds`（定义 `:1164-1180`），位于 `:943-947` 的 assign 之后、
  `:1003` 的 GOAppear `setObjTypeId` 之前，保证两者同源
- 新增/改 `scene-server/src/test/.../battle/entry/BattleHeroTypeAssignerTest.java`
  与重连相关测试（若已存在 `BattleReconnectAssembler` 相关测试则在其上补）
- 附带影响：`BattleService.java:779-781` 结算路径在 `characterTypeId <= 0` 时退化成 `characterId`，
  回写后该路径会拿到真实 heroTypeId（属本修复的连带修正，需确认符合预期）
- 附带影响：`BattleReconnectAssembler.java:39-44` 的 HeroList 回退分支也会读到 AI 座位的新值，
  从 0 变为真实 heroTypeId（同源修正，不改变协议形态）。
- 行为影响：AI 座位重连消息的 `heroid` 由 0 变为真实 heroTypeId，`ifselected` 由 false 变 true
- 风险：AI 不走客户端选人流程，因此 `ifselected=true` 不会导致客户端跳过选人；
  但若将来 AI 也开放客户端选人，需要重新评估该字段语义（本次在 design 里记录）
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、
  `openspec validate --changes`

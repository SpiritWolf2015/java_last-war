# AI 座位英雄类型回写与重连一致性

## 1. Context

`battle-hero-variety` 让 6 个座位拿到互不相同的 heroTypeId，但只在出场（GOAppear）用了，
没有回写 `BattleUserInfo.characterTypeId`，导致重连消息读到的还是空值。

## 2. 决策 1：回写放在 bootstrap，不放在 assigner 内

`BattleHeroTypeAssigner.assign(seed, users)` 保持**纯分配**：不碰 `BattleUserInfo`，
只返回 int[]。这样它可单测、无副作用，也符合 design §8 已锁定的接口契约。
回写由调用方（BattleService bootstrap）在拿到结果后做。

## 3. 决策 2：只回写"本次自动分配出来"的座位

- 真人 `characterTypeId > 0`：保持原值不动（语义是他自己选的，不能被覆盖）
- 其余座位（AI，或真人未选）：写回分配结果
- 分配结果为 0（OB 位或异常）：不写，保持现状

## 4. 决策 3：不改 BattleReconnectAssembler

它读 `characterTypeId` 是正确的（与 C++ 读 `un32HeroTypeID` 同源同理）。
问题在数据没写回，改数据侧而不是改读取侧，避免两处语义分叉。

## 5. 决策 4：ifselected 随 characterTypeId 自然变化（不动 setHeroChoosed，除非检索到直接读它的链路）

`BattleReconnectAssembler.java:79-82` 的 `heroSelected` 判定依赖 `characterTypeId > 0`，
回写后 AI 座位的 `ifselected` 会变成 true。这与 C++ 语义一致——AI 入场即已确定英雄，
不存在"待选"状态。

**遗留注意**：若将来 AI 也开放客户端选人流程，`ifselected=true` 可能被客户端理解为
"已确认选人"从而跳过选人界面。届时需要在 proto 或判定上区分"AI 已定"与"玩家已确认"。
本次不动，记录在案。

## 6. 验证

- 单测：AI 座位（characterTypeId 为 null）在 bootstrap 语义下被写回；
  真人 12345 不被覆盖
- 重连：`BattleReconnectAssembler` 对同一 `BattleUserInfo` 产出的 heroid 与
  GOAppear 的 objTypeId 一致

## 7. 对抗验证（2026-11-26 实证）

C++ 原件只读复核（绝对路径 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

- `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:235`：重连
  `pReconnectInfo->set_heroid(m_asBattleUserInfo[i].un32HeroTypeID)`；
  `:236` `set_ifselected(m_asBattleUserInfo[i].bIfHeroChoosed)`。
- `SceneServer/SSBattleMgr/SSBattle.cpp:226-232`：AI 到达选英雄时间后随机挑选并
  `bIfHeroChoosed = TRUE`；`:269-278`：超时强制指派后同样置 TRUE。
  即进入战斗时所有有效座位（含 AI）的 `bIfHeroChoosed` 均为 TRUE。
- `SceneServer/SSBattleMgr/SSBattle.h:94`：`un32HeroTypeID(0), bIfHeroChoosed(FALSE)` 初值。

结论：Java 侧重连判定 `BattleReconnectAssembler.java:79-82` =
`BattleUserInfoUtils.getHeroChoosed(info) || (IN_PROGRESS && characterTypeId > 0)`，回写后 AI 座位在
IN_PROGRESS 时自然为 true，与 C++ `bIfHeroChoosed=TRUE` 语义一致；
heroid 取 `characterTypeId`，与 GOAppear 的 `obj_type_id` 同源，与 C++ 一致。
spec 的「ifselected SHALL 为 true」Scenario 通过对抗验证。

## 8. tasks 1.5 / 1.6 裁定

**1.5 裁定：SHALL NOT 置 `setHeroChoosed(true)`。** 全库检索 `getHeroChoosed` 读取点共 5 处：
`BattleReconnectAssembler.java:79`（重连判定）+ `BattleService.java:328` / `:364` / `:474`
（选人阶段的 `allChosen` / `canSelectHero`）+ `:249`（日志）。后 4 处均只在
SELECTING_HERO 阶段生效，而 bootstrap 在 IN_PROGRESS 之后执行，回写 `characterTypeId`
不会误触；重连判定自身已有 `IN_PROGRESS && characterTypeId > 0` 兜底。
按决策 4 不动 `heroChoosed` 字段。回写落点实测：`BattleService.java:951` 调用
`applyAssignedHeroTypeIds`（定义 `:1164-1180`），在 `:943-947` assign 之后、
`:1003` GOAppear `setObjTypeId` 之前。

**1.6 裁定：结算路径为 `BattleService.java:779-781`**（proposal 原写的旧登记行号已过时），
原逻辑 `characterTypeId > 0 ? characterTypeId : max(0, characterId)`。回写后 AI 座位
由退化的 `characterId` 变为真实 heroTypeId，与 `GOAppear.obj_type_id` 同源，属本修复的
连带修正，符合预期；`:670-680` 附近的另一条结算 builder 直接读 `hero.getHeroTypeId()`，
不受影响。

**连带影响**：`BattleReconnectAssembler.java:39-44` 的 `buildHeroList` 回退分支
（无 canUseHeroList 时遍历座位）也会读到 AI 座位的新值，从 0 变为真实 heroTypeId，
属同源修正，不改变协议形态。记录在此，不额外改代码。

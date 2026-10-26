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

`BattleReconnectAssembler.java:77-80` 的 `heroSelected` 判定依赖 `characterTypeId > 0`，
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

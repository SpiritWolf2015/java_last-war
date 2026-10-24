## Why

Unity 客户端匹配成功进入选英雄界面后，**点击任意一个英雄都会报错**：

```
Argument cannot be null.
Parameter name: key
  EventDelegate:Execute(List`1)
  UIToggle:Set(Boolean) -> UIToggle:OnClick()
```

且服务器侧一条选英雄消息（16505 TrySelectHero / 16506 SelectHero）都收不到。

根因链条（客户端源码与服务器日志交叉验证）：

1. `unity_lastwar/Assets/Scripts/GameView/HeroWindow.cs:808` 的 `UpdateSureBtn()` 用
   `HeroCtrl.Instance.heroSureSelectDic.ContainsKey(PlayerManager.Instance.LocalAccount)`，
   `heroSureSelectDic` 是 `Dictionary<Iplayer, int>`（`HeroCtrl.cs:97`），key 为 null 时 Mono 抛
   `ArgumentNullException: Argument cannot be null. Parameter name: key`。异常发生在
   `NotifyServerMyPreSelect()`（发 16505）之前，所以服务器收不到任何选英雄请求。
2. 全工程唯一给 `PlayerManager.LocalAccount` 赋值的地方是
   `CGLCtrl_GameLogic_MsgHandler.cs` 的 `OnNetMsg_NotifyBattleSeatPosInfo`，即 **GSToGC msgId 9
   `BattleSeatPosInfo`**；除此之外只有 `GameMethod.cs:674` 置 null。
3. 服务器日志（22:31:51 进战斗）只给客户端转发了 7(NotifyHeroList)、8(BattleBaseInfo)、
   10(BattleStateChange)，**全程没有 9** —— 于是 `AccountDic` 为空、`LocalAccount` 恒为 null。
4. C++ 原件 `cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:91-130`：`CCSBattle::Start()` 在
   非房间类型下遍历 `m_UserMap` + `m_AIRobots` 组装 `BattleSeatPosInfo` 并 `PostMsgToGC`；
   Java 侧 proto 有 `GSToGC.BattleSeatPosInfo`（`GSToGC.proto:872`），但**没有任何 Java 代码构造/下发它**。

## What Changes

按 C++ `CCSBattle::Start()` 语义补上"进入战斗后下发座位信息"这一环：

- `central-server/.../service/MatchmakingService.java`
  - `PlayerQueueInfo` 增加 `headId` / `gold`（对应 C++ `GetHeadID()` / `GetGold()`），
    在 `onBattleMatched` 组装参战列表时从 `CsMatchPlayer` 与 `User` 填充。
  - 新增 `buildBattleSeatPosInfo(players, aiRobots)`：真人按 `sendCreateBattleToScene` 的同一套
    seat(1..N) 顺序 + AI 按 `aiRobots` 的座位号，逐条填
    `pos / guid / nickname / headid / gold`，`ifmaster=false`、`ifready=true`（与 C++ 完全一致）。
  - 新增 `sendBattleSeatPosInfo(...)`：走 `CSToGS.OrderPostToGC`（24581，
    `othermsgid=9`）经 Gate 转发给客户端；建战成功后与 `BattleBaseInfo`(8) 一起下发给每个真人玩家。
- 单测：新增 `MatchmakingServiceBattleSeatPosInfoTest`（座位内容对齐 C++、seat 与 CreateBattle 一致）。

## Capabilities

### New Capabilities

- `battle-seat-pos-info`：非房间类型战斗开始后，CentralServer SHALL 向每个真人玩家下发
  `GSToGC.BattleSeatPosInfo`(9)，座位号与下发到 SceneServer 的 `CSToSS.CreateBattle` seat 一致，
  内容覆盖真人与 AI 补位单位。

### Modified Capabilities

（无。）

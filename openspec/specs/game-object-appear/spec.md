# game-object-appear Specification

## Purpose

约定 `GSToGC.GOAppear`（MsgId 12）中 `masterguid` 的取值（英雄所属**玩家**的 userGuid，对齐 C++ `CSSGameObject::m_sMasterGUID`）与英雄出生点 / 朝向的取值（取自 `SS_HeroBirthConfig.xml`），这是客户端建立 `PlayerManager.LocalPlayer` 并正确摆放英雄实体的前提。

## Requirements


### Requirement: GOAppear.masterguid SHALL 是英雄所属玩家的 userGuid

`GSToGC.GOAppear.AppearInfo.masterguid` SHALL 填写该英雄所属**玩家（账号）的 GUID**，
SHALL NOT 留空（proto2 optional 缺省 0）、SHALL NOT 填英雄自己的 `objguid`。

对应 C++：`CSSBattle::AddHero` 的 `rsMasterGUID` 参数（`SSBattle.cpp:375/380`，真人为
`piUser->GetGUID()`、AI 为 `m_asBattleUserInfo[i].un64Guid`），经 `CSSGameObject` 构造函数
存入 `m_sMasterGUID`（`SSGameObject.cpp:24`），由 `CSSGameUnit::SendAppearMsg` 下发
（`SSGameUnit.cpp:1000`）。

客户端依赖：`OnNetMsg_NotifyGameObjectAppearCoroutine` 用 `masterguid` 作为
`PlayerManager.AccountDic` 的 key，并用 `GameUserModel.IsLocalPlayer(masterguid)`
（等价于 `masterguid == UserBaseInfo.guid`）决定是否写入 `PlayerManager.LocalPlayer`
（`CGLCtrl_GameLogic_MsgHandler.cs:3161-3187`）。masterguid 为 0 时客户端永远建不出
`LocalPlayer`，摇杆与技能按钮会因 `LocalPlayer == null` 抛 NullReferenceException。

#### Scenario: 战前 bootstrap 下发英雄出现消息
- **WHEN** 战斗进入 `IN_PROGRESS` 并 bootstrap 战斗世界（玩家加载完成 / 加载超时）
- **THEN** 每条 `GOAppear.AppearInfo` 的 `masterguid` SHALL 等于该英雄所属玩家的 `userId`
- **AND** 同一场战斗内 SHALL NOT 出现两条 `masterguid` 相同的 AppearInfo
- **AND** 所有 `masterguid` SHALL > 0

#### Scenario: 玩家自己的英雄可被客户端识别为 LocalPlayer
- **WHEN** 真人玩家（本局 `userId=1`，与 CS 下发 `UserBaseInfo.guid` 同源）的英雄出现在 GOAppear 中
- **THEN** 该条 AppearInfo 的 `masterguid` SHALL 等于 1
- **AND** SHALL NOT 等于该英雄的 `objguid`

#### Scenario: AI 队友英雄各自独立
- **WHEN** 一场战斗含 5 个 AI（userId = 900000002..900000006）
- **THEN** 这 5 条 AppearInfo 的 `masterguid` SHALL 分别为对应 AI 的 userId，互不相同

#### Scenario: 视野系统补发同样正确
- **WHEN** 单位再次进入某观察者视野，由 `SightNotifyService.buildAppearInfo` 构造 AppearInfo
- **THEN** 英雄单位的 `masterguid` SHALL 同样等于其所属玩家 userId（`Hero.getMasterGuid()`
  SHALL 等于 `Hero.getUserId()`）
- **AND** 召唤物等非英雄单位的 `masterguid` SHALL 保持为召唤者英雄的 `objguid`

### Requirement: 英雄出生点与朝向 SHALL 取自 SS_HeroBirthConfig.xml

英雄出生点 SHALL 由 `CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml` 按 `(mapId, camp)` 决定，
SHALL NOT 使用硬编码的占位坐标。朝向 SHALL 为 `atan2(dirZ, dirX) * 10000`
（C++ `CSSBattle::SetDir`，`SSBattle.cpp:1372-1375`）。

#### Scenario: 读取配置的泉水点
- **WHEN** mapId=1001、camp=1
- **THEN** 出生点基准 SHALL 为 `x=7069, z=10018`（`HeroBirthCoordinates` 的第 1、第 3 个分量）
- **WHEN** mapId=1001、camp=2
- **THEN** 出生点基准 SHALL 为 `x=23263, z=9949`

#### Scenario: 同阵营多个英雄环形散开
- **WHEN** 同一阵营有 6 个英雄，序号为 i = 0..5
- **THEN** 第 i 个英雄的出生点 SHALL 为基准点加上
  `(cos(bornAngle), 0, sin(bornAngle)) * 200`，其中 `bornAngle = ((i / 2) % 3) * (2π / 3)`
  （C++ `SSBattle.cpp:356-360`）
- **AND** `i=0,1` / `i=2,3` / `i=4,5` SHALL 落在三个不同方位

#### Scenario: 朝向量纲
- **WHEN** camp=1（`Orientation` = `1,0,0`）
- **THEN** `Dir.angle` SHALL 为 `atan2(0, 1) * 10000` = 0
- **WHEN** camp=2（`Orientation` = `-1,0,-0.2`）
- **THEN** `Dir.angle` SHALL 为 `atan2(-0.2, -1) * 10000`，约 -29400

#### Scenario: 配置缺失时告警并回退
- **WHEN** 给定 `(mapId, camp)` 在配置中不存在
- **THEN** SHALL 记录 warn 日志并回退到可用配置
- **AND** SHALL NOT 静默返回 0 坐标（0 坐标会让全部英雄叠在地图原点且难以察觉）

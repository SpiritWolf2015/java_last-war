# 修复方案设计：GOAppear 英雄归属与出生点对齐 C++

## 1. Context

客户端进入 SceneServer 战斗场景后没有英雄、操作按钮 NullReferenceException。
服务端侧战斗已经正常创建（6 英雄 / 6 玩家），Gate 也确实把 MsgId 12 转发到了客户端，
所以问题被收敛到「GOAppear 报文内容」。

C++ 原件（`SceneServer/SSBattleMgr/`）：

- `SSBattle.cpp:375/380` 创建英雄时传的 `rsMasterGUID`：真人是 `piUser->GetGUID()`，
  AI 是 `m_asBattleUserInfo[i].un64Guid`，即**玩家（账号）GUID**
- `SSGameObject.cpp:24` `CSSGameObject` 构造函数把该值存进 `m_sMasterGUID`，全工程**只有这一处赋值**
- `SSGameUnit.cpp:1000` `SendAppearMsg` → `pInfo->set_masterguid(GetMasterGUID())`
- 英雄自身的 `objguid` 来自 `GenerateObjGUID()`，与 masterguid 完全无关

客户端（`unity_lastwar/Assets/Scripts/`）消费方式：

- `CGLCtrl_GameLogic_MsgHandler.cs:3125-3177`：`sMasterGUID` 作为 `PlayerManager.AccountDic` 的 key
  （一个玩家账号一个 `Iplayer`），`sObjGUID` 才是 `EntityManager.AllEntitys` 的 key
- `CGLCtrl_GameLogic_MsgHandler.cs:3178` `GameUserModel.IsLocalPlayer(sMasterGUID)`
  → `GameUserModel.cs:189-192` `sGUID == GameUserGUID`
- `GameUserModel.cs:163` `GameUserGUID = pMsg.guid`，而 `GSToGC.UserBaseInfo.guid` 由
  `UserStatusService.java:185` 填 `user.getUserId()`

即：**`GOAppear.masterguid` 必须等于玩家 userId，客户端才能把自己的英雄识别为 LocalPlayer**。

## 2. 决策 1：masterguid 两处来源都要改

Java 现在有两条构造 `GOAppear.AppearInfo` 的路径：

| 路径 | 位置 | 现状 |
|---|---|---|
| 战前 bootstrap 一次性广播 | `BattleService.java:820-830` | 完全没有 `setMasterguid`，proto2 optional 缺省 0 |
| 视野系统逐单位通知 | `SightNotifyService.buildAppearInfo:537` | `unit.getMasterGuid()`，`GameObject.masterGuid` 默认 0 |
| Hero 创建 | `BattleService.java:883` | 从不 `setMasterGuid` |

只改第一条不够：视野系统后续的通知（单位重新进入视野、重连补发）仍会发 0，
客户端第二次收到同一 objguid 时会走 `EntityManager.AllEntitys.ContainsKey` 分支，
`ShowEntity` 用错的 masterguid 定位 player。

选择：
- `BattleService` bootstrap 的 `AppearInfo` 直接 `.setMasterguid(playerGuid)`（值就在循环里）
- `Hero` 对象创建后 `setMasterGuid(userId)`，让 `buildAppearInfo` 路径同步正确；
  这也是 C++ `CSSHero` 构造参数 `sMasterGUID` 的直接对应

## 3. 决策 2：`Hero.masterGuid = userId` 的兼容性

改 `Hero.masterGuid` 会影响读取该字段的既有代码，逐一确认：

- `GameUnitSightAdapter.isAlwaysVisibleTo:100` 与 `SightSystem:388`：
  `observerObjGuid（观察者英雄 objGuid） == unit.getMasterGuid()`。
  语义是「召唤物对主人始终可见」。`isSensitive` 已把英雄单独判为敏感对象，
  英雄不依赖这条；召唤物的 masterGuid 仍是英雄 objGuid，不受影响
- `BattleEffectChainService.resolveMasterAsHero:148-168`：开头 `if (master.isHero()) return master;`，
  英雄直接返回；非英雄沿 masterGuid 上溯时有 `next == null` 保护
- `BattleNotifyService:773` / `BattleWorldLifecycleService:169-172`：都有 `isHero()` 前置分支

结论：把英雄的 `masterGuid` 设为 `userId` 后，上述判断的英雄分支行为不变，安全。

## 4. 决策 3：出生点改用 SS_HeroBirthConfig.xml

C++ `SSBattle.cpp:340-360` 的流程：

1. `getHeroBornCfg(mapId, camp, shbp)` → `bPos` / `bPosDir`（`SSCfgMgrExt.cpp:15-80` 解析
   `HeroBirthCoordinates` 与 `Orientation`，格式 `x,y,z` → `m_fX,m_fY,m_fZ`）
2. 环形散开：`bornAngle = ((i / 2) % 3) * (2π/3)`；`bornMoveVec = (cos, 0, sin) * 200`；`pos += bornMoveVec`
3. 朝向：`CSSBattle::SetDir` → `angle = atan2(z, x) * 10000`（`SSBattle.cpp:1372-1375`）

Java 现状 `calcSpawnX/Z/Angle`（`BattleService.java:930-942`）返回 ±20 / 0 / 0|180，是给
robot-client 联调用的占位值。客户端 `ConvertPosToVector3` 是 `pos / 100`
（`CGLCtrl_GameLogic_MsgHandler.cs:4474`），±20 落到客户端只有 0.2 米，6 个英雄全叠在原点。

选择：新增 `HeroBirthConfigManager`，自行解析 classpath 上的 `CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml` 并按 `(mapId, camp)` 建索引，与 `CommonWildMonsterConfigManager` 同款（静态单例 + 私有构造里加载），单测可直接 `getInstance()` 使用。
`SsLocalCfgManager` 里那份同名通用表仍保留（它只有「条目 + 字段」的通用模型、没有类型化 API），
字段级建模放在本类里更直接，也避免跨 Spring bean 的初始化顺序依赖。

不选择的方案：
- 直接在 `BattleService` 里读 XML：职责混在业务服务里，且无法被其它消费点复用
- 继续用硬编码常量：与 C++ 原件偏差会一直被带进后续联调

## 5. 决策 4：遍历顺序稳定化

`BattleService` 现在遍历 `battle.getBattleUsers().values()`（HashMap，顺序不确定），
而 C++ 的 `i` 是 `m_asBattleUserInfo` 数组下标（按座位固定）。为了让「第几个英雄落在哪个方位」
可复现，改为按 `u.getPosition()`（座位号）升序排列后再用序号 `i` 计算环形偏移。

## 6. 决策 5：配置缺失的回退

`HeroBirthConfigManager` 查不到 `(mapId, camp)` 时：
- 记 `warn` 日志（与 `SsLocalCfgManager` 现有风格一致）
- 回退到 mapId 1001 的同 camp 配置 → mapId 1001 的 camp 1 → 内置的 C++ conf 常量（mapId 1001 / camp 1）

不允许静默返回 0 —— 本次故障的一半原因就是「字段缺省为 0 且无人察觉」。

## 7. 验证与回滚

- 单测：`GOAppear.masterguid` 各英雄互不相同且等于对应 userId；出生点落在配置泉水点 ±200 内；
  朝向是 `atan2 * 10000` 量纲
- 人工：重启 all-in-one + Unity 客户端进战斗，应看到 6 个英雄散在各自泉水附近，
  自己的英雄被相机跟随，摇杆可移动、技能按钮不再 NullReferenceException
- 回滚：本 change 只改 `BattleService` 与新增一个配置类，无 proto / 无协议变更，
  直接 revert 提交即可

## 8. 风险

- 出生点从 ±0.2 米变成真实的泉水坐标（约 `70,100` 与 `232,99` 米）。若 Unity 客户端地图
  与 `SS_HeroBirthConfig` 的 mapId 1001 不对应，英雄可能落在地形外——需要在联调时确认，
  这正是本次要暴露的真实坐标
- `Hero.masterGuid` 语义变化后，若未来新增「英雄也有主人」的逻辑需要重新审视

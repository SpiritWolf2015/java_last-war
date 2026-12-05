# Proposal: 移植 AI 中文名字与随机头像

## Why

用户 2026-12-05 实测：Java 项目匹配时 AI 玩家没有中文名字。全库实测确认
`MatchmakingService` 的座位表与 `CSToSS.CreateBattle` 都写死
`CentralMatchConsts.AI_ROBOT_NAME_PREFIX + 座位号`（即 `"AI-1"` 之类）且 `headid=0`，
而 C++ `CCSBattle::CCSBattle`（`CSBattle.cpp:60-100`）从
`./CSConfig/AiRobotName.txt` 读 2301 个中文名随机分配、从 `HeadSelect.xml` 的
`Atlas_Num` 表随机分配头像，并做同场去重与 32 次重试兜底；该名字表还被
`CSUserMgr_GCMsg.cpp:59` 用于创角昵称冲突校验。Java 侧完全没有这两份配置。

用户裁定：三项症状各建一个独立 change、连续做完、GSToGC.proto 只补
`BattleMatcherCount` 的 default。本 change 是第一个（提供名字表供后续创角 change 复用）。

## What Changes

- 复制 C++ 两份配置到 `central-server/src/main/resources`：`CSConfig/AiRobotName.txt`
  （GB2312 → UTF-8 无 BOM，2301 个逗号分隔中文名）与 `CSBattleMgr/HeadSelect.xml`
  （34 条 `Atlas_Num`）。
- 新增进程级配置管理器（图根组件持有、启动壳显式 init），完整复刻
  `CCSCfgMgr::LoadAiRobotName` 与 `LoadHeadSelect`：逗号切分、去重命名集、
  去重后数量 ≤10 时告警、空表保护。
- 新增 AI 身份随机分配服务：复刻 `CCSBattle.cpp:60-100` 的随机头像、
  中文名随机、同场去重最多 32 次、超限追加 `_座位号`、空表兜底 `"AI"`。
- `MatchmakingService` 在匹配达成回调内一次性生成 AI 名字/头像映射，
  同一份传给 `BattleSeatPosInfo` 与 `CSToSS.CreateBattle`，保证客户端座位显示与
  SceneServer 建战单位一致；删除 `AI_ROBOT_NAME_PREFIX` 的写死用法。
- 补定向测试（配置加载、随机去重、两处下发一致），按 `cs` token 回写服务器知识库。

## Capabilities

### New Capabilities
- `ai-robot-identity`: AI 名字表/头像表的加载、随机分配与去重兜底契约。

### Modified Capabilities
无（后续 change 若需引用名字表，按新 spec 复用）。

## Impact

- `central-server`：新增 2 份资源、配置管理器与身份分配服务，改
  `MatchmakingService` / `CentralRuntimeBootstrap` 装配链与相关测试。
- 不涉及 proto 变更、不涉及 SceneServer 与客户端改动；线格式不变。
- 按 `移植文档沉淀规则.md`，tasks 勾齐后、归档前 SHALL 按 `cs` token 回写
  `docs/cppToJava/servers/central/`。

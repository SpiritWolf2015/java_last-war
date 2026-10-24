## Why

单人（或少人）测试「开始匹配」时，Nomal 匹配房间必须等到时间阶梯的 Finish 档才用 AI 补足开局。
Finish 时刻写死在代码里：Java MatchRoomNomal.initTimeLadder() 的 randInt(10, 30)，对应 C++ 原件
CMatchList_Nomal.cpp:76 的 RandInt(10,30)——老服同样不可配。结果是每次调试都要等 10~30 秒的随机值。

现有配置文件改不了这件事：CSBattleMgr/MapLoadCfg.xml 只提供 PlayerNum（→ SeatCount）与
PlayerMode（→ PlayerModel），即人数模型；开局判定是「真人满员」或「走到 Finish 档」，把人数改小
并不会缩短等待，还会改变战斗座位与阵营布局。

因此需要把「多久后必然补 AI 开局」做成可配置项，便于联调时秒开、正式环境仍保持原节奏。

## What Changes

- 新增全局配置项：central.match.ai-fill-wait-seconds-min 与 central.match.ai-fill-wait-seconds-max
  （单位秒）。缺省 10 / 30，与 C++ 原件行为完全一致。
- 新增 MatchAiFillWaitConfig（central-server config 包）：读取上述配置，做合法性校验
  （min >= 1、max >= min），非法值回退默认并记录 warn。
- MatchMgr / MatchListNomal / MatchRoomNomal 增加可选构造参数透传等待区间；保留原有单参构造器，
  默认仍为 10 / 30，既有测试与调用不受影响。
- MatchRoomNomal.initTimeLadder() 用配置区间替代硬编码 randInt(10, 30)。
- central-server 与 all-in-one 的 application yml 增加配置段（默认 10 / 30）。
- 新增测试：配置区间为 1 / 1 时在 1 秒后即补 AI 开局；未配置时回退 10 / 30 的原有行为。

## 方案选型

评估过三种做法，采纳 B：

- A 按地图配置：在 MapLoadCfg.xml 的 info 节点增字段，可按地图差异化，但要扩展 XML 解析与
  SMapLogicCfg，改动面更大；当前没有按地图设置不同等待时长的需求。
- **B 全局配置（采纳）**：新增一个配置类，沿 MatchMgr → MatchListNomal → MatchRoomNomal 透传即可，
  满足「联调时全局调快」的诉求，改动最小。
- C 直接把 randInt(10, 30) 改成小常量：见效最快，但偏离 C++ 原件且不可调，不入库。

## Capabilities

### New Capabilities

- match-ai-fill-wait: 匹配房间「等待多久后必定用 AI 补足开局」的时间区间可配置，缺省保持 C++ 原件行为

### Modified Capabilities

<!-- 无 spec 级行为变更：默认配置下房间阶梯与 C++ 原件一致 -->

## Impact

- central-server：config/MatchAiFillWaitConfig（新增）、match/mgr/MatchMgr、
  match/list/MatchListNomal、match/list/MatchRoomNomal（构造器透传，语义不变）。
- 配置：central-server/src/main/resources/application.yml 与
  all-in-one/src/main/resources/application-dev-all-in-one.yml。
- 不改动 proto、不改动客户端、不改变默认行为；仅当显式配置 min/max 时等待区间才变化。

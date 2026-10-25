## Why

联调时每一次「匹配达成 → 进入 SceneServer 战斗场景」都要等满战前阶段：选英雄 60 秒 + 选符文 10 秒 +
加载 15 秒 = 85 秒。其中选符文倒计时写死在 `BattleService.SELECT_RUNE_DURATION_MS`（10 秒），
既不能靠客户端操作跳过，也没有配置开关，想加快只能改代码重编译。

同类需求已有先例：`central.match.ai-fill-wait-seconds`（`MatchAiFillWaitConfig`）默认对齐 C++ 的
`RandInt(10,30)`，dev profile 覆盖为 1 秒便于单人快速开测。战前阶段时长应同样可配置。

附带发现一处与原件的不一致：Java `LOADING_DURATION_MS` 现为 15 秒，而 C++ `CSSBattle::c_tLoadTime`
为 10 秒（`SceneServer/SSBattleMgr/SSBattle.h:145-147`），本次默认值按原件对齐。

## What Changes

- 新增 `BattlePhaseDurationConfig`（scene-server）：`lastwar.battle.phase.select-hero-seconds` /
  `select-rune-seconds` / `loading-seconds`，默认 60 / 10 / 10，对齐 C++ `c_tSelectHeroTime` /
  `c_tSelectRuneTime` / `c_tLoadTime`；非法值（<=0）回退默认并告警，与 `MatchAiFillWaitConfig` 同款
- `BattleService` 的三个硬编码常量不再是时长来源：改为注入配置读取
  （涉及 `BattleService.java:149 / 314 / 426 / 441 / 459`）
- 另外两处独立计算 deadline 的调用点改为读同一份配置：
  `BattleMessageService.java:62-63`（选英雄 deadline、选符文 deadline = 英雄 + 符文）与
  `BattleEntryAppService.java:139`（选英雄 deadline）
- `all-in-one` dev profile（`application-dev-all-in-one.yml`）新增 `lastwar.battle.phase.* = 1`，
  联调时三档各 1 秒推进
- `BattleStateDurationTest` 改为断言配置类的默认常量（60 / 10 / 10）与注入覆盖生效，
  不再断言 `BattleService` 的静态常量

## Capabilities

### New Capabilities

- `battle-phase-duration`：scene-server 战前阶段（选英雄 / 选符文 / 加载）时长的可配置化，
  默认值与 C++ `CSSBattle` 的阶段时长常量一致

### Modified Capabilities

（无。`battle-state-management` 只约束 `BattleState` 枚举与 C++ `eSSBS_*` 的对应关系，
`battle-state-change-code` 只约束 `BattleStateChange.state` 的广播取值，两者都不含时长要求。）

## Impact

- 新增 `scene-server/.../sceneserver/config/BattlePhaseDurationConfig.java`
- 改 `scene-server/.../battle/service/BattleService.java`、
  `scene-server/.../service/BattleMessageService.java`、
  `scene-server/.../battle/entry/BattleEntryAppService.java`
- 改 `all-in-one/src/main/resources/application-dev-all-in-one.yml`（dev profile 覆盖）
- 改 `scene-server/src/test/.../BattleStateDurationTest.java`
- 行为影响：不配置时行为与 C++ 一致（加载阶段由现 15 秒变为 10 秒）；dev 环境配置后 1 秒推进，
  会出现「还没点符文就被倒计时强制推进」，这正是联调需要的，可随时在 yml 调回
- 无 proto 改动、无客户端改动；CentralServer 侧不受影响
- 回归：`mvn -pl scene-server test`、全量 `mvn test`；启动 all-in-one 用客户端实测进战斗场景耗时

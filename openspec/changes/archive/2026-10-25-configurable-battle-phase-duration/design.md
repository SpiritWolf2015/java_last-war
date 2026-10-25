## Context

战前阶段状态机在 scene-server：`SELECTING_HERO(0) → SELECTING_RUNE(1) → LOADING(2) → PLAYING(3)`，
对应 C++ `eSSBS_SelectHero / eSSBS_SelectRune / eSSBS_Loading / eSSBS_Playing`（`SSBattle.h:136-140`）。

时长当前硬编码在 `BattleService`：

| 阶段 | Java 现状 | C++ 原件（`SSBattle.h:145-147`） |
|---|---|---|
| 选英雄 | `SELECT_HERO_DURATION_MS = 60_000` | `c_tSelectHeroTime = 60000` |
| 选符文 | `SELECT_RUNE_DURATION_MS = 10_000` | `c_tSelectRuneTime = 10000` |
| 加载 | `LOADING_DURATION_MS = 15_000` | `c_tLoadTime = 10000` |

写入 deadline 的调用点有三处，且各有算法：

- `BattleService.java:149`（选英雄）、`:314` / `:441`（选符文）、`:426` / `:459`（加载）
- `BattleMessageService.java:62-63`：选英雄 deadline = now + 英雄；选符文 deadline = now + 英雄 + 符文
- `BattleEntryAppService.java:139`：选英雄 deadline = now + 英雄

已有可配置范式：`MatchAiFillWaitConfig`（`@Component` + `@Value` + 非法值回退默认 + `logger.warn`），
dev profile 用 `central.match.ai-fill-wait-seconds-min/max: 1` 覆盖。

## Goals / Non-Goals

**Goals：**

- 三档战前时长可通过配置覆盖，dev 环境 1 秒推进
- 缺省值与 C++ 原件一致（60 / 10 / 10 秒）
- 三处 deadline 计算点统一读同一份配置，避免各算各的
- 单测覆盖「默认值对齐 C++」与「配置覆盖生效」

**Non-Goals：**

- 不改阶段顺序与 `BattleStateChange.state` 广播取值（已由 `battle-state-change-code` 约束）
- 不做运行时热更新——启动期绑定即可，改配置需重启（与 `MatchAiFillWaitConfig` 一致）
- 不把 `IN_PROGRESS_AUTO_FINISH_MS = 30_000`（阶段 D 临时自动结算）纳入：它不是 C++ 原件的阶段时长
- 不改 proto、不改客户端；CentralServer 侧不动

## Decisions

**决策 1：配置落在 scene-server，不放 CentralServer 再由 CS→SS 下发。**

理由：状态机与 deadline 的唯一消费方在 SS，C++ 常量也在 `SSBattle.h`；CS→SS 配置同步
（`cs-ss-config-sync`）是 C++ 没有的路径，为配置项新增一条跨服链路会偏离原件且收益为零。

**决策 2：一个配置类 `BattlePhaseDurationConfig` 承载三档，而不是三个散落的 `@Value`。**

理由：三档是同组语义，且 `BattleMessageService` 需要「英雄 + 符文」的叠加计算，
单一来源才能保证三处 deadline 不打架；单测里也只需注入一个对象。

**决策 3：yml 用秒（`*-seconds`），配置类同时暴露毫秒 getter，并保留 `DEFAULT_*_MS` 常量。**

理由：yml 可读性；毫秒 getter 直接喂 deadline 计算；默认常量便于测试断言「与 C++ 对齐」。

**决策 4：默认值对齐 C++ 60 / 10 / 10；加载由现 15 秒改为 10 秒。**

理由：本项目移植以 C++ 为准。`BattleStateDurationTest` 现有注释「加载 15 秒对齐 C++」本身与原件
（10 秒）不符，属既有偏差，顺带纠正。（若希望保留 15 秒，只改默认值常量即可，其余设计不变。）

**决策 5：非法值（<= 0）回退默认并 `logger.warn`，沿用 `MatchAiFillWaitConfig` 的做法。**

理由：配置写错应显性告警但不阻断启动；与既有一致，不引入新的失败模式。

**决策 6：dev profile（`all-in-one/src/main/resources/application-dev-all-in-one.yml`）三档均 1 秒，
写在 `lastwar.battle.phase` 下；独立部署保持默认。**

理由：与 `ai-fill-wait-seconds` 的联调手法一致；只在 dev-all-in-one profile 生效，不污染默认行为。

## Risks / Trade-offs

- **[风险] dev 1 秒下玩家来不及点符文就被强制推进** → 缓解：这正是联调要的效果，且只在
  dev-all-in-one profile 生效，yml 一行即可调回。
- **[风险] 加载默认 15→10 秒，慢机器上 Unity 客户端可能来不及加载完** → 缓解：可配置后一行覆盖；
  回归时用客户端实测一次完整流程。
- **[风险] 三处 deadline 计算点若只改一处会不一致**（`BattleMessageService` 预写的符文 deadline 与
  `BattleService` 推进时重写的值不同）→ 缓解：统一注入同一个配置 Bean，单测断言两处取值一致。
- **[风险] `BattleService` 静态常量被外部引用** → 已核实引用点仅
  `BattleMessageService` / `BattleEntryAppService` / `BattleStateDurationTest`，全部收敛到配置。

## Migration Plan

无数据迁移。回滚路径两条：删掉 yml 的 dev 覆盖项即回到 C++ 默认值；或整块回退为常量。

## Open Questions

- 加载阶段默认到底取 C++ 的 10 秒，还是保留 Java 现 15 秒？本设计按 C++ 取 10 秒；
  若实测发现客户端加载不够，可只调默认值为 15 而不动其它部分。

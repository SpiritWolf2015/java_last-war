# Proposal

## Why

里程碑 B / M2-5 第七个子批：上一子批建立的 S19 写死「集合只减不增、追加即 FAIL」，
但剩余 33 条 runtime-owner 中仍有与已登记 13 条同源的合法具名承载者
（各模块全局 actor 的 `ProcessGlobalInbox`、客户端侧框架入口），
按设计 D1 它们本就属于 `RUNTIME_OWNER_CREATIONS` 的目标形态。
本批把 S19 修订为「按子批实证论证逐批增补，每次增补同步计数锁与具名真红，
封版后只减不增」，使有限集合能逐批收敛到最终形态，
同时保持「未同步计数锁的追加即 FAIL」这一强制执行点，SHALL NOT 变成可扩充豁免清单。

实测 33 条后，本批增补 4 条真正同源项：
- 3 个 `XxxGlobalActorRuntime` 构造 `ProcessGlobalInbox`：与已登记的
  `common/actor/ProcessGlobalActorRuntime.java|ProcessGlobalInbox` 同属
  `ProcessGlobalActorRuntime` 继承链的每模块独立 owner 通道框架骨架。
- `NettyRobotClient|VirtualThreadServerFramework`：与已登记的
  `VirtualThreadNettyServer|VirtualThreadServerFramework` 同属每进程框架入口。

另 3 条 `XxxConnectionManagerConfig|ServerConnectionManager` 虽为按 roleName 具名构造，
但主 spec S14 明确「角色专属连接管理器 SHALL 经 `@BindsInstance` 提供」，
SHALL NOT 混入本例外集合，留后续 `@BindsInstance` 子批；
`BattleAchievementFacade|AchievementManager` 与 scene 侧兜底 / 静态常量 / 工厂构造
同样不属框架线程模型骨架，逐批另行论证。

## What Changes

- 主 spec S19 Requirement 与 `## MODIFIED Requirements` delta 修订为逐批论证增补口径，
  Scenario 的 WHEN 改为「未同步计数锁的追加」。
- `check_di_single_track.py` 的 `RUNTIME_OWNER_CREATIONS` 由 13 条增补至 17 条，
  脚本注释同步；`RUNTIME_OWNER_LIMITED_GREEN` 计数由 13 改为 17。
- `DiSingleTrackContractTest` S19 计数锁由 13 改为 17，计数 token 改为
  跨模块通用的 `src/main/java/com/gzc/just/play/last/war/`；DisplayName 与注释同步。
- 规则文档 6.1 同步逐批增补 / 封版后只减不增的执行点描述。
- 基线 63 → 59（29 runtime-owner + 30 assembly）。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：修订 S19「运行期动态实例 SHALL 由具名承载者按主键创建并走有限具名例外」Requirement。

## Impact

- 代码：仅门禁脚本、语义锁测试、基线 / 规则 / spec 文档；Java 生产代码零改动。
- 门禁：第 18 步有限具名例外 17 条、基线 59 条；其余 17 步保持绿。
- **BREAKING**：无 Java 类结构变更，发布形态不受本批影响。
- 文档：纯 Java 架构门禁收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第七个子批，销 4 条（63 → 59）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

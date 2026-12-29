# Proposal

## Why

里程碑 B / M2-5 第十三个子批：central 清零后剩 31 条，其中 3 条可在本批按
已确立的两种形态收口。

- `NavMapManager|MapFileNavMapLoader` / `NavMapManager|GridNavMapFactory`：
  `@Singleton` 的 `@Inject` 构造里用字段初始化与构造器内 `new` 得到两个
  `ProcessService` 依赖，属第九批 design 的兜底 new；M2-3a 已把配置表子图化，
  这两个类补 `@Inject` 无参构造即可由同一编译期图注入。
- `BattleAiFactory|AiBehaviorService`：第九批 design 的 26 条 runtime-owner
  论证未覆盖它（当时按 `assembly` 分类登记）。逐条复核四条判定依据后确认它
  属 A 类「具名承载者按主键创建运行期动态实例」，与 `UnitRegistry|SkillManager`、
  `MapFileNavMapLoader|GridNavMap` 同源，SHALL 按 S19 逐批论证增补。

## What Changes

- `MapFileNavMapLoader` / `GridNavMapFactory` 补 `@Inject` 无参构造；
  `NavMapManager` 的 `@Inject` 构造器改为接收二者，字段去掉 `new`、
  构造器内改 `factory.createDefaultBattleMap()`；测试辅助 `BattleSessions`
  按新签名构造。启动期地图加载顺序、不可变快照与兜底网格语义不变。
- `RUNTIME_OWNER_CREATIONS` 20 → 21，增补
  `BattleAiFactory|AiBehaviorService`；同步
  `RUNTIME_OWNER_LIMITED_GREEN` 真红与 `DiSingleTrackContractTest` S19 计数锁。
- 基线销 3 条（31 → 28）；`NAMED_ASSEMBLY_FACTORIES` 仍 4 条；
  主 spec 新增 S27 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「导航管理器依赖与按 owner 创建的 AI 控制器 SHALL 分别走图注入与有限具名例外」Requirement 与 S27 Scenario。

## Impact

- 代码：3 个 scene 生产类 + 1 个测试辅助类 + 门禁脚本 + 语义锁测试 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步新增 `inject@` 构造点全部 `ProcessService` / process 合规；
  第 18 步 hits 与 allowlist 同降 3 条；第 3 步 16 条 / 第 13 步 8 条 /
  第 14 步 refs=155 / 第 15、16、17 步保持绿。
- **BREAKING**：`NavMapManager` 构造器由无参变为 2 参，属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-29）

- M2-5 第十三个子批，销 3 条（31 → 28）；全 18 步 exit=0（hits=28 / allowlist=28）、
  全库测试通过、`openspec validate --changes --strict` / `--specs` 通过，
  5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

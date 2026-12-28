# Proposal

## Why

里程碑 B / M2-5 第九个子批：对剩余 26 条 runtime-owner（scene 25 + central 1）
逐类论证运行期属主，判定哪些属设计 D1 的「具名承载者按主键创建运行期动态实例」，
哪些是 `@Singleton` / `@BattleScope` 类的违规兜底 new 或 S14 约束下的运行期值。
实证结论见 `design.md`（A/B/C/D 四类逐条清单与四条判定依据）：
仅 3 条满足全部依据，其余 23 条 SHALL NOT 混入有限例外集合。

## What Changes

- `RUNTIME_OWNER_CREATIONS` 17 → 20，增补
  `UnitRegistry|SkillManager` / `UnitRegistry|StatusEffectManager`（按 `objGuid`）
  与 `MapFileNavMapLoader|GridNavMap`（按 `mapId`）。
- `DiSingleTrackContractTest` S19 计数锁与 `RUNTIME_OWNER_LIMITED_GREEN` 计数同步 17 → 20。
- `design.md` 沉淀 26 条逐类论证结论，作为后续 B/C/D 三类逐批收口的依据。
- 基线 56 → 53（23 runtime-owner + 30 assembly），主 spec 新增 S23 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「场景侧按主键创建的运行期实例 SHALL 由 dao / 工厂具名承载者构造并走有限例外」Requirement。

## Impact

- 代码：仅门禁脚本、语义锁测试、基线、主 spec 与子 change 产物；Java 生产代码零改动。
- 门禁：第 18 步有限具名例外 20 条、基线 53 条；其余 17 步保持绿。
- **BREAKING**：无 Java 类结构变更，发布形态不受本批影响。
- 文档：纯 Java 架构门禁收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第九个子批，销 3 条（56 → 53）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

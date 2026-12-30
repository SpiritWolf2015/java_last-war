# Proposal

## Why

里程碑 B / M2-5 第十五个子批：第十四批 design D3 实证跨族注入会被第 14 步 J10
只减不增基线阻断。按「持有者与目标同族 / 持有者无契约族 / 目标发布后只读」
逐条归类剩余 26 条后，有 3 条可按已确立的形态收口：两处无容器兜底 `new`
改由调用方提供配置表，一处具名工厂按固定主键创建的只读网格按 S19 论证。

## What Changes

- `SkillManager` 删 2 参兼容构造、4 参构造去掉 `new SkillConfigManager()` 兜底；
  5 个单测调用点显式提供配置表。
- `PassiveSkillManager` 构造去掉 `new PassiveSkillConfigManager()` 兜底，
  改由图注入的 `BattleConfigLookup` 提供。
- `GridNavMapFactory|GridNavMap` 按 S19 增补 `RUNTIME_OWNER_CREATIONS`
  （21 → 22），同步具名真红与 `DiSingleTrackContractTest` S19 计数锁。
- 基线销 3 条（26 → 23），`NAMED_ASSEMBLY_FACTORIES`（4）不变；
  主 spec 新增 S30 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「同族无容器兜底 SHALL 由调用方提供、默认网格工厂 SHALL 按 S19 登记」Requirement 与 S30 Scenario。

## Impact

- 代码：2 个 scene 生产类 + 2 个测试文件 + 门禁脚本 + 语义锁测试 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步无新增构造点；第 14 步 `GameUnit` 计数按 `STALE_COUNTS`
  下调 12 → 11、refs=154 保持绿；
  第 18 步 hits 与 allowlist 同降 3 条；第 3 步 16 条 / 第 13 步 8 条 /
  第 15、16、17 步保持绿。
- **BREAKING**：`SkillManager` 2 参构造删除属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第十五个子批，销 3 条（26 → 23）；全 18 步 exit=0（hits=23 / allowlist=23）、
  全库测试通过、`openspec validate --changes --strict` / `--specs` 通过，
  5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

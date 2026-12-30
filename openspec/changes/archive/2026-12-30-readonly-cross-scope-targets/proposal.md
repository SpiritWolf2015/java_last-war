# Proposal

## Why

里程碑 B / M2-5 第十六个子批：第十五批按「目标发布后只读」归类收口后，
`BattleSession拆分开发规则.md` 4.1.3（J10）的正向要求给出了一条不新增跨族
基线条目的合规路径——把无状态 `ProcessService` 目标改成结构上发布后只读，
再注入 `InBattle*` 持有者。本批据此收口 3 条，并销掉 1 条跨族基线条目。

## What Changes

- `HeroSkillChaseService` 与 `GridNavMapFactory` 改为 `public final class`
  （无字段、无写入方法），类级 Javadoc 补记只读约束。
- `HeroAutoAttackService` / `BattleMapNpcManager` / `BattleUnitSpaceLookupImpl`
  改 `@Inject` 构造器注入，删掉三处手写 `new`；生产与测试调用点按新签名适配。
- `cross_scope_dependency_allowlist.txt` 按 `READONLY_TARGET_REGISTERED`
  销 `HeroSkillChaseService` 条目（46 → 45）；
  `di_single_track_allowlist.txt` 销 3 条（23 → 20）；
  主 spec 新增 S31 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「跨族注入目标 SHALL 先按 J10 只读化」Requirement 与 S31 Scenario。

## Impact

- 代码：5 个 scene 生产类 + 6 个测试文件 + 两份基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 14 步 refs=159 / targets=55 / allowlist=45 保持绿；
  第 18 步 hits 与 allowlist 同降 3 条；第 4 步无新增构造点；
  第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步保持绿。
- **BREAKING**：三个 `@Inject` 构造签名变化属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第十六个子批，单轨基线销 3 条（23 → 20）、跨族基线销 1 条（46 → 45）；
  全 18 步 exit=0（hits=20 / allowlist=20）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

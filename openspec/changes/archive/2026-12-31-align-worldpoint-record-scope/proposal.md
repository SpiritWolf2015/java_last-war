# Proposal

## Why

第 3 步错位基线剩 13 条，内存模拟显示只有 `WorldPoint` 改契约后第 14 步
零新增违规；但它是 Java `record`，第 15 步 P3 判据要求「用 Lombok 生成访问器
且源码只保留字段/构造器/注解」，会因无 Lombok 注解误报；
`BattleValueFactoryDao.worldPoint` 返回异族 pojo 又会触发第 17 步 X1。
按规则 3.3「误报处理 SHALL 在规则里补例外并同步 CI 脚本，SHALL NOT 直接放宽门禁」，
本批补 P3 的 record 形态例外、把工厂迁到 Process 族 dao，
再对齐 `WorldPoint` 并销第 3 步 1 条基线（13 → 12）。

## What Changes

- `check_process_layer_access.py` 的 P3 判据：enum 与 record 同属
  「编译器/语言级不可变载体」形态，record 不要求 Lombok 注解，
  但仍 SHALL NOT 声明手写方法（按行匹配 `METHOD_DECL_RE` 保证真红有效）；
  新增 `P3_RECORD_GREEN` / `P3_RECORD_HANDWRITTEN_TRUE_RED` 具名真红，
  `ProcessLayerAccessContractTest` 用例清单同步。
- 规则文档、评审维度与 `openspec/config.yaml` 的 P3 口径同步。
- 新建 `ProcessWorldPointWriteDao.create`，`NavigationService` 改调具名入口，
  `BattleValueFactoryDao.worldPoint` 退场；`WorldPoint` 对齐 `ProcessPojo`。
- 第 3 步基线销 1 条（13 → 12），计数锁同步；
  主 spec `process-layer-contract` 新增 S7 Requirement 与 Scenario。

## Capabilities

### Modified Capabilities

- `process-layer-contract`：新增「record 形态 SHALL 作为 P3 合规例外」
  Requirement 与 S7 Scenario。

## Impact

- 门禁：第 15 步 P3 判据补例外并同步真红；第 3 步 `allowlist=12`；
  第 14 步 `refs=172 / targets=58 / allowlist=34`、第 17 步零违规，
  其余 16 步计数零变化。
- 代码：1 个新 dao + 3 个生产文件 + 1 个语义锁 + 判据脚本与执行点文字。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新，
  不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-31）

- J10-5：补 P3 的 record 形态例外（含两个具名真红与五处执行点同步），
  把 `worldPoint` 工厂迁到 `ProcessWorldPointWriteDao` 后 `WorldPoint`
  对齐 `ProcessPojo`，第 3 步基线 13 → 12。
- 全 18 步 exit=0（第 3 步 `allowlist=12`、第 14 步
  `refs=172 / targets=58 / allowlist=34`、第 15 / 17 步零违规）、
  全库测试 exit=0、`openspec validate --changes --strict` / `--specs`
  通过（210 spec），5 个 `.proto` 与只读外部源码零改动。

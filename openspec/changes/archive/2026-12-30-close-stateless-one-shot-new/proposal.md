# Proposal

## Why

里程碑 B / M2-5 第二十个子批：剩余 13 条 runtime-owner 中，两处被构造类
`HeroGoodsSlotService` / `AStarPathFinder` 无实例字段、无自身状态写入，
属于「一次性 `new` 后立刻调用一个方法」的 C 类形态。前者有 `public void
setGoodsSlot` 不能按 J10 只读化后注入，因此共同归一为静态调用，
不新增跨族字段 / 构造参数，也不混入有限具名例外集合。

## What Changes

- `HeroGoodsSlotService` 9 个方法、`AStarPathFinder` 8 个方法改 `static`，
  类级 Javadoc 补记静态入口约束。
- `GoodsSlotTable` 改静态调用，删 `BattleUnitMovementService` 的
  `static final A_STAR` 字段并改静态调用；6 个测试文件 18 处同步改静态调用。
- `NavigationService` 的图注入形态与 `GameUnitQueryService` 兜底构造链零改动。
- 单轨基线销 2 条（13 → 11），主 spec 新增 S35 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「无状态规则 / 算法服务的一次性 new SHALL 归一为静态调用」Requirement 与 S35 Scenario。

## Impact

- 代码：2 个生产类改静态 + 2 个调用类 + 6 个测试文件 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步无新增锚点，第 14 步跨族引用零变化；
  第 18 步 hits 与 allowlist 同降 2 条；第 3 步 16 条 /
  第 13 步 8 条 / 第 15、16、17 步保持绿。
- **BREAKING**：方法改 `static` 属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第二十个子批，销 2 条（13 → 11）；全 18 步 exit=0
  （hits=11 / allowlist=11）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

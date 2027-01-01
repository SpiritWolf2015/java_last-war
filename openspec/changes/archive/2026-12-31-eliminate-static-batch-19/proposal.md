# Proposal

## Why

里程碑 S-19 第十九批：收口两个无跨族阻塞的同族簇 `ProcessNpcQueryDao`(20)
与 `Vector3WriteDao`(3)，销 2 条基线（31 → 29，431 → 408 方法）。

## What Changes

- 两个 dao 改实例方法 + `final`；`ProcessNpcQueryDao` 注入到 `NpcService`
  （已实现 `NpcAccess` 的 @BattleScope 实例），`Vector3WriteDao` 注入到
  `Vector3Service`（已实现 `Vector3Access` 的 @BattleScope 实例），
  均为同族注入，不新增第 14 步跨族引用。
- 25 处静态调用改实例形式，约 140 处测试 / 夹具创建点补参数与 import；
  编译一次通过，Dagger 无 `MissingBinding`，第 18 步 `hits=0`。

## Impact

- 第 19 步 `files=29 methods=408 allowlist=29 violations=0`；
  第 14 步 `refs=174 targets=63 allowlist=34 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-19：已实现窄接口的 @BattleScope 实例再注入同族 dao 时无额外门禁成本，
  可作为后续簇的收尾形态；工具自动补齐创建点与 import 已稳定。
- 剩余 29 类多为 InBattle 目标与 Process 调用方混合的跨族簇，
  继续按 S-17/S-18 的窄接口形态推进。

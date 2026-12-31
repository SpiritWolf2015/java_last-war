# Proposal

## Why

里程碑 `milestone-j10-cross-scope-closure` 第一子批（J10-1）。第 14 步 45 条登记目标中
11 个按 `readonly_reasons()` **只差 `non-final-class`**：无状态 service / 工厂，
无可变字段、无裸数组、无非不可变集合、无 `MUTATOR_RE` 命中的 mutator、
无 `public void` 方法。按 4.1.3（J10）「跨契约族引用的目标类型 SHALL 为发布后只读」
与第十六批 `readonly-cross-scope-targets` 先例，补 `final` 即可达成只读并由
`READONLY_TARGET_REGISTERED` 强制销项。

## What Changes

- 11 个目标由 `public class` 改为 `public final class`，类级 Javadoc 不变，
  `@Inject` / `@BattleScope` 注解与构造器逐字保留。
- `cross_scope_dependency_allowlist.txt` 销 11 条（45 → 34），
  `refs=159 / targets=55` 零变化；11 条引用改由只读豁免覆盖。
- 主 spec `cross-scope-di-immutability` 新增 S14 Requirement 与 Scenario，
  里程碑 tasks 1.1 勾选。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「只差 final 的无状态目标 SHALL 只读化销项」
  Requirement 与 S14 Scenario。

## Impact

- 代码：11 个生产类仅类声明加 `final`；测试代码零改动。
- 门禁：第 14 步 `allowlist=34 violations=0`；第 3 步 16 条 / 第 4 步
  `points=356` / 第 11 / 13 / 15 / 16 / 17 / 18 步计数零变化。
- **BREAKING**：类声明加 `final` 属 P6 结构变更，发布 SHALL 走停服更新，
  不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-31）

- J10-1 第一子批：11 个只差 `final` 的无状态目标只读化，
  `cross_scope_dependency_allowlist.txt` 45 → 34，`refs=159 / targets=55` 零变化。
- 全 18 步 exit=0、全库测试 exit=0、
  `openspec validate --changes --strict` / `--specs` 通过（210 个 spec），
  5 个 `.proto` 与只读外部源码零改动。
- 主 spec `cross-scope-di-immutability` 同步 S13（里程碑路线）与 S14（本批），
  里程碑 tasks 1.1 勾选；`final` 属 P6 结构变更，发布走停服更新。

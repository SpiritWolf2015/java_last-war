# Proposal

## Why

里程碑 B / M2-5 第二十一个子批：剩余 11 条中，`DamageEffect|DamageService`
是运行期效果对象的字段初始化，可沿已有的
`BattleGraphInitializer` → `BattleEffectFactory` → `SkillEffectFactory`
后置 bind 链下传，且不新增跨契约族字段 / 构造参数。本批同时实证了
`GameUnitQueryService` 6 条静态兜底调用链迁移的阻断原因并回退，
结论留档给后续专门子批。

## What Changes

- `DamageService` 补 `@Inject` 无参构造；`BattleGraphInitializer` 加构造参数并在
  `initialize()` 调用 `bindDamageService(...)`；`BattleEffectFactory` 只以方法参数转发，
  `SkillEffectFactory` 与 `DamageEffect` 改构造参数接收。
- 11 处 `DamageEffect` 测试构造显式提供 `DamageService`，
  `QuerySupport.factory()` 增加 bind。
- 单轨基线销 1 条（11 → 10），主 spec 新增 S36 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「运行期效果对象的伤害服务 SHALL 经逐级 bind 下传」Requirement 与 S36 Scenario。

## Impact

- 代码：5 个生产类 + 5 个测试文件 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步 `points=355 compliant=293 exempt=62 violations=0`；
  第 14 步跨族引用零变化；第 18 步 hits 与 allowlist 同降 1 条；
  第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步保持绿。
- **BREAKING**：构造签名变化属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第二十一个子批，销 1 条（11 → 10）；全 18 步 exit=0
  （hits=10 / allowlist=10）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

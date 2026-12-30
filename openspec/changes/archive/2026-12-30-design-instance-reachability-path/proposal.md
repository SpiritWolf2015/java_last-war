# Proposal

## Why

里程碑 B / M2-5 第二十三个子批。第二十二批 design D3 实证：`GameUnitQueryService`
6 条静态兜底不能单独收口，44 处静态形式调用点也不能简单改成
`unit.getBattleSession()`；下一子批 SHALL 先设计这些调用点的**实例可达路径**
（窄接口 / 方法参数 / 工厂下传），再收口 6 条基线。

本批按 A / B / C 三类宿主分别实证门禁约束并落地可达路径：
A1 `GoodsSlotTable`（`InBattleDao`）不能注入 `InBattleService` 或能力域窄接口字段，
须走方法参数下传；B 组 `ProcessService` 不能注入跨族 InBattle 类型，须走同族
静态路由 + 同族字段 / 后置 bind；C 组无契约运行期值对象可沿既有
`BattleEffectFactory` 的 `accessFallback` 逐级下传。

## What Changes

- 新建 `process/BattleUnitAccessRouting`（`ProcessService` 纯静态无状态工具），
  承接 `session != null ? session : fallback` 的同族路由。
- `HeroAutoAttackService` / `BattleGoodsRuleService` 注入 `GameUnitQueryService`；
  `GoodsSlotTable` 8 个具名入口改以方法参数接收能力域窄接口；
  `BattleUnit*Service` / `DamageService` 按同族字段与后置 bind 拿 fallback。
- `BattleEffectFactory` 把 `accessFallback` 下传给 `BuffInstance` /
  `PassiveSkillInstance` / `AttributeModificationRecord` / 三个 `PassiveEffect*`。
- `GameUnitQueryService` 3 个能力域入口改实例方法委托
  `accessFallback`，删除 6 个 `new` 兜底，单轨基线 10 → 4。
- 主 spec 新增「44 处调用点 SHALL 有合规实例可达路径」Requirement 与 S38 Scenario。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增实例可达路径 Requirement 与 S38 Scenario。

## Impact

- 代码：约 30 个生产文件与少量测试夹具；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 18 步 `hits=4 / allowlist=4`；第 4 步 `inject@` 锚点数守恒；
  第 14 步跨族引用计数零变化；第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步保持绿。
- 架构：触及 A2（依赖方向）、A4（单一职责）、A5（开闭）、A10（一文件一主体）。
- **BREAKING**：构造器签名与字段形态变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第二十三个子批：44 处调用点按 A / B / C 三类宿主建立合规实例可达路径，
  `GameUnitQueryService` 3 个入口改实例委托、6 个 `new` 兜底退场，
  单轨基线 10 → 4；`RUNTIME_OWNER_CREATIONS` 与 `NAMED_ASSEMBLY_FACTORIES` 零变化。
- 全 18 步 exit=0（第 18 步 hits=4 / allowlist=4）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 实施中的两处实证订正见 design D3 / D7：路由类按 X3 判据不声明契约；
  `QuerySupport.buffManagerFactory()` 补后置 bind 消除 standalone Buff 心跳 NPE。

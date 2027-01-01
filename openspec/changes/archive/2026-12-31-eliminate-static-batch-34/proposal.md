# Proposal

## Why

里程碑 S-34 第三十四批（收官）：收口 `HeroService`(35) / `HeroWriteDao`(15)，
基线 2 → 0、50 → 0 方法，随后转纯全量硬门禁并归档里程碑。

## What Changes

- 两类改实例方法 + `final` + 去 `@BattleScope`；`HeroService` 经 `@Inject` 构造持有
  dao 具名入口，并实现新增窄接口 `HeroServiceAccess`（34 方法签名）。
- `HeroServiceAccess` 的 `@Provides` 挂 `SceneMiscModule` 与 `BattleCapabilityModule`；
  6 个调用方按「窄接口字段注入 / dao 具体类型注入 / 方法参数传递」三条路径收口：
  `GoodsSlotTable`（`InBattleDao`）SHALL NOT 持有 service 实现类窄接口（J5 硬门禁），
  改由 `BattleGoodsRuleService` 经方法参数传入，沿用该表既有设计。
- `BattleHeroAssistService` 的 `@Inject` 委托构造保持 `this(...)` 首句；
  `RobotUseSkillAction` 的 `resolveGoodsPosIfAny` 由 static 改实例方法。
- 测试侧新增 `HeroServices` 夹具，批量切换 148 处 `new HeroService(...)` 与
  相关构造创建点，补 `GoodsSlotTableDaoContractTest` 的方法参数。
- 基线清零后删除 `static_layer_methods_allowlist.txt`；
  `check_static_layer_methods.py` 改为 `evaluate(hits)` 纯全量 `VIOLATION`、
  `--self-test` 九组具名真红含 `ALLOWLIST_FILE_GONE` 等无基线形态锁，
  `StaticLayerMethodContractTest` 改为断言无基线文件 / 无基线读取 / 无销项分支。
- 同步 `openspec/config.yaml`、`change-review.js`、四个 agent 检查表、
  `architecture-principles.md`、规则第 11 节，并新建
  `openspec/specs/no-static-layer-methods/spec.md` 主 spec。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `scanned=1524 files=0 methods=0 violations=0 mode=full`；
  第 14 步 `refs=214 targets=71 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=388 compliant=310`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-34 验证「service 实现类窄接口 + InBattleDao 调用方走方法参数传递」可避开 J5；
  至此 88 类 / 795 方法全部改为实例方法 + DI 注入，跨 34 个子 change 完成。
- 里程碑收官动作：基线文件删除、门禁转纯全量、语义锁与六处执行点同步、
  主 spec 建立、里程碑归档。

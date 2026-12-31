# Design（只差 final 的跨族目标只读化）

## Context（实证）

`readonly_reasons()` 对 45 条登记目标逐一求缺口，11 个只报 `non-final-class`：

| 目标 | 契约 / 注解 | 基线 refs |
|---|---|---|
| `AiConfigFactory` | `InBattleService` + `@BattleScope` | 1 |
| `BattleAiNodeDeps` | `InBattleService` + `@BattleScope` | 1 |
| `BattleEntryAppService` | `ProcessService` | 2 |
| `BattleFinishProtectConfig` | `ProcessService` | 2 |
| `BattleUnitFactory` | `ProcessService` | 3 |
| `BuffManagerFactory` | `InBattleService` + `@BattleScope` | 1 |
| `CampRelationService` | `InBattleService` + `@BattleScope` | 1 |
| `MessageDeserializerScanner` | `ProcessDao` | 10 |
| `NpcAiKindService` | `ProcessService` + `@BattleScope` | 2 |
| `NpcService` | `ProcessService` | 10 |
| `PassiveSkillConfigService` | `InBattleService` + `@BattleScope` | 2 |

兼容性实证：
1. 全库无 `extends <候选类>` 的子类；
2. `BattleFinishProtectConfig` / `BattleEntryAppService` / `BattleUnitFactory`
   在 5 个测试夹具里被 Mockito `mock(...)`，项目使用 inline mock maker
   （启动日志可见 self-attaching），对 `final` 类可 mock；
3. 第十六批 `HeroSkillChaseService` / `GridNavMapFactory` 已验证 Dagger 对
   `final` 类的 `@Inject` 构造仍生成 binding；
4. `readonly_reasons()` 的 `MUTATOR_RE` / `PUBLIC_VOID_RE` 是词法保守判据，
   `PassiveSkillConfigService` 的 `public static void addTriggerType(...)` 修改的是
   方法参数 `cfg`、不改自身状态，本类无字段，加 `final` 后结构上只读。

## Decisions

### D1 11 个类补 `final`

只改类声明 `public class X` → `public final class X`，
不动注解、构造器、字段与方法体。加 `final` 后 `readonly_reasons()` 实测
返回空列表，第 14 步对这 11 个目标报 `READONLY_TARGET_REGISTERED`。

### D2 销 11 条基线，引用由只读豁免覆盖

从 `cross_scope_dependency_allowlist.txt` 删除 11 行（45 → 34）。
`evaluate()` 对未登记且 `readonly == []` 的目标 `continue`，
因此 11 个目标的 35 条跨族引用仍是 `refs=159` 的一部分、由只读豁免覆盖，
SHALL NOT 以抬高计数或改判据放行。`GameUnit|11|4|owner-thread-writable`
作为合法登记保持原样。

### D3 门禁口径与验证

- 第 14 步 `refs=159 targets=55 allowlist=34 violations=0`；
- 第 3 步 16 条、第 4 步 `points=356 compliant=294`、第 13 步 8 条、
  第 15 / 16 / 17 / 18 步计数零变化，全 18 步 exit=0；
- 全库 `mvnw.cmd -q test` exit=0 覆盖 Dagger 注解处理器与 Mockito mock final 类；
- `openspec validate --changes --strict` / `--specs` 通过。

### D4 实施结论（实测）

- 11 个类加 `final` 后第 14 步先如实报 11 条 `READONLY_TARGET_REGISTERED`，
  销项后 `refs=159 targets=55 allowlist=34 violations=0`，
  `GameUnit|11|4|owner-thread-writable` 合法登记保持原样。
- 全 18 步 exit=0；第 3 步 16 条 / 第 4 步 `points=356 compliant=294` /
  第 13 步 8 条 / 第 15、16、17、18 步计数零变化。
- 全库 `mvnw.cmd -q test` exit=0：Dagger 对 `final` 类的 `@Inject` 构造生成
  binding、Mockito inline mock maker 对 3 个被 mock 的 `final` 类均正常；
  `openspec validate --changes --strict` / `--specs` 通过（210 个 spec）。
- 第 6 步结构 diff 报 11 处 P6（`extends` / `implements` 之外的类声明形态），
  report 模式不阻断，按 3.2 发布走停服更新。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：只读目标结构上不可变、依赖方向不变、
基线只减不增、无新文件主体。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。

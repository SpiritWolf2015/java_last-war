# Design（每单位运行态管理器全调用面窄接口收口）

## Context（实证）

J10-17 后第 14 步 `refs=137 targets=46 allowlist=8 violations=0`。
`SkillManager` 与 `StatusEffectManager` 的跨族引用均来自
`UnitRegistry`（InBattleService）的 `Map<Long, Xxx>` 字段：
两者均绑定每单位运行态，不能只读快照化，且调用点多处使用其完整公开方法面。
内存模拟（两张 Map 值类型改无契约窄接口）：`refs=135 targets=44`，
只产 `STALE SkillManager` 与 `STALE StatusEffectManager`，
无 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET`。

## Decisions

### D1 全调用面无契约窄接口

`UnitSkillManagerAccess` / `UnitStatusEffectAccess` 由实现类的 public 方法
签名逐字提取（31 / 21 方法，不含构造器），不声明三族契约；
两个管理器追加 `implements`。

### D2 声明换型与构造点保留

`UnitRegistry` 的两张 Map 与 getter、`BattleUnitLookup` 等接口返回类型、
生产与测试局部变量声明同步换型；`new SkillManager(...)` /
`new StatusEffectManager(...)` 保持具体类型，契约测试中的具体类引用补回 import。
方法体逐字不变，owner 线程归属不变。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 8 → 6，
销项后 `refs=135 targets=44 allowlist=6 violations=0`；
主 spec 新增 S27，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 两个全调用面窄接口（31 / 21 方法）与 43 个文件类型换型后，第 14 步先报
  2 条 `STALE`，销项后 `refs=135 targets=44 allowlist=6 violations=0`，
  与内存模拟一致。
- 编译暴露 3 处遗漏：`SkillManagerTargetResolver` 使用 `SkillManager` 包级方法
  `resolveTargetsForSkill`（不可进接口）故保留具体类型；
  `BattleUnitCombatService` 全限定局部变量改 `UnitSkillManagerAccess`；
  5 行补回具体类 import 前缀后 `test-compile` exit=0。
- 全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
  `openspec validate --changes --strict` / `--specs` 通过。
- 里程碑 tasks 进度同步；主 spec 在子 change 归档后追加 S27。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖按实际调用面收窄、单 owner 线程运行态不变、
编译期与调用点一致、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

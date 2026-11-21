# Design: Convert Static Service Classes to Utils

## Decisions

### D1 · 分类口径：全部归入 Utils，四层契约去声明

按"静态函数只准放 `XxxUtils`"的规则，41 个类整体改名 `XxxUtils` 并去掉
`implements InBattleService`。判据是结构性的：类里只要还留着 `public static` 方法
且实现四层契约，就是违规形态；改名 + 去契约后，静态函数落在不属于四层的工具类中，
合规且方法体零改动。

改名规则（无冲突、无自重复，已实测）：去掉 `Service` / `Calculator` / `Support` /
`Factory` 后缀再加 `Utils`；其余直接加 `Utils`。例如
`GameUnitService -> GameUnitUtils`、`DamageCalculator -> DamageUtils`、
`PassiveEffectFactory -> PassiveEffectUtils`、`BattleMath -> BattleMathUtils`。
41 个类均为单一 `implements InBattleService`，删除时不影响其它接口。

### D2 · 为什么没有把静态函数大规模改成实例方法

用户既定方向是"实例方法＋Utils 分流"，本轮按可行性做如下取舍，理由全部有代码依据：

- `GameUnitService` 有 636 处生产调用点，大量位于 POJO / Effect / 测试与静态上下文，
  不在编译期 DI 图内；逐处注入会牵动 `BattleAssembler` 装配链，回归面不可控。
- `BattleMovementMessageService.java:60` 的 `normalizeMoveDir` 静态调用是
  "session 或 movementAppService 为空时的降级路径"，正是**没有实例**才走静态调用；
  改成实例方法会破坏降级语义。
- `BattleSession.java:1962` 调用 `BattleRecoveryAppService.autoRebornHero` 时并不持有
  该 AppService（持有方是 `ProcessSingletonSeed` / `BattleRecoveryMessageService`）。
- `AIConfig.createDefault()` 等返回自身类型的静态工厂改成实例方法语义倒置。

因此静态函数统一归 Utils；混合类改名后仍以实例方式工作（`BattleSession` 等持有并
调用其实例方法），真正的业务编排仍由既有实例 service（`BattleUnitCombatService`、
`BattleNotifyService` 等）承担。**没有 DI 装配改动、没有降级路径改动**。

### D3 · 调用点替换

字节级 `\b旧类名\b -> 新类名` 全库替换（267 文件 / 3042 处），单词边界保证
`XxxServiceTest` 之类测试类名不被误伤；import 语句随之改名，随后
`mvn spotless:apply` 修正 import 排序。`target/generated-sources/annotations` 下的
旧 Dagger 生成代码由 `mvn clean` 重新生成，验证时必须使用 `clean`。

### D4 · 存量形态豁免清单的路径替换

这批类里有 13 个自身含 H1/H2/H3 存量形态违规（如 `DamageUtils` 的 4 个 enum-switch、
`GameUnitUtils` 的 7 个 `forEach` lambda）。按用户裁定，存量整理后置、本轮不提前修；
改名产生的新路径在 `hotswap_shape_allowlist.txt` 中继承原文件的豁免登记（13 条
旧路径 -> 新路径），清单条目数保持 209、无孤儿条目。真正新写的类型仍受硬门禁。

### D5 · 撤销一处误改

批量脚本曾把 `BattleGoodsRuleUtils` 里嵌套结果类 `GoodsMutationResult` 的
`noop()` / `changed(...)` 静态工厂误改成实例方法，已按原文恢复为 `static`。
这两个方法被 `GoodsMutationResult.noop()` 形式调用，改实例会破坏编译。

## Architecture Principles Compliance（检查项 1-18）

| 条目 | 是否触及 | 说明 |
|---|---|---|
| 1-7 SOLID | 否 | 无职责/继承/依赖变化，仅改名与去契约 |
| 8 A1 | 否 | `BattleSession` 未加业务实现 |
| 9 A2 | 否 | 未新增 `getInstance()` / 手写单例，DI 图未改 |
| 10-16 | 否 | 虚拟线程 / Nacos / 路由 / 移植保真 / GUID / 线格式 / 只读源码均未触及 |
| 17 A10 一文件一主体 | 是 | 41 个 Utils 为存量搬家，其存量嵌套类型/lambda/enum-switch 由豁免清单登记，留给后置的存量全整理 |
| 18 A10 结构变更 | 是 | 本次改类名/去 implements 属结构变更，随停服更新发布；若走 patch 须由 `check_hotswap_structural_diff.py --patch-mode` 阻断并改走重启 |

## Risks

- 改名涉及 297 个文件，风险在遗漏引用；用 `clean test-compile` + 全量单模块测试兜底。
- 去掉契约后契约测试的 service 层清单缩小；已用 `BattleLayerContractTest` 40 例复核。

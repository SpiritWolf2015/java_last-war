## Context

现状（`split-battle-unit-context` 归档后，2026-11-05 实测）：

- `BattleUnitContext` 已是 `extends` 8 个能力域窄接口的空组合，自身零方法声明；
  `BattleSession` 实现全部，`BattleUnitContextContractTest` 锁住 5 条结构不变量。
- 全库仍有 **52 个文件**引用 `BattleUnitContext`：4 个 0 组（契约提供方 / 纯声明）、
  2 个 1 组、24 个 2 组、10 个 3 组、4 个 4 组、5 个 5 组、1 个 6 组、2 个 7 组；
  **46 个跨 ≥2 组**，Java 字段 / 构造参数无法表达交集类型是上一轮未收窄的根因。
- `getSkillFactory` 全库仅 3 处字样：`BattleEffectChainAccess`（声明）、`BattleSession`（实现）、
  `BattleConcurrentLifecycleTest`（断言），**生产调用 0 处**。
- `submitMessage` 共 20 处调用：`ai` 13 / `battle` 7，当前归在 `BattleIdentityAccess`
  （组 6「身份与 ID / 消息边界」）。
- `SkillEffect` 有 8 个子类（`BuffEffect` / `DamageEffect` / `FlyEffect` / `HealEffect` /
  `LeadingEffect` / `LinkEffect` / `RangeEffect` / `SwitchEffect`）；`FlyEffect` 调用
  `resolveBattleSession()`。`BattleEffectManager` 因 `bindBattleSession(BattleUnitContext)`
  在 3.2 被回退。

## Goals / Non-Goals

**Goals:**

- 让跨组消费方按所需窄接口收窄（不再依赖聚合契约），且保持编译期类型安全
- 回补 `BattleEffectManager`，解除 3.2 的登记项
- 清理零调用的 `getSkillFactory`，或给出保留的显式理由
- 对 `submitMessage` 的分组归属做出定稿决策并落地
- 保持战斗语义、协议、数值与 C++ 对齐结论完全不变

**Non-Goals:**

- 不改 `BattleSession` 的职责边界（A1）
- 不按调用方新建「组合接口」——`split-battle-unit-context` 的 D1 已否决该做法
- 不改 Dagger 装配拓扑、不动 `BattleAssembler` 的创建顺序
- 不引入进程级单例 / 全局反查表 / 裸虚拟线程
- 不做全库一次性重写（分批验证）

## Decisions

### D1 · 跨组消费方用「多字段 / 多构造参数」而非交集类型

同一 `BattleSession` 实例可按需要同时注入到多个窄接口字段（或构造参数）。
替代方案：泛型交集 `<T extends A & B>`（每处方法签名都要改、可读性差）、
按调用方建组合接口（违背 D1、随调用点增减反复调整）、保持聚合契约（无收窄收益）。
选择多字段：类型安全、无需新接口、与既有 `BattleAssembler` 传参方式一致。
分批顺序按跨组数从少到多（2 组 24 个 → 3 组 10 个 → …），每批跑定向测试。

### D2 · `SkillEffect` 继承体系按「最宽子类需求」定基类返回类型

`FlyEffect` 等子类需要 identity / notify / space 多组能力，`resolveBattleSession()`
的返回类型必须覆盖全部子类；因此基类保留一个「全能力视图」字段，
但 `bindBattleSession` 的参数可收窄为调用方实际持有的窄接口
（`BattleEffectManager` 持有 `BattleIdentityAccess`，经装配传入后再在基类内部向上转）。
替代方案：把 8 个子类逐个改成多字段（改动 8 个文件 + 基类，风险高）；
本 change 先只回补 `BattleEffectManager`，子类体系的彻底拆分登记为后续候选。

### D3 · `getSkillFactory` 以「是否有真实调用点」为唯一判据

按项目「移植前先查 C++ 调用点 / 不照抄死代码」原则：先全库（含测试、全限定名、反射）
确认零调用，再从 `BattleEffectChainAccess` 与 `BattleSession` 移除，
并同步 `BattleConcurrentLifecycleTest` 的断言（改为断言其余 3 个工厂）。
若发现测试或反射依赖，则保留并在文档写明理由，不静默删除。

### D4 · `submitMessage` 独立成第 9 组的判据

入站消息提交是线程边界能力，与身份 / ID 不同域；20 处调用集中在 ai 与 battle。
决策：新增 `BattleMessageGateway`（第 9 个窄接口），把 `submitMessage` 从
`BattleIdentityAccess` 移出，聚合契约 `extends` 9 个窄接口；
由 `BattleUnitContextContractTest` 扩充断言锁住 9 个接口。
替代方案（保持在组 6）会导致「身份」接口混入消息边界能力，违背 ISP。
若调研显示拆分导致大量跨组文件反而变多，则在 1.x 记录理由并回退到保持现状。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。消息边界独立成组、跨组依赖按能力拆分。 |
| 2 | OCP | 触及并改善。新增能力只加窄接口绑定，不改已有调用方。 |
| 3 | LSP | 不涉及。`BattleSession` 仍是唯一实现。 |
| 4 | DIP | 触及并改善。调用方依赖多个抽象窄接口而非聚合契约。 |
| 5 | ISP | 触及并改善。这是本 change 的核心：跨组调用方不再看到全部能力。 |
| 6 | LoD | 触及并改善。消除「经聚合契约取用」的间接链。 |
| 7 | CARP | 不涉及。无组合 / 继承语义变化。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足。不改 `BattleSession` 职责边界。 |
| 9 | A2 禁止 getInstance / 手写单例 | 满足。不引入静态入口。 |
| 10 | A3 VirtualExecutors | 不涉及。线程模型不变。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 C++ 语义 | 不涉及（纯重构）。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。不读写 `cpp_lastwar` / `unity_lastwar`。 |

## 落点（按 `BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 第 9 个窄接口 | `battle/world/BattleMessageGateway.java` | 运行态与数据模型的对外契约 |
| 零调用方法清理 | `battle/world/BattleEffectChainAccess.java`、`battle/manager/BattleSession.java` | 契约与实现 |
| 继承体系回补 | `battle/effect/BattleEffectManager.java`、`skill/SkillEffect.java` | 非 tick 的业务服务 / 运行时对象 |
| 跨组调用方收窄 | `ai/`、`battle/system/`、`effect/`、`skill/` 等 | 跟随被改类的领域归属 |
| 装配传参 | `battle/di/BattleAssembler.java` | 装配层，不进 `BattleSession` |
| 契约测试 | `scene-server/src/test/.../battle/world/` | 跟随被测契约 |

## Risks / Trade-offs

- [46 个跨组文件分批改动，多字段注入可能漏掉同包 / 反射引用] → 每批前全量 grep
  `BattleUnitContext` 并核对全部匹配，改完复核残留数。
- [`SkillEffect` 基类返回类型收窄会牵连 8 个子类] → 按 D2 只回补 `BattleEffectManager`，
  子类体系登记为后续候选，不在本 change 一次性重写。
- [`getSkillFactory` 可能被反射或配置间接引用] → D3 先做全库四维核查再决定删 / 留。
- [新增第 9 组会让部分跨组文件的组数变多] → 1.x 调研后用数据决策，必要时回退到保持现状。

## Migration Plan

1. 调研定稿（第 1 章）→ 2. 零调用清理与第 9 组落地（第 2/3 章）→
   3. 继承体系回补（第 4 章）→ 4. 跨组消费方分批收窄（第 5 章）→ 5. 验证 → 6. 归档。
2. 每批独立提交、逐批跑定向测试；不改 Dagger 装配时序，无运行时迁移。

## Open Questions

- `submitMessage` 独立成组后，46 个跨组文件的组数分布是否明显恶化？（1.x 用数据回答）
- `SkillEffect` 8 个子类的彻底拆分是否值得单开后续 change？（4.x 结束时评估）
- `getSkillFactory` 若测试侧有依赖，是改测试还是保留方法？（2.x 结论）

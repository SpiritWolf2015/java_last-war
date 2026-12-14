# Design

## Context

现状实测（`scene-server/src/main/java/.../sceneserver/`）：44 个 `*Utils`、4898 有效行、451 个 static 方法、317 个外部 Java 文件 / 3539 处引用点；其中 `battle/` 子包 17 个，3 个带实例字段（`BattleGoodsRuleUtils`、`BattleMovementAppUtils`、`BehaviorNodeUtils`）。`common` 模块只有 `NetUtils` / `EnvironmentUtils` / `ReflectionTestUtils` 三个通用工具类，是目标态样板。

三处门禁把 `Utils` 后缀写成豁免：`check_layer_hygiene.py:72` 的 `J2_EXEMPT_SUFFIXES`、`check_di_contract_coverage.py:68` 的 `NON_DI_SUFFIXES`、以及 `BattleLayerContractTest` 的"声明即纳入"。`layer-hygiene` 主 spec 更明确写「`*Utils` 静态工具调用不是实体实例写，SHALL NOT 计入 J7」，因此业务 Utils 直接写实体不会被拦。

参照链路：`BattleGoodsService.java:25` 已是 `buyGoods(long userId, int typeId)` 的 id 入口，经 `BattleCommandExecutor` 投具名命令到 battle owner 线程；`runBuyGoods` 的 `resolveHero()` 把 id 解析成 `Hero` 后传给 `session.getGoodsRuleService().buyGoods(hero, typeId)`，随后 `BattleGoodsRuleUtils` 用 `HeroUtils` / `GameUnitUtils` / `HeroGoodsSlotUtils` 静态工具与 20+ 处 `hero.setXxx(...)` 直接写实体。

现有可复用基础设施：`UnitTable`（`InBattleDao`，529 有效行，66 个 `updateXxx(long id, ...)` 具名入口）**无任何道具槽位入口**；`GoodsManager`（`InBattleDao`）只管物品配置；`BattleDataSource` 持有单场战斗实体表。外部引用点分布极不均衡（`GameUnitUtils` 1684 处，最小 2 处），必须按调用点从少到多分批。

## Goals / Non-Goals

**Goals:**
- 给出可判定的 J8 判据，使 `*Utils` 只承载与游戏业务逻辑无关的通用工具，并让新增业务 Utils 即被阻断。
- 给出 44 个业务 Utils 的四层归位方案与分批顺序，每批可独立验证、独立本地 commit。
- 给出 DAO 所有权收口的可复用形态，并以 `buyGoods(heroId, itemTypeId)` 为首批样板。

**Non-Goals:**
- 本轮不写业务 Java 代码（规划产物 only）。
- 不改 `common` 的 3 个通用工具类，不改 `cpp_lastwar` / `unity_lastwar`。
- 不改 C++ 语义、不改线格式、不改消息 ID；不改 `BattleSession` 职责边界。
- 不把 `Utils` 后缀整体废除（通用工具类仍保留），也不新增 Spring 容器注解 / 手写单例 / 静态兜底。

## Decisions

### D1 · J8 判据口径：按「与游戏业务逻辑的耦合」而非后缀或 static 数量

判据（可枚举、可回归）：`*Utils` 源码命中任一条即属业务 Utils —— ① import 或引用 `sceneserver` 业务包内的游戏领域类型（`Hero` / `GameUnit` / `Battle*` / `Goods*` / `Skill*` / `Attribute*` / `Position` / `Vector3` / `Impact*` 等）；② 持有非 static 实例字段或构造器注入战斗能力域窄接口；③ 方法签名出现游戏领域类型；④ 引用 protobuf 战斗消息或配置下行类型。

反过来，只有"纯值对象 / 枚举 / 数学 / 网络 / 环境转换且不引用游戏领域类型"的 `*Utils` 才保留 J2 / J7 豁免。判据只看源码结构，不看类名是否像 `MathUtils`（`battle/util/BattleMathUtils` 实测引用战斗属性类型，属业务 Utils）。

**备选**：按 static 方法数量或按包路径判定 —— 已否决，44 个类里 41 个是纯静态，但 38 个仍引用游戏领域类型；按包路径会把 `gameobject/base/Vector3Utils` 这类误放行。

### D2 · DAO 口径：Service 编排 + DAO 具名入口（用户已定）

`buyGoods` 编排仍属 `InBattleService`，只传 `heroId` 与 `itemTypeId`；状态写改由 `InBattleDao` 以主键定位的具名 `updateXxx(long id, ...)` 入口执行。DAO 不承接业务规则编排。

**理由**：`battle-state-datasource` 已规定「业务侧只持主键、写入经具名更新入口」，J7 规定「controller/service 源码 SHALL NOT 出现实体 setter 调用」，SRP 也不允许 DAO 同时做规则判定与通知同步。**备选**：由 DAO 直接暴露 `buyGoods(heroId, itemTypeId)` 承接整条流程 —— 已被用户否决。

### D3 · 首批（`battle/goods`）落点

| 新类 / 归位类 | 包 / 目录 | 契约与依据 |
|---|---|---|
| `BattleGoodsRuleService`（由 `BattleGoodsRuleUtils` 归位） | `sceneserver/battle/system/` | `InBattleService`；非 tick 业务编排按规则 4「系统装配 / 非 tick 业务服务：`battle/system/*Service`」落点 |
| `GoodsSlotTable`（新增） | `sceneserver/battle/world/` | `InBattleDao`；状态仓储按规则 4「运行态与数据模型：`battle/world`」，与 `UnitTable` 同域，单一职责承载道具槽位具名更新入口 |
| `GoodsBuyPlan` / `GoodsMutationResult` / `GoodsUseResult` 等结果载体 | `sceneserver/battle/model/` | `InBattlePojo`；纯数据载体按规则 4「`battle/model`」 |

`UnitTable` 继续承担属性 / CP 类 `updateXxx(long id, ...)`，不把槽位入口塞进去（529 有效行虽未超 2000，但继续膨胀会破坏 SRP）。`BattleGoodsService` 的 `resolveHero()` 改为 `resolveHeroId()`，只把 `userId` 映射成 `long heroId` 交给规则服务；command 对象只带 id 不带实体引用。批 1 实施采用「service 只持主键、读写全经 `GoodsSlotTable` 具名入口」，不引入额外的只读视图接口；结果载体（`GoodsBuyPlan` / 结果类）本批不迁包，留后续批次按落点纪律收敛。

`battle/goods/` 既有 3 个 service 是否同批迁到 `battle/system/`：**不同批**，避免首批扩散；但本批新增类严格落在白名单目录，后续批次按同一落点纪律收敛。

### D3.1 · 常量迁移与跨包可见性（3.1 子批 2 实施订正）

5 个含 `static final` 常量的纯静态类归位前，常量 SHALL 迁到就近**既有** `XxxConsts`（`BattleMoveConsts` / `BattleModelConsts` / `RobotAiConsts` / `BattleSystemConsts`），SHALL NOT 新建近义常量类；实测 4 个目标类内零重复定义。归位到 `battle/system/` 后，原 `ai/robot/` 包的 2 个包级私有条件类（`RobotAlwaysCondition` / `RobotHasLockedTargetCondition`）与 `NearestNode` / `PathSelection` 的构造器 / 字段需升为 `public`，调用侧改用既有 getter；这是跨包归位的必要可见性适配，SHALL NOT 扩大到其它成员。

### D4 · 分批顺序与门禁前置

1. **门禁先行**（批 0）：J8 判据 + `--self-test` 真红 + `LayerHygieneContractTest` 语义锁 + 44 条只减不增存量基线（STALE 销项、相对 `origin/main` 变更文件 CHANGED 阻断）+ 五处执行点接线。CI 保持绿，新写业务 Utils 即被拦。
2. **首批样板**（批 1）：`battle/goods` 域（`BattleGoodsRuleUtils`、`HeroGoodsSlotUtils` 及 `BattleGoodsService` 编排链），外部引用点少（11 / 66 级别），验证"Service 编排 + DAO 具名入口"形态。
3. **按外部引用点从少到多推进**：2~20 引用点的小类（`passive/`、`effect/`、`skill/`、`battle/model/`、`battle/move/` 等）→ 20~120（`damage/`、`ai/`、`battle/combat/`、`battle/space/`）→ 98~283（`passive/PassiveSkillConfigUtils`、`Vector3Utils`、`GameObjectUtils`、`HeroUtils`）→ 最后单独一批 `GameUnitUtils`（1684 处）。
4. 每批：定向 `-Dtest=` 回归 + `python scripts/ci/check_all.py` 12 步 + 基线销项 + 单独本地 commit（不 push）。

**备选**：按包目录一批做完（如整个 `gameobject/`）—— 已否决，`GameUnitUtils` 单点 1684 处会一次性牵动 300+ 文件，回归面不可控。

### D5 · 门禁接线与基线

`check_layer_hygiene.py` 增加 J8 与 `utils_hygiene_allowlist.txt`（44 条，格式带 `reason`）；判据与线程归属规则 7 的 `thread_ownership_contract_scope_allowlist.txt` 同构：只减不增、STALE 强制销项、改动过的文件 CHANGED 阻断。3.1 子批因「调用方构造期创建实例」触及 7 个仍在基线内的后续批次文件，两份基线给这些条目登记 `adapter` 标记：仅适配性改动不触发 CHANGED 阻断，条目仍须命中判据、后续批次销项时一并移除标记，由两个门禁的 `--self-test` 真红锁定。J8 与 J1~J7 一样接 `check_all.py` 第 11 步；规范条款同步到 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2、`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、4 个 agent 检查表、`openspec/architecture-principles.md` 检查项 19。

## Risks / Trade-offs

- [3539 处引用点、批量改名与签名变更易漏改] → 每批 `-Dtest=` 定向回归 + 全套 `check_all.py`；`BattleGoodsService` 的 `userId → heroId` 映射经现有 `getPlayerHeroObjGuid(userId)` 保持，不改 C++ 语义。
- [J8 判据误伤通用工具类] → 判据限定 `scene-server` 业务包类型集合与"业务运行态字段"，`common` 的 `NetUtils` / `EnvironmentUtils` / `ReflectionTestUtils` 不在扫描范围；`--self-test` 含"通用工具放行"真红。
- [归位后 J7 暴露大量实体 setter 调用] → 实施实测 J6/J7 已生效（`GameUnit implements InBattleEntity`），44 条存量里有 2 个 `J7+J8` 组合（`BattleGoodsRuleUtils`、`GameUnitUtils`）；批 0 已让 J8 基线一并覆盖该组合（归位时仍须收口 J7），每批归位必须同步把写操作收口到 DAO 具名入口，不能只改名补契约。
- [新增只读视图接口需 `Hero` 实现，会触发契约作用域交叉校验的 CHANGED 阻断] → 批 1 改为「service 只持 `long heroId`，全部读写经 `GoodsSlotTable` 具名入口」，不修改 `Hero`、不引入 `HeroGoodsView`，避免扩大到 `gameobject/` 批次。
- [结构变更与热更冲突] → 改类名 / 方法签名 / `implements` 属 P1/P5/P6，按 `JVM热更友好编码规范.md` 随停服更新发布；`HOTSWAP_PATCH_MODE=1` 下由 `check_hotswap_structural_diff.py` 阻断并改走重启。
- [规模红线] → 归位后的类 SHALL ≤2000 有效行 / 单方法 ≤200 有效行；`GameUnitUtils` 1071 有效行拆分时按职责切成多个 `InBattleService` / `InBattleDao`，SHALL NOT 加进 `java_size_allowlist.txt`。

## Migration Plan

1. 批 0 上线 J8 门禁与基线，CI 保持绿（存量登记、新写代码受拦）。
2. 批 1~N 逐批归位、销项、验证、本地 commit；每批随停服更新发布，不与 patch 混发。
3. 基线清空（0 条）后，把 J8 转为纯全量硬门禁（无基线），并同步 `openspec/specs/layer-hygiene/spec.md`。
4. 回滚：单批改动可由本地 commit 反向恢复；基线按只减不增 + STALE 反查，SHALL NOT 通过加条目回滚。

## Architecture Principles Compliance（检查项 1-20）

| # | 触及 | 说明 |
|---|---|---|
| 1 SRP | 是 | 业务 Utils 拆为编排 Service / 状态 DAO / 纯 Pojo，通用 Utils 只做与业务无关的转换 |
| 2 OCP | 是 | 新增 J8 判据以扩展门禁实现，不改 J1~J7 既有语义；归位通过新增类而非改 `BattleSession` |
| 3 LSP | 否 | 不引入继承体系 |
| 4 DIP | 是 | 业务侧依赖 `InBattleService` / `InBattleDao` 契约与能力域窄接口，SHALL NOT 依赖静态工具类实现 |
| 5 ISP | 是 | 归位类恰好一个层次契约；能力域窄接口按既有 `BattleCapabilityBundle` 收窄 |
| 6 LoD | 是 | 依赖单向 controller → service → dao → pojo，业务侧不穿透 DAO 容器 |
| 7 CARP | 是 | 构造器注入组合，不新增继承 |
| 8 A1 | 是 | `BattleSession` 只保留参数校验、线程门禁与单行委托；DAO 只在 battle owner 线程写 |
| 9 A2 | 是 | 无 Spring 容器注解、无 `getInstance()` / `static INSTANCE`；依赖由编译期 DI 图 / `@BattleScope` 对象图构造注入，XML 只在启动期读一次 |
| 10 A3 | 否 | 不新增异步；沿用既有 `BattleCommandExecutor` 命令通道 |
| 11 A4 | 否 | 不加静态兜底 / 静默降级 |
| 12 A5 | 否 | 不改路由 |
| 13 A6 | 否 | 不改 C++ 语义、不照抄死代码；`buyGoods` 行为保持，仅改数据所有权 |
| 14 A7 | 否 | 不改 GUID / objIdx 方案 |
| 15 A8 | 否 | 不改线格式 |
| 16 A9 | 否 | 只写 `java_last-war`，外部源码只读 |
| 17 A10 | 是 | 新增类一文件一主体、无嵌套类型 / 匿名类 / lambda / 方法引用 / switch；新文件名见 D3 表 |
| 18 A10 | 是 | 改类名 / 签名 / `implements` 属结构变更，随停服更新，patch 模式下由 diff 审查阻断 |
| 19 4.1.2 | 是 | 归位类满足 J1~J7：常量归 `XxxConsts`、恰好一个契约、后缀与层次一致、无无效 `transient`、跨实体只存主键、service 源码不写实体；J8 为本 change 新增判据 |
| 20 规模 | 是 | 归位类 ≤2000 / ≤200 有效行，不扩 `java_size_allowlist.txt` |

## Open Questions

无。DAO 口径已由用户明确为「Service 编排 + DAO 具名入口」，分批节奏与判据口径见 D1 / D2 / D4。

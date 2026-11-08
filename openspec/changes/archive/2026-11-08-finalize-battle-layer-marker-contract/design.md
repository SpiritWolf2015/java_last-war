## Context

### 「渐进填充」登记与约束层的矛盾（全库实测）

| 侧 | 位置 | 表述 |
|---|---|---|
| 叙述层（未来时） | 4 个 `InBattle*.java` Javadoc `:6` | 「当前为标记接口，不声明任何方法；四层重构完成后再按该层实际需要补充方法」 |
| 叙述层（未来时） | `.codebuddy/rules/BattleSession拆分开发规则.md:48` | 「当前为空标记接口，重构完成后再按各层需要补充方法」 |
| 叙述层（历史快照） | `battle-scoped-message-routing` `design.md:18/85`、`proposal.md:9`、`baseline-findings.md:158`、`layer-class-mapping.md:3` | 「接口当前为空、后续渐进填充」「明确标注渐进填充未完成」 |
| 约束层（硬性现状） | 主 spec `battle-layer-dao-service-declaration:47` + scenario `:54`、`battle-layer-coverage-closure:37` | 「四个层次契约接口 SHALL 保持为空标记」 |
| 约束层（硬性现状） | `BattleLayerContractTest.java:519` `contractsAreEmptyMarkersWithoutGlobalLookup` | 断言四接口 `getDeclaredMethods().length == 0` 且 `getDeclaredFields().length == 0` |
| 约束层（硬性现状） | `architecture-reviewer.md:52` | 「空标记接口当前不声明方法是否保持，未被当作业务接口滥用？」 |
| ISP 判定 | `message-routing:182`、`dao-service:137`、`coverage:305`、`pojo-anemia:708` | 四个架构原则表均判「保持空标记，不强迫实现用不到的方法」为满足 / 改善 ISP |
| 主 spec scenario | `battle-layer-contract:21` | 「层次契约接口为空时仍可声明」 |

### 共性方法实测（python 逐文件，覆盖率 ≥50%）

| 层 | 类数 | 共性方法 |
|---|---|---|
| controller | 25 | 仅 `handle`（23 个），且已由 `BattleMessageHandler` 子接口声明 |
| service | 165 | **零** |
| dao | 6 | **零** |
| pojo | 44 | **零** |

全库唯一 `extends InBattle*` 的角色子接口为
`BattleMessageHandler extends InBattleController`（`battle/processor/BattleMessageHandler.java:13`），
自带 `void handle(long, int, byte[], ChannelHandlerContext)`。即项目实际已形成
「**空标记管层次归属 + 角色子接口 / 能力域窄接口管能力契约**」的分工：
`battle/world` 下 12 个能力域窄接口、`BattleMessageHandler` 都是后者。

结论：「按各层实际需要补充方法」在 3 个层没有真实候选，补方法只会是生造的样板方法或
`default` 空壳，且强迫 218+ 实现类实现会直接违反 ISP。

## Goals / Non-Goals

**Goals**：把「渐进填充」候选按 ISP **显式定稿关闭**；叙述层（4 接口 Javadoc + 规则 §4.1）
对齐约束层；新增一条可校验约束固化结论；零行为变更、零生产代码改动。

**Non-Goals**：不给四个层次契约接口添加任何方法或字段；不改主 spec 的 requirement 语义、
不改契约测试断言、不改生产代码 / 方法签名 / 层次声明；不回改已归档 change 文档；
不改三处强制执行点（已复核无矛盾措辞）；不新建类、不新增依赖。

## Decisions

### D1 · 定稿关闭，而非补方法

依据：① 实测 service / dao / pojo 三层零共性方法，无可补的真实能力；
② 唯一共性 `handle` 已由 `BattleMessageHandler` 角色子接口承载，上提到 `InBattleController`
会强迫 `BattleMessageRouter` / `BattleMessageOutbound` 等不处理单条消息的类实现它，违反 ISP；
③ 主 spec、契约测试、评审表、四个 change 的 ISP 判定均已把空标记钉为现状。
「渐进填充」是 2026-11-06 的阶段性设想，已被后续架构演进替代，本 change 兑现为关闭结论，
不静默放过（design 与 proposal 显式登记）。

### D2 · 统一措辞口径

四处 Javadoc 与规则 §4.1 改为同一口径，包含三个要件：
① 按 ISP **永久**保持空标记、不声明任何方法；
② 层间能力方法由角色子接口（如 `BattleMessageHandler`、`battle/world` 能力域窄接口）承载；
③ 「渐进填充 / 重构完成后补方法」候选**已定稿关闭**，四个接口只负责标识层次。
各接口原有的第二句职责说明（controller/service 的「只实现一个层次契约」、dao 的
「不引持久化 DAO」、pojo 的「不承载业务逻辑」）**原样保留**。

### D3 · 主 spec 与契约测试零改动

`battle-layer-dao-service-declaration` / `battle-layer-coverage-closure` 的「SHALL 保持为空标记」、
`battle-layer-contract:21` 的「接口为空时仍可声明」、`contractsAreEmptyMarkersWithoutGlobalLookup`
断言都与关闭结论一致，无需改动；改它们反而会把已定稿的现状重新打开。
新增 capability 只承载「永久空标记 + 角色子接口承载」的正面约束，不产生 requirement 冲突。

### D4 · 三处强制执行点复核后零改动

`openspec/config.yaml:56-57`、`change-review.js:162`、`architecture-reviewer.md:48-52`
经全量 grep 复核：只涉及「实现且只实现一个层次契约 / 依赖单向 / 空标记是否保持」，
无「补方法 / 渐进填充」未来时表述，且与关闭结论同向，故零改动。
`battle-scoped-message-routing` 归档文档（含 `baseline-findings.md:158` 的「未完成」标注）
按「归档文档保留历史」既有定稿保持原样，本 change 的 design 登记该候选已兑现关闭。

### D5 · 行尾 / 格式

实测：4 个 Java 接口纯 CRLF（各 10/10）、规则文件纯 CRLF（113/113）、新建 change 文档纯 LF。
用 Edit 精确替换各自的目标行，Edit 对纯 CRLF 文件保持 CRLF；不整文件转换。
Javadoc 用 `{@code ...}` 标记类 / 包名，不引入新 import；行宽 ≤120，注释中文规则不变。

## Risks / Trade-offs

- **[关闭候选是否违背 2026-11-06 用户拍板]** → 该拍板是「接口当前为空、后续渐进填充」的阶段性设想，
  本项目后续 4 个 change 已用 ISP 判定把它演进为「保持空标记」；本 change 是把叙述层对齐到
  已生效的架构现状，而非推翻决策。design 显式登记依据，可复核。
- **[是否偏保守、没有真正「补方法」]** → 实测三层零共性方法、唯一共性已在角色子接口，
  补方法只能是空壳或违反 ISP；「补 default 标记方法」等替代方案已在候选梳理中列为独立方向，
  若后续确需可在新 change 重新论证，本轮不扩大范围。
- **[新增 capability 是否偏重]** → spec-driven schema 要求 change 有合规 delta spec；
  相比「无 requirement 的占位 delta」（`validate --strict` 判格式失败）或假 MODIFIED delta，
  新增 1 条把现状固化成可校验约束的 capability 成本最低（同 `fix-battle-spec-purpose-sections` D2）。

## Migration Plan

1. 建四个 artifacts（本轮）。
2. Edit 修订 4 个接口 Javadoc 与规则 §4.1；逐文件复核只改目标行、行尾不变。
3. 先 export JDK 21；跑定向 `BattleLayerContractTest`、模块全量、全模块 `mvn test`。
4. `mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
   `openspec validate --changes --specs`；行尾复核。
5. 全部 tasks 勾选后同步新增 capability 主 spec 并归档；归档说明注明「无 C++ 语义变更，
   不同步 SceneServerAnalysis」；单独本地 commit（不 push）。

不做灰度；纯注释 / 文档改动，可用本地 `git revert` 回滚。

## Open Questions

无。矛盾清单、共性方法实测、ISP 判定、执行点措辞、行尾均已实测定稿，无待确认项。

## Architecture Principles Compliance

逐条对照 `openspec/architecture-principles.md`（items 1-16）：

| # | 检查项 | 判定 |
|---|---|---|
| 1 | SRP | 不涉及：无职责拆分，仅注释 / 文档修订 |
| 2 | OCP | 不涉及：无扩展点变化 |
| 3 | LSP | 不涉及：无继承关系变化 |
| 4 | DIP | 不涉及：依赖方向不变 |
| 5 | ISP | **触及并满足**：定稿「永久空标记」，不强迫 218+ 实现类实现用不到的方法；能力方法继续由角色子接口承载 |
| 6 | LoD | 不涉及：无调用链变化 |
| 7 | CARP | 不涉及：无组合关系变化 |
| 8 (A1) | `BattleSession` 只做门禁与 facade | 不涉及：`BattleSession` 零改动 |
| 9 (A2) | 进程级单例只由 Spring 持有 | 不涉及 |
| 10 (A3) | 异步走 VirtualExecutors | 不涉及 |
| 11 (A4) | Nacos 唯一服务发现 | 不涉及 |
| 12 (A5) | 路由按 `(namespace, msgId)` 唯一归属 | 不涉及 |
| 13 (A6) | 完整复刻 C++ 语义、不留死代码 | 不涉及 C++ 语义；纯注释改动不引入死代码 |
| 14 (A7) | 对外 GUID 与内部索引分离 | 不涉及 |
| 15 (A8) | 线格式冻结 | 不涉及 |
| 16 (A9) | 外部源码只读 | 遵守：未读改 `cpp_lastwar` / `unity_lastwar` |

补充：四个层次契约接口仍为空标记，`BattleLayerContractTest` 断言（含 `contractsAreEmptyMarkersWithoutGlobalLookup`
零方法 / 零字段）零改动且继续通过；层次依赖 controller → service → dao → pojo 方向不变。

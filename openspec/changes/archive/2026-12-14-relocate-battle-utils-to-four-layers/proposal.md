# Proposal

## Why

战斗内 44 个 `*Utils` 类全部承载游戏业务逻辑（4898 有效行、451 个 static 方法、317 个外部 Java 文件 / 3539 处引用点），却因三处门禁的 `Utils` 后缀豁免游离在四层契约之外；`BattleGoodsRuleUtils#buyGoods` 接收 `Hero` 实体并直接写实体，违反 DAO 所有权与状态变更收口。目标态是 `*Utils` 只保留与游戏业务逻辑无关的通用工具类，业务能力一律按 controller / service / dao / pojo 四层归位。

## What Changes

- **收窄 `Utils` 职责边界**：`*Utils` SHALL 只承载与游戏业务逻辑无关的通用工具（数学 / 网络 / 环境、纯值对象转换）；引用游戏领域类型或持有业务运行态的类 SHALL 归位四层并声明恰好一个层次契约。新增可判定的 J8 卫生判据，收窄 J2 后缀豁免与 J7 对 `*Utils` 静态调用的无条件排除。
- **44 个业务 Utils 分批归位**：按调用点从少到多、按包分批改为 `*Service` / `*Dao` / 状态载体，补齐层次契约、类名后缀与单向依赖；每批独立跑定向回归与全套门禁、单独本地 commit。
- **DAO 所有权收口**：状态变更 SHALL 经以主键定位的具名更新入口；业务侧只持主键与只读视图。`buyGoods` 作为首批样板，`BattleGoodsService` 只传 `heroId` 与 `itemTypeId`，由 `InBattleDao` 按主键定位实体并写槽位 / CP / 属性。
- **存量基线与门禁接线**：44 个存量错位登记为只减不增的基线（STALE 销项 + 相对 `origin/main` 变更文件 CHANGED 阻断），门禁接 `check_all.py` 第 11 步、`--self-test` 真红、源码语义锁与五处规范执行点。
- **BREAKING**：批量改类名、方法签名与 `implements` 属结构性变更，按 `JVM热更友好编码规范.md` 随停服更新发布，`HOTSWAP_PATCH_MODE=1` 下 SHALL 被阻断并改走重启。

## Capabilities

### New Capabilities

无。复用既有 `layer-hygiene` 能力，避免近义 capability 重复。

### Modified Capabilities

- `layer-hygiene`：新增「`*Utils` 职责边界」判据（J8），并把既有 J2 / J7 需求中对 `*Utils` 的无条件豁免改为「仅与游戏业务逻辑无关的通用工具类」；其余 J1~J7 需求保持原文。

## Impact

- 代码：`scene-server` 的 44 个 `*Utils` 类及其 317 个引用文件 / 3539 处调用点；新增或扩展 `InBattleDao` 具名更新入口；`BattleGoodsService` 编排链与 command 命令对象。
- 门禁与执行点：`scripts/ci/check_layer_hygiene.py`（J8 + 真红）、`LayerHygieneContractTest` 源码锁、`check_all.py` 第 11 步注释、`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2、`openspec/config.yaml` 注入、`change-review.js` 评审维度、4 个 agent 检查表、`openspec/architecture-principles.md` 检查项。
- 原则与约束：SOLID 的 SRP（工具类不再混装业务编排）/ DIP（业务侧依赖下层契约而非静态工具）/ ISP（恰好一个层次契约）；A1（线程边界与职责边界不得下沉，DAO 只在 battle owner 线程写）、A10（一文件一主体、无 lambda / 匿名类 / switch，结构变更随停服更新）；并遵循 `线程归属与零额外加锁规则.md` 规则 7 的契约作用域交叉校验与 `Java源文件规模规范.md` 的 2000 / 200 有效行上限。
- 无刻意偏离既有原则或 A1-A10 的项。

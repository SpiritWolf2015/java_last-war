## Why

上一批 resolve-duplicate-class-names 处理了 common 模块内部的同名类（删掉 5 个零引用冗余实现），
并按治理口径把 8 组**跨模块同名类**留作后续。本 change 对这 8 组做完整核查并处置。

核查结论出乎意料——**8 组里 7 组是安全的共存，只有 1 组是真实缺陷**：

| 组 | 两侧情况 | 判定 |
|---|---|---|
| `BattleState` | central.user 枚举（4 处 import）/ scene.battle.model 枚举（25 处） | 两个独立枚举，各模块自用 |
| `Position` | common.model（带 `distanceTo`/`getDirection`）/ scene.base（lombok DTO） | **语义不等价**，都保留 |
| `QuestManager` | `@Service("central-questManager")` / `@Component`（默认名） | bean 名已错开 |
| `CacheManager` | `@Component("central-cacheManager")` / `@Component("redisCacheManager")` | 显式名已错开 |
| `InventoryManager` | `@Service("central-inventoryManager")` / `@Component`（默认名） | bean 名已错开 |
| `ReportGCMsgHandler` | `@Component("centralReportGCMsgHandler")` / `("sceneReportGCMsgHandler")` | 显式名已错开 |
| `ServerStatusHandler` | `@Component("balance-serverStatusHandler")` / `("central-serverStatusHandler")` | 显式名已错开 |
| **`BattleRoom`** | **两份 `@Entity` 都映射 `@Table("battle_room")`、都无显式实体名** | **真实缺陷，见下** |

**唯一缺陷：`BattleRoom` 的 JPA 实体名冲突。**

- `centralserver.battle.BattleRoom`（65 行，`status` 为 `String`）与
  `centralserver.battle.model.BattleRoom`（147 行，`status` 为 `BattleStatus` 枚举，含 `maxPlayers`/`currentPlayers`）
  **都标注 `@Table(name = "battle_room")`** 指向同一张表，且都没有 `@Entity(name = ...)`。
- JPA 扫描包是**根包**：`DatabaseConfig.java:98` 的 `em.setPackagesToScan("com.gzc.just.play.last.war")`，
  两份实体落在**同一个持久化单元**里。JPA 要求同一持久化单元内实体名唯一，
  两者默认实体名都是 `BattleRoom` → **启动时重复实体名，或后者静默覆盖前者**。
- 使用点只指向 `centralserver.battle.model.BattleRoom`（`BattleManager` import 并使用它）；
  `centralserver.battle.BattleRoom` 无 import、无 Repository、无其它引用。

这不是格式或命名洁癖问题，而是会让持久化层行为不确定的缺陷，因此优先处理。

## What Changes

- **删除 `centralserver.battle.BattleRoom`**（65 行，零引用，`status` 为 String 的旧版本），
  消除同一持久化单元内的重复实体名；保留 `centralserver.battle.model.BattleRoom` 为唯一权威实现。
- **为保留的 `BattleRoom` 补显式 `@Entity(name = "BattleRoom")`**，使实体名不再依赖默认值
  （即便将来再出现同名类，也能立刻暴露而不是静默冲突）。
- **登记其余 7 组同名类的性质与权威实现**到规范文档的「同名类：权威实现清单」，
  明确它们为何共存（显式 bean 名错开 / 语义不同），避免后人误判为冗余而误删。
- **固化两条约束**：
  1. 同一持久化单元内 `@Entity` SHALL 显式指定 `name`；
  2. 同名 Spring bean SHALL 显式指定 bean 名（项目已在做，本 change 把它升为规则）。

**非目标**：

- 不删除其余 7 组的任何一侧——它们要么两侧都活跃，要么语义不等价。
- 不改 `BattleState` / `Position` / 各 handler 的逻辑。
- 不动 JPA 扫描包配置（`setPackagesToScan` 的根包扫描是有意设计，改它会影响所有实体）。

## Capabilities

- **New Capabilities**：无新能力；复用 `duplicate-class-name-governance` spec。
- **Modified Capabilities**：`duplicate-class-name-governance` —— 新增 JPA 实体与 Spring bean 的
  同名消歧要求（此前只覆盖「类是否冗余」的判定，未覆盖「运行时注册名冲突」这一层）。

## Impact

- **代码**：删除 1 个文件（`central-server/.../battle/BattleRoom.java`），
  修改 1 个文件（保留的 `BattleRoom` 加 `@Entity(name = ...)`）。删除前已完成四维核查。
- **风险**：删除 `@Entity` 会影响持久化层，因此验收必须包含
  **全模块编译 + 全模块测试**，并确认 central-server 的 JPA 相关用例通过。
- **依赖面**：仅影响 central-server 模块（`BattleRoom` 只在该模块内使用）。
- **架构原则（A1–A9）**：删除的是 Java 侧自建的旧实体，不涉及 C++ 语义（A6），
  不动消息路由（A7）与线格式（A8）。
- **后续**：8 组全部登记完毕，同名类治理这条线可以闭环。

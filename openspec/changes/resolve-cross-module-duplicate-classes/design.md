## Context

上一批 `resolve-duplicate-class-names`（已归档为 2026-10-31）处理了 common 模块内的同名类：
删除 5 个零引用冗余实现，并留下 8 组跨模块同名类待处理。那批最重要的教训是——
**只统计 import 引用会漏掉活跃使用**（同包引用不要 import、跨模块同包引用也查不到），
连续两次差点误删。本 change 一上手就把四维核查（import / Spring 注解 / FQN 字符串 / 同包与跨模块同包引用）
套用到全部 8 组，结果和上一批的预判很不一样。

### 8 组核查明细

| 组 | 侧 A | 侧 B | 处置 |
|---|---|---|---|
| `BattleState` | `centralserver.user` 枚举，4 处 import | `sceneserver.battle.model` 枚举，25 处 import | 两个独立枚举，各模块自用，都保留 |
| `Position` | `common.model`（`distanceTo`/`getDirection`，有 300 行测试） | `sceneserver.gameobject.base`（lombok `@Data`，72 处 import） | **语义不等价**，都保留 |
| `QuestManager` | `@Service("central-questManager")` | `@Component`（默认名 `questManager`） | bean 名已错开，无冲突 |
| `CacheManager` | `@Component("central-cacheManager")` | `@Component("redisCacheManager")` | 显式名已错开 |
| `InventoryManager` | `@Service("central-inventoryManager")` | `@Component`（默认名 `inventoryManager`） | bean 名已错开 |
| `BattleRoom` | `centralserver.battle`，`@Entity`，65 行，`status` 为 `String`，**零引用** | `centralserver.battle.model`，`@Entity`，147 行，`status` 为 `BattleStatus`，`BattleManager` 使用 | **A 侧删除**（见下） |
| `ReportGCMsgHandler` | `@Component("centralReportGCMsgHandler")` | `@Component("sceneReportGCMsgHandler")` | 显式名已错开 |
| `ServerStatusHandler` | `@Component("balance-serverStatusHandler")` | `@Component("central-serverStatusHandler")` | 显式名已错开 |

**结论：7 组是安全共存，1 组是真实缺陷。** 这与上一批「按 import 数猜冗余」的粗判不同——
项目其实**早就在用显式 bean 名规避同名 Spring bean 冲突**（如 `central-` / `balance-` / `scene` 前缀），
这部分工作已经做过了，本 change 只需把它登记并升为规则。

### BattleRoom 为什么是真缺陷

1. **同表同实体名**：两份都写 `@Table(name = "battle_room")` 指向同一张表，且都没有 `@Entity(name = ...)`，
   默认实体名都是 `BattleRoom`。
2. **潜在冲突路径（冒烟后修正）**：`DatabaseConfig.java:98` 用 `em.setPackagesToScan("com.gzc.just.play.last.war")`
   扫描**根包**——若走这条配置，两份实体都会进入同一个 `EntityManagerFactory`，
   JPA 要求同一持久化单元内实体名唯一 → 重复实体名会启动失败或后者静默覆盖前者，
   而两者字段结构不同（`String status` vs `BattleStatus` 枚举 + `maxPlayers`/`currentPlayers`），
   一旦覆盖就是**静默的持久化行为不一致**。

   **冒烟验证修正了严重性判断**：实际生效的是 `SQLiteDataSourceConfig.entityManagerFactory()`
   （日志确认为它构建 EMF），其 `packagesToScan` 是**具体包列表**（`centralserver.model` / `user.model` /
   `guild.model` / `quest.model` / `inventory.model` / `character.model` / `achievement` / `hero`），
   **不包含 `battle` 或 `battle.model`**。实际绑定的 12 个实体里没有 `BattleRoom` →
   **当前 SQLite 路径下两份实体都不被扫描，暂不发生冲突**。

   因此本缺陷的准确定性是：**冗余 + 隐患**，而非「当前正在发生冲突」。
   删除零引用侧与显式化实体名仍然必要——只要扫描包将来覆盖到 `battle` 包，或走 `DatabaseConfig` 的根包路径，冲突立刻发生。
3. **零引用侧可删**：`centralserver.battle.BattleRoom` 无 import、无 Repository、无 `EntityManager` 引用；
   实际使用的只有 `centralserver.battle.model.BattleRoom`（`BattleManager` 持有 `ConcurrentHashMap<Long, BattleRoom>`）。

## Goals / Non-Goals

**Goals:**

- 消除同一持久化单元内的 `BattleRoom` 重复实体名。
- 登记 8 组同名类的性质与权威实现，让「哪些能删、哪些不能」有据可查。
- 固化两条约束：`@Entity` 显式 name、同名 Spring bean 显式 bean 名。

**Non-Goals:**

- 不删除其余 7 组的任何一侧。
- 不改 `BattleState` / `Position` / 各 handler 的逻辑与注解值。
- 不改 JPA 扫描包配置——根包扫描是有意设计，收窄它会影响所有实体。
- 不重构 `BattleManager`（它用的是保留侧，不受影响）。

## Decisions

**决策 1：删旧实体，而不是给两份都加显式 name**

备选方案「两份都加 `@Entity(name = ...)` 共存」技术上可行（实体名错开即可），
但两份映射同一张表、字段结构不同，长期看是隐患：任何一处 `EntityManager` 操作都可能选错实体。
既然旧侧零引用，删掉它代价更低、语义更干净。保留侧再加显式 `@Entity(name = "BattleRoom")` 防未来回归。

**决策 2：不改 `setPackagesToScan` 的根包扫描**

收窄扫描包看起来能避开冲突，但会影响所有实体的注册，风险远大于删一个零引用类；
而且 all-in-one 聚合场景需要根包扫描。不动它。

**决策 3：7 组安全共存的类全部登记，不动代码**

它们要么两侧活跃、要么语义不等价，改动的收益为零而风险不为零。
正确的处置是把「为什么共存」写进权威实现清单——这正是不误删的保障。
特别地，`Position` 两侧**语义不等价**（一个带行为、一个是纯 DTO），上一批已踩过这个坑，
本 change 在清单里显式标注「不可互相替换」。

**决策 4：把项目既有的显式 bean 名做法升为规则**

`central-` / `balance-` / `scene` 前缀的显式 bean 名是项目已经形成的惯例，
本 change 不发明新做法，只把它写进 spec，让新增代码有据可依。

## Risks / Trade-offs

- **[删除 @Entity 影响持久化]** → 删除前四维核查确认零引用；验收含全模块编译 + 全模块测试，
  并确认 central-server 持久化相关用例通过。
- **[JPA 启动期冲突未被测试覆盖]** → 现有测试未必拉起 `EntityManagerFactory`；
  若测试全绿但仍不放心，可额外做一次 all-in-one 冒烟启动验证（列为 tasks 可选项）。
- **[登记不全导致后人误删]** → 权威实现清单覆盖全部 8 组，且写明「为何共存」。
- **[过度处置]** → 7 组不动代码是本 change 的刻意克制；规范问题不等于必须改代码。

## Migration Plan

1. 删除 `central-server/src/main/java/.../centralserver/battle/BattleRoom.java`。
2. 为 `centralserver.battle.model.BattleRoom` 补 `@Entity(name = "BattleRoom")`。
3. 全模块 `mvn clean install -DskipTests` 编译。
4. 全模块 `mvn test`。
5. （可选）all-in-one 冒烟启动，确认 `EntityManagerFactory` 正常构建。
6. 更新规范文档的「同名类：权威实现清单」，补齐 8 组的性质与权威实现。
7. 回滚：删除 + 1 行注解改动，`git revert` 即可完整恢复。

## 冒烟验证结果与新发现的既有缺陷

按 tasks 5.4 尝试了 all-in-one 冒烟启动（Nacos 可达），结果**启动失败**，但失败原因与本 change 无关：

```
Field serverConnectionManager in BattleSyncAllBattleInfoService required a single bean, but 3 were found:
  sceneConnectionManager / gateConnectionManager / centralConnectionManager
```

即 all-in-one 聚合 8 个包后，`ServerConnectionManager` 的三个 `@Bean` 实例产生注入歧义，
**这是既有的缺陷，与删除 BattleRoom 无关**（一个是 JPA 实体，一个是连接管理器）。
它也解释了为什么冒烟无法完成——all-in-one 当前本来就起不来。

该缺陷**不在本 change 范围**（属 bean 歧义而非同名类），建议另开 change 处理：
给 `BattleSyncAllBattleInfoService` 的注入点加 `@Qualifier`，或标记 `@Primary`。
## Open Questions

- 现有测试是否覆盖 JPA 启动？若未覆盖，是否值得为这类「实体名冲突」补一个启动期冒烟测试？
  本 change 倾向把冒烟启动列为可选项，由人工确认，不强行引入新的测试基础设施。

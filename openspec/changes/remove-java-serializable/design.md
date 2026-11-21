# Design: Remove Java Serializable

## Decisions

### D1 · 删除范围 = 6 + 1

scene-server 的 6 个类是用户点名的 GameObject 体系（含继承链上冗余声明
`serialVersionUID` 的 `GameUnit` / `Hero` / `NPC`，以及 `BattleUserInfoId` /
`BattleRecord`）；`robot-client/RobotClientConfig` 同为无任何使用点的 Java 自造声明，
一并清除。`GameObject` 去掉 `Serializable` 后，子类无需再各自声明 `serialVersionUID`。

### D2 · 保留 common 的 JPA 契约

`common/share/persistence/BaseEntity.java`、`BaseRepository.java`、
`BaseRepositoryImpl.java`、`CacheableRepository.java`、`CacheableRepositoryImpl.java`、
`data/RepositoryFactory.java`、`DataAccessService.java`、
`data/impl/SQLiteDataAccessService.java` 中的 `Serializable` 是
`JpaRepository<T, ID extends Serializable>` 的框架类型约束，删除会导致编译失败，
**任何情况下保留**。本轮只清"无使用点的自造声明"。

### D3 · 删除方式为字节级精确替换

按行删除 `import java.io.Serializable;` 与
`private static final long serialVersionUID = 1L;`，并把 implements 列表里的
`Serializable` token 去掉（保留 `InBattlePojo` / `InBattleService`）。
字节级操作保持各文件原有 CRLF 行尾，避免整文件重写的假改动。

### D4 · checkstyle 与白名单路径漂移

- 删除 import/字段后在 25 个文件留下 2 个连续空行（规则 5），统一压缩为 1 个空行。
- `RangeEffect.java:296` 因 `BattleMath -> BattleMathUtils` 类名变长达到 124 字符，
  折为两行（续行 +4 缩进，规则 6）。
- `check_battle_no_lock.py` 的 ALLOWED 按路径登记，改名后
  `damage/DamageCalculator.java` 变 STALE、新路径未登记，故同步为
  `damage/DamageUtils.java`，并更新 `战斗内线程安全与零额外加锁规则.md` 对应条目。

## Architecture Principles Compliance（检查项 1-18）

| 条目 | 是否触及 | 说明 |
|---|---|---|
| 1-16 | 否 | 无职责/依赖/线程/服务发现/路由/移植保真/线格式/只读源码变化 |
| 17 A10 一文件一主体 | 否 | 本次只删声明与空行，未新增类型 |
| 18 A10 结构变更 | 是 | 删字段与去 implements 属 P1/P6，随停服更新发布；patch 发布须由 `check_hotswap_structural_diff.py --patch-mode` 阻断并改走重启 |

## Risks

- 若未来引入 JDK 序列化缓存，需重新评估；当前全库零使用点，删除安全。
- common 的 JPA 边界误删会编译失败，已在 D2 明确排除并全库编译验证。

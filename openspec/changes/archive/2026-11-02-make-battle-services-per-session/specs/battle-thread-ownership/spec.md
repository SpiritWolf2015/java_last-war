## ADDED Requirements

### Requirement: per-battle 业务 service SHALL 由 BattleSession 装配，SHALL NOT 注册为 Spring 单例

per-battle 业务 service SHALL 作为 `BattleSession` 的成员随战斗创建与销毁，SHALL NOT 注册为
Spring 单例后再用 battleId / 玩家 guid 建索引区分战斗。判定标准是状态归属：状态随战斗生命周期的
（离线保护窗口、节流时间戳、战斗内运行态索引、移动意图等）SHALL 落在战斗内；只有进程级唯一的
（配置表、进程级注册表、连接表、command 队列、按地图共享的缓存）才允许保持单例。

#### Scenario: 单例持有按 battleId 索引的状态

- **WHEN** 某个 Spring 单例持有以 battleId 为 key 的状态表
- **THEN** SHALL 改为 `BattleSession` 装配的实例，并把该状态退化为普通字段
- **AND** SHALL NOT 用 `ConcurrentHashMap` 让多个 battle 线程共享同一实例的状态

#### Scenario: 单例持有按玩家 guid 索引的战斗内状态

- **WHEN** 某个 Spring 单例持有以玩家 guid 为 key 的战斗内运行态（移动意图、节流时间戳等）
- **THEN** SHALL 改为 `BattleSession` 装配的实例
- **AND** 容器 SHALL 使用普通实现（`HashMap` / `HashSet` / `ArrayList`）

#### Scenario: 只写不读的战斗内状态

- **WHEN** 某战斗内状态只有写入与清理、没有任何读取点，且 C++ 原件无对应全局表
- **THEN** SHALL 直接删除该状态及相关方法
- **AND** SHALL NOT 以 per-battle 化的形式保留死状态

#### Scenario: 按地图共享的缓存

- **WHEN** 某缓存的 key 是地图级对象（如 `GridNavMap`），内容与战斗无关、可被多场战斗复用
- **THEN** 允许保持 Spring 单例并保留并发容器
- **AND** SHALL 在字段注释写明共享范围与原因

# Spec Delta

## MODIFIED Requirements

### Requirement: battle 域可变状态 SHALL 有唯一 owner 线程
每场战斗的可变状态（战斗元数据、地图与导航网格、战斗业务状态、生命周期状态）SHALL 归属于该战斗的 battle actor 线程；在该线程内这些状态 SHALL 只被该线程读写、不存在并发；连接线程、进程全局线程、容器启动线程等一切非 owner 线程 SHALL NOT 直接写入这些状态。进程级注册表不属于本条所述的战斗状态，其归属由 `process-global-actor` 约定。

#### Scenario: 战斗稳态逻辑在 owner 线程内串行执行
- **WHEN** 战斗处于 tick 运行期，且逻辑由 battle actor 线程驱动
- **THEN** 战斗状态的所有读写 SHALL 只发生在该 owner 线程上
- **AND** SHALL NOT 对该状态施加任何并发控制（锁、原子类、volatile 修饰）

#### Scenario: 非 owner 线程直写被判为越界
- **WHEN** 一条非 owner 线程直接调用战斗状态的 setter 或字段赋值
- **THEN** 该写入 SHALL 被判定为越界写入
- **AND** SHALL 被登记进越界写入缺口清单，标注风险等级与收口方向

### Requirement: 外部线程写入 battle 状态 SHALL 只能经 battle command 通道
非 owner 线程需要改变战斗状态时，SHALL 把变更封装为 battle command 投递给 owner 线程执行，SHALL NOT 就地修改状态后再依赖内存可见性修饰让 owner 线程看到。心跳与阶段推进 SHALL 例外：它们本身 SHALL 在 owner 线程内执行，不需要再经 command 投递。

#### Scenario: 客户端消息驱动的变更走 command
- **WHEN** 客户端消息（移动、技能、选英雄、选符文、加载完成等）需要改变战斗状态
- **THEN** SHALL 经 battle command 通道投递到 owner 线程执行
- **AND** 消息处理线程 SHALL NOT 直接改写战斗状态

#### Scenario: 阶段推进与超时判定走 command
- **WHEN** 战斗阶段推进或超时判定需要改变战斗阶段状态或其截止时间
- **THEN** 判定与写入 SHALL 由该战斗 owner 线程自带定时驱动直接完成
- **AND** SHALL NOT 再由一条进程级调度线程遍历全部战斗并直接改写阶段状态与截止时间
- **AND** SHALL NOT 为此额外投递一次 command

#### Scenario: 生命周期终止走 command
- **WHEN** 外部线程需要结束战斗或将战斗置为终态
- **THEN** 终态写入 SHALL 经 battle command 通道投递到 owner 线程执行
- **AND** 外部线程 SHALL NOT 直接改写战斗业务状态字段

### Requirement: 全局跨 battle 线程共享的结构 SHALL 保留并发或原子实现
进程级注册表（battle / 玩家 net 映射、gate 连接表）SHALL 由进程全局线程独占并使用普通集合；静态地图数据 SHALL 在启动期发布为不可变集合；运行期路径缓存 SHALL 归每场战斗独占。command 队列作为跨线程投递通道 SHALL 保留并发实现；战斗内唯一 ID 序列生成器在非 owner 线程创建的越界缺口收口前 SHALL 保留原子实现，收口后 SHALL 降级为普通字段。任何结构 SHALL NOT 以「跨 battle 线程共享」为由保留并发实现，除非它确属上述 command 队列或尚未收口的 ID 生成器。

#### Scenario: 单例服务按 battleId 索引
- **WHEN** 某个进程级注册表持有以 battleId 为 key 的状态表
- **THEN** 该表 SHALL 归进程全局线程独占并用普通集合实现
- **AND** SHALL NOT 因为有多条战斗线程而保留 `ConcurrentHashMap`

#### Scenario: ID 序列生成器
- **WHEN** 某原子字段用于生成战斗内唯一 objGuid 或效果实例 ID
- **AND** 非 owner 线程创建单位的越界写入缺口尚未收口为 command 通道
- **THEN** SHALL 保留原子实现，避免重复 ID
- **AND** SHALL 在越界写入缺口清单中登记，待收口后降级为普通字段

#### Scenario: 按地图共享的缓存
- **WHEN** 某缓存的 key 是地图级对象，内容与战斗无关
- **THEN** 静态部分 SHALL 在启动期发布为不可变集合，运行期部分 SHALL 归每场战斗独占
- **AND** SHALL NOT 以共享可变缓存为由保留并发容器或锁

### Requirement: per-battle 业务 service SHALL 由 BattleSession 装配，SHALL NOT 注册为 Spring 单例
per-battle 业务 service SHALL 作为 `BattleSession` 的成员随战斗创建与销毁，SHALL NOT 注册为进程级单例后再用 battleId / 玩家 guid 建索引区分战斗。判定标准是状态归属：状态随战斗生命周期的（离线保护窗口、节流时间戳、战斗内运行态索引、移动意图、运行期路径缓存等）SHALL 落在战斗内；只有进程级唯一的（配置表、进程级注册表、连接表、command 队列）才允许保持单例，且注册表 SHALL 归进程全局线程独占。原表述中的「Spring 单例」在 DI 迁移后按「进程级单例」理解。

#### Scenario: 单例持有按 battleId 索引的状态
- **WHEN** 某个进程级单例持有以 battleId 为 key 的状态表
- **THEN** SHALL 改为 `BattleSession` 装配的实例，并把该状态退化为普通字段
- **AND** SHALL NOT 用 `ConcurrentHashMap` 让多个 battle 线程共享同一实例的状态

#### Scenario: 单例持有按玩家 guid 索引的战斗内状态
- **WHEN** 某个进程级单例持有以玩家 guid 为 key 的战斗内运行态（移动意图、节流时间戳等）
- **THEN** SHALL 改为 `BattleSession` 装配的实例
- **AND** 容器 SHALL 使用普通实现（`HashMap` / `HashSet` / `ArrayList`）

#### Scenario: 只写不读的战斗内状态
- **WHEN** 某战斗内状态只有写入与清理、没有任何读取点，且 C++ 原件无对应全局表
- **THEN** SHALL 直接删除该状态及相关方法
- **AND** SHALL NOT 以 per-battle 化的形式保留死状态

#### Scenario: 按地图共享的缓存
- **WHEN** 某缓存的 key 是地图级对象（如 `GridNavMap`），内容与战斗无关
- **THEN** 静态阻挡数据 SHALL 发布为不可变集合，运行期路径缓存 SHALL 改为每战斗独占实例
- **AND** SHALL NOT 继续保持进程级共享的可变缓存与并发容器

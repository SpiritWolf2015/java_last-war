## ADDED Requirements

### Requirement: battle 域运行态容器 SHALL NOT 使用并发集合

battle 域运行态容器 SHALL 使用普通集合实现（`HashMap` / `HashSet` / `ArrayList`），
SHALL NOT 使用 `ConcurrentHashMap`、`ConcurrentHashMap.newKeySet()`、`CopyOnWriteArrayList` 等并发实现。
适用范围：挂在 `BattleSession` / `GameUnit` 上的单位索引、玩家与英雄运行时映射、视野增量与子对象索引、
刷兵状态、同步快照、buff 与 debuff 表、监听器表等 per-battle / per-unit 容器。
容器字段与形参 SHALL 声明为接口类型（`Map` / `Set` / `List`），初始化 SHALL 用普通集合。

#### Scenario: 新建 per-battle 容器

- **WHEN** 新增一个挂在 `BattleSession` / `GameUnit` 上的运行态映射表
- **THEN** SHALL 声明为 `Map<...>` 并以 `new HashMap<>()` 初始化
- **AND** SHALL NOT 以“可能有并发”为由使用 `ConcurrentHashMap`

#### Scenario: 存量容器发现并发实现

- **WHEN** 审计确认某容器只被 owner 线程读写（装配期写入或 owner 线程内写入）
- **THEN** SHALL 将其改为普通集合，并同步其 getter 返回类型与方法形参类型为接口类型
- **AND** SHALL NOT 因为存在越界写入而保留并发集合——越界写入 SHALL 改为 command 通道收口

#### Scenario: 遍历顺序不确定不靠并发容器表达

- **WHEN** 容器内元素顺序不确定、业务需要确定性选择（如 buff 覆盖判定）
- **THEN** SHALL 在业务代码里做确定性选择
- **AND** SHALL NOT 把“顺序不稳定”归因于并发容器类型

### Requirement: 全局跨 battle 线程共享的结构 SHALL 保留并发或原子实现

全局跨 battle 线程共享的结构 SHALL 保留其并发或原子实现，并在字段注释注明共享范围与原因。
适用范围：进程级注册表（battle / 玩家 net 映射、gate 连接表）、Spring 单例中按 battleId 或玩家 guid 索引的状态表、
进程级配置表、command 队列与生命周期标志、战斗内唯一 ID 序列生成器。

#### Scenario: 单例服务按 battleId 索引

- **WHEN** 某个 Spring 单例持有以 battleId 为 key 的状态表，被多个 battle actor 线程并发访问
- **THEN** SHALL 保留 `ConcurrentHashMap`
- **AND** SHALL 在字段注释写明“进程级单例，多 battle 线程共享”

#### Scenario: ID 序列生成器

- **WHEN** 某 `AtomicLong` 用于生成战斗内唯一 objGuid 或效果实例 ID
- **AND** 非 owner 线程创建单位的越界写入缺口尚未收口为 command 通道
- **THEN** SHALL 保留原子实现，避免重复 ID
- **AND** SHALL 在越界写入缺口清单中登记，待收口后再评估降级为普通字段

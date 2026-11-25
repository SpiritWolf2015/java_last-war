# battle-thread-ownership Specification

## Purpose
TBD - created by archiving change audit-battle-thread-ownership. Update Purpose after archive.

## Requirements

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

### Requirement: 战斗状态的跨线程可见性 SHALL 由显式发布边保证，而非逐字段加 volatile
战斗状态从装配线程移交给 owner 线程 SHALL 依赖显式的发布边（owner 线程启动前完成装配），运行期的外部写入 SHALL 依赖 command 通道自身的内存语义，volatile SHALL NOT 被用作“不确定有没有并发就先加上”的防御性写法。

#### Scenario: 装配期发布不需要 volatile
- **WHEN** 战斗状态在 owner 线程启动之前由装配线程写入
- **THEN** 该写入与 owner 线程的读取之间 SHALL 由线程启动这一发布边保证可见性
- **AND** 这些字段 SHALL NOT 仅为此加 volatile，已加的 SHALL 分类为冗余待删

#### Scenario: 仅同线程可见的字段不需要 volatile
- **WHEN** 某字段的写线程与读线程都是 owner 线程自身
- **THEN** 该字段 SHALL NOT 带 volatile
- **AND** 已带 volatile 的 SHALL 分类为冗余待删

#### Scenario: 确需跨线程发布的字段必须注明读写线程
- **WHEN** 某字段确有多个线程直接读写、且尚未收口为 command 通道
- **THEN** 允许临时保留 volatile
- **AND** 该字段 SHALL 在注释中写明写线程与读线程，并标注收口方向
- **AND** SHALL 被登记进越界写入缺口清单

### Requirement: volatile 引用 SHALL NOT 被视为被引用对象的线程安全保证
一个字段带 volatile 只保证该引用的发布可见性，其所指向对象内部的字段不因此获得可见性或原子性；对被 volatile 引用对象的状态做跨线程写入 SHALL 与该对象自身状态被跨线程写入同等对待。

#### Scenario: 被 volatile 引用的对象内部字段被跨线程写
- **WHEN** 某战斗状态对象由一个 volatile 字段引用，且该对象内部字段被非 owner 线程写入
- **THEN** 该写入 SHALL 被判定为越界写入
- **AND** SHALL 被登记进越界写入缺口清单（风险等级不低于中）
- **AND** SHALL NOT 因为外层字段带 volatile 而认定为安全

#### Scenario: check-then-act 竞态不得靠 volatile 解决
- **WHEN** 某逻辑先读取战斗状态再依此写入（如先判当前阶段再切换阶段）
- **AND** 读与写可能落在不同线程
- **THEN** SHALL 判定为需要收口为 command 通道的竞态
- **AND** SHALL NOT 以加 volatile 作为修复手段

### Requirement: battle 域 volatile 字段 SHALL 有逐字段分类清单并与代码同步
battle 域每个 volatile 字段 SHALL 被归入且仅归入一类——保留（跨线程发布，已注明读写线程）、冗余待删、应改为 command 收口，分类清单 SHALL 记录字段名、写线程、读线程、判定依据与收口方向。

#### Scenario: 分类为冗余待删的字段
- **WHEN** 审计确认某字段的写入只发生在 owner 线程启动之前，或只发生在 owner 线程内
- **THEN** 该字段 SHALL 分类为冗余待删
- **AND** 清单 SHALL 记录判定依据（发布边或同线程），供后续删除 change 直接引用

#### Scenario: 新增 volatile 字段必须给出分类
- **WHEN** battle 域新增一个 volatile 字段
- **THEN** SHALL 同时在分类清单中登记其分类与读写线程
- **AND** 分类为保留的 SHALL 注明尚未收口的原因

### Requirement: 越界写入 SHALL 被登记并标注风险等级与收口方向
审计发现的每条越界写入路径 SHALL 登记路径入口、执行线程、被写状态、风险等级与收口方向；
已收口的路径 SHALL 在清单中标注「已收口」与收口方式，SHALL NOT 回退为直写状态。

#### Scenario: 运行期重装配路径被登记
- **WHEN** 存在在战斗已运行后由非 owner 线程重新装配战斗状态（元数据、地图、导航网格）的路径
- **THEN** 该路径 SHALL 被登记为越界写入
- **AND** 收口方向 SHALL 为改为 command 收口

#### Scenario: 已登记缺口在收口前不新增同类路径
- **WHEN** 某越界写入路径已被登记为缺口
- **THEN** 新增代码 SHALL NOT 沿同一模式再增加一条越界写入
- **AND** 新代码 SHALL 走 command 通道

#### Scenario: 收口后的路径标注与防回退
- **WHEN** 某条越界写入路径已收口为 owner 线程写入
- **THEN** 清单 SHALL 将其状态标注为「已收口」并记录收口方式
- **AND** 后续改动 SHALL NOT 重新引入该路径的直写形态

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

### Requirement: 战斗阶段推进 SHALL 在 owner 线程执行
选英雄、选符文、加载三个阶段的状态推进与截止时间判定、全员离线判定与超时清理 SHALL 由 battle actor 线程在自己的战斗上执行；全局心跳调度线程 SHALL NOT 遍历战斗并判定阶段。

#### Scenario: 阶段判定在 owner 线程的 tick 中执行
- **WHEN** battle tick 在 owner 线程上执行
- **THEN** 该战斗的阶段推进与截止时间判定 SHALL 在该 tick 内完成
- **AND** 状态写入与状态广播 SHALL 在同一 owner 线程上串行完成

#### Scenario: 心跳调度线程不再承担阶段判定
- **WHEN** 全局心跳调度线程周期性触发
- **THEN** SHALL NOT 在该线程上读取并改写战斗的阶段状态与截止时间
- **AND** 该线程若仍需触发战斗侧动作，SHALL 只投递 battle command

### Requirement: BattleInfo 内部字段 SHALL 与外层引用同受 owner 线程独占约束
战斗状态对象内部字段（阶段状态、开始/结束时间、各阶段截止时间、初始化标志、胜负与队伍列表）SHALL 只被 owner 线程写入；SHALL NOT 因为外层引用带可见性修饰而认为内部字段跨线程安全。

#### Scenario: 阶段状态写入发生在 owner 线程
- **WHEN** 战斗阶段状态或其截止时间被写入
- **THEN** 该写入 SHALL 发生在 owner 线程上
- **AND** 非 owner 线程需要触发该变更时 SHALL 走 battle command

#### Scenario: 非线程安全集合不再被跨线程读写
- **WHEN** 战斗状态对象持有普通集合字段（如队伍玩家列表）
- **THEN** 该集合 SHALL 只被 owner 线程读写
- **AND** SHALL NOT 依赖并发集合遮盖跨线程写入

### Requirement: 冗余 volatile 字段 SHALL 在越界写入收口之后删除
被判定为冗余待删的 volatile 字段，SHALL 在其对应的越界写入路径收口之后删除；
删除前 SHALL 逐字段核对写线程、读线程与发布边三要素，并跑定向回归。

#### Scenario: 收口前不得删除
- **WHEN** 某字段的越界写入路径尚未收口
- **THEN** SHALL NOT 删除该字段的 volatile 修饰
- **AND** SHALL 保留其分类为「保留」

#### Scenario: 收口后按清单删除
- **WHEN** 越界写入路径已收口并通过定向回归
- **THEN** 分类为冗余待删的字段 SHALL 删除 volatile 修饰
- **AND** 删除动作 SHALL 单独成 task 并跑定向回归与模块全量测试

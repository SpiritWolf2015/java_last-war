# battle-thread-ownership Specification

## Purpose
TBD - created by archiving change audit-battle-thread-ownership. Update Purpose after archive.
## Requirements
### Requirement: battle 域可变状态 SHALL 有唯一 owner 线程
每场战斗的可变状态（战斗元数据、地图与导航网格、战斗业务状态、生命周期状态）SHALL 归属于该战斗的 battle actor 线程；在该线程内这些状态 SHALL 只被该线程读写、不存在并发；连接线程、心跳调度线程、容器主线程等一切非 owner 线程 SHALL NOT 直接写入这些状态。

#### Scenario: 战斗稳态逻辑在 owner 线程内串行执行
- **WHEN** 战斗处于 tick 运行期，且逻辑由 battle actor 线程驱动
- **THEN** 战斗状态的所有读写 SHALL 只发生在该 owner 线程上
- **AND** SHALL NOT 对该状态施加任何并发控制（锁、原子类、volatile 修饰）

#### Scenario: 非 owner 线程直写被判为越界
- **WHEN** 一条非 owner 线程直接调用战斗状态的 setter 或字段赋值
- **THEN** 该写入 SHALL 被判定为越界写入
- **AND** SHALL 被登记进越界写入缺口清单，标注风险等级与收口方向

### Requirement: 外部线程写入 battle 状态 SHALL 只能经 battle command 通道
非 owner 线程需要改变战斗状态时，SHALL 把变更封装为 battle command 投递给 owner 线程执行，SHALL NOT 就地修改状态后再依赖内存可见性修饰让 owner 线程看到。

#### Scenario: 客户端消息驱动的变更走 command
- **WHEN** 客户端消息（移动、技能、选英雄、选符文、加载完成等）需要改变战斗状态
- **THEN** SHALL 经 battle command 通道投递到 owner 线程执行
- **AND** 消息处理线程 SHALL NOT 直接改写战斗状态

#### Scenario: 阶段推进与超时判定走 command
- **WHEN** 战斗心跳/阶段推进逻辑判定需要改变战斗阶段状态或其截止时间
- **THEN** SHALL 经 battle command 通道投递到 owner 线程执行
- **AND** 心跳调度线程 SHALL NOT 直接改写战斗阶段状态与截止时间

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
审计发现的每条越界写入路径 SHALL 登记路径入口、执行线程、被写状态、风险等级与收口方向，登记 SHALL 只描述事实与收口方向，SHALL NOT 在本 change 内改变运行时行为。

#### Scenario: 运行期重装配路径被登记
- **WHEN** 存在在战斗已运行后由非 owner 线程重新装配战斗状态（元数据、地图、导航网格）的路径
- **THEN** 该路径 SHALL 被登记为越界写入
- **AND** 收口方向 SHALL 为改为 command 收口

#### Scenario: 已登记缺口在收口前不新增同类路径
- **WHEN** 某越界写入路径已被登记为缺口
- **THEN** 新增代码 SHALL NOT 沿同一模式再增加一条越界写入
- **AND** 新代码 SHALL 走 command 通道


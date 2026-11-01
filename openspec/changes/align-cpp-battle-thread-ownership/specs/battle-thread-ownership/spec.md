## ADDED Requirements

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

## MODIFIED Requirements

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

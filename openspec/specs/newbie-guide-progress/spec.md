# newbie-guide-progress Specification

## Purpose

定义新号教学进度的创建、持久化、登录下发与教学战斗中顶号保护的可判定契约，使客户端能获知应从哪个教学步骤开始，并保证教学战斗中的新号不会被另一次登录顶掉。

## Requirements

### Requirement: 新号 SHALL 建立独立的教学进度行且进度串 SHALL 对齐 C++ SUserGuideSteps 语义

新号创角 SHALL 建立一条以玩家 id 为主键、进度串为空的教学进度行；已完成任务 id SHALL 以逗号分隔、`ok` 标记表示教学整体结束，重复 taskId 或已结束状态 SHALL 拒绝追加，只有被标脏的进度串 SHALL 写回持久化。

#### Scenario: S1 新号建行与老号加载

- **WHEN** 新号首次登录，以及老号随后再次登录
- **THEN** 新号 SHALL 产生一条空进度串的独立进度行，老号 SHALL 加载到该行已保存的进度串；进度行 SHALL NOT 与玩家主表混为一张表

#### Scenario: S2 追加去重与结束标记

- **WHEN** 依次追加 taskId=1001、1002，随后重复追加 1001，再以结束标记追加 1003
- **THEN** 进度串 SHALL 依次为 `,1001`、`,1001,1002`、重复追加 SHALL 被拒绝且不改串、以结束标记追加后 SHALL 为 `,1001,1002,1003,ok`；含 `ok` 后任何追加 SHALL 被拒绝

#### Scenario: S3 仅标脏进度串 SHALL 落库

- **WHEN** 一次登录只读取进度串、另一次登录发生了追加
- **THEN** 只读路径 SHALL 不产生任何写回；发生追加的路径 SHALL 写回一次且清掉脏标记；写回 SHALL 以玩家 id 定位，参数 SHALL 绑定而非拼接

### Requirement: 登录 SHALL 下发教学进度快照且开发跳过分支 SHALL NOT 落库

登录完成 SHALL 经既有 GS→GC 转发消息下发 `othermsgid=300` 的教学进度消息；开发跳过开关开启或进度串含 `ok` 时 SHALL 下发 `allcomp=true`，否则 SHALL 把进度串按逗号拆出的正整数逐项填入 `taskid`，且 SHALL NOT 把开发跳过分支的状态写回持久化。

#### Scenario: S4 已完成或跳过开发开关 SHALL 下发 allcomp=true

- **WHEN** 进度串含 `ok` 的完成状态登录，或开发跳过开关开启时登录
- **THEN** 两次 SHALL 各下发一条 `othermsgid=300`、`allcomp=true` 且 `taskid` 为空的消息；转发外层消息 id SHALL 为既有 24581

#### Scenario: S5 未完成 SHALL 下发 taskid 列表

- **WHEN** 进度串为 `,1001,1002` 的玩家登录
- **THEN** SHALL 下发 `allcomp=false` 且 `taskid` 恰为 `[1001, 1002]` 的消息；空段与非数字段 SHALL 被跳过而非写入 0

#### Scenario: S6 开发跳过分支 SHALL NOT 改状态或落库

- **WHEN** 开发跳过开关开启且玩家进度串为空时登录
- **THEN** 内存进度串 SHALL 保持为空、脏标记 SHALL 保持 false、SHALL NOT 产生写回；关闭该开关后再次登录 SHALL 按真实进度串下发

### Requirement: 开发开关 SHALL 由总开关门控且缺失或非法值 SHALL 视为关闭

`SkipGuide` SHALL 只在 `Debug` 总开关开启时生效；配置文件缺失、节点缺失或值非法时 SHALL 记录告警并保持关闭，SHALL NOT 静默当作开启。

#### Scenario: S7 Debug 关闭 SHALL 强制关闭 SkipGuide

- **WHEN** 配置里 `Debug=0` 且 `SkipGuide=1`
- **THEN** 生效的跳过开关 SHALL 为关闭，登录 SHALL 按真实进度串下发而非 `allcomp=true`

#### Scenario: S8 缺失与非法值 SHALL 视为关闭

- **WHEN** 配置文件不存在、缺少 `SkipGuide` 节点，或值为既非 1/true 也非 0/false 的字符串
- **THEN** 三种情况 SHALL 各自记录一条告警并保持关闭，且 SHALL NOT 抛异常中断启动

### Requirement: 教学战斗中的新号登录 SHALL 被拒绝并回登录 AskRet

老玩家已在内存且 `battleId>0 && battleType=Guide1` 时，新一次登录 SHALL 被拒绝、SHALL 回 `AskRet(askid=8193, errorcode=GuideUserForbit)`，且 SHALL NOT 执行后续上线流程；其它战斗类型、非战斗状态与新号 SHALL 放行。

#### Scenario: S9 Guide1 中 SHALL 拒绝顶号

- **WHEN** 玩家 battleId>0 且 battleType=Guide1 时收到新的登录请求
- **THEN** SHALL 回 `askid=8193` 且错误码为顶号禁止的 `AskRet`，SHALL NOT 执行上线绑定、在线状态写入与登录成功下发

#### Scenario: S10 其它状态 SHALL 放行

- **WHEN** 玩家 battleId=0、battleType=Guide2 或 battleType=Match 时收到登录请求，以及新号首次登录
- **THEN** 四种情况 SHALL 各自继续既有上线流程，SHALL NOT 产生顶号禁止的 `AskRet`

### Requirement: 新增教学进度运行态 SHALL 归属全局 actor 且协议 SHALL 保持冻结与零死代码

教学进度运行态 SHALL 由全局 actor 单线程串行读写，SHALL NOT 加锁、用原子类或并发容器兜底；跨线程 SHALL 只经具名命令投递；五个 `.proto` 文件 SHALL 零改动，且 SHALL NOT 新增第二个 8195 或 8240 认领者、SHALL NOT 照抄 C++ 零调用点的引导协议。

#### Scenario: S11 状态访问 SHALL 落在全局 actor 可达路径

- **WHEN** 全库扫描教学进度运行态的读写调用点
- **THEN** 每个调用点 SHALL 落在全局 actor 可达路径（周期任务或经既有命令通道投递的具名命令体内），连接虚拟线程 SHALL 只做反序列化与身份解析；把读写上移到连接线程 SHALL 令语义锁测试 FAIL

#### Scenario: S12 协议冻结与零消费缺口 SHALL 留待确认

- **WHEN** 复核本 change 改动清单、`.proto` 差异与生产源码对 16434 / 8231 / `GuideAward` 的引用
- **THEN** 五个 `.proto` 文件 SHALL 零改动、生产源码 SHALL NOT 出现这些零消费协议的发送调用，全库 SHALL NOT 存在第二个 8195 或 8240 认领者；`cs-guide-battle-creation-entry` 的 S6【待确认】SHALL 保持未被本 change 代勾

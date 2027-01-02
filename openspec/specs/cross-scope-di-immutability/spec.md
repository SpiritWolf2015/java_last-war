# cross-scope-di-immutability Specification

## Purpose

把「跨契约族依赖注入只能共享发布后只读对象，否则须经命令通道」固化为可判定的全库门禁契约，使三套四层作用域之间的字段与构造参数引用可被检出、分类、登记并逐批收口，而不是只靠 `final` 修饰或评审口头约定。

## Requirements

### Requirement: 跨契约族 DI 引用 SHALL 被全量检出并分类

静态门禁 SHALL 扫描全部八个模块 `src/main/java` 的顶层类型，按直接声明与继承链解析三套四层契约族，检出以字段或构造参数跨越契约族的引用，并记录持有者族、目标族、引用形态与目标类型；`--report` SHALL 输出逐条清单与按方向、按目标、按持有者的统计。

#### Scenario: S1 跨族字段与构造参数均被计入

- **WHEN** 以当前仓库执行门禁报告模式
- **THEN** 输出 SHALL 同时含字段引用与构造参数引用两类条目，SHALL 给出引用总数、唯一目标类型数与按契约族方向的分类统计，且 SHALL NOT 把同族引用计入跨族清单

#### Scenario: S2 报告口径与门禁口径一致

- **WHEN** 对比报告模式的清单条目数与门禁默认模式的实测引用计数
- **THEN** 两者 SHALL 相等，且清单中每个目标类型 SHALL 能在门禁的实测集合中找到对应项

### Requirement: 被跨契约族引用的目标类型 SHALL 为发布后只读或经命令通道访问

被跨族引用的类型 SHALL 满足发布后只读结构：`final` 类、全部实例字段 `final`、SHALL NOT 持有裸数组字段、SHALL NOT 持有非不可变集合字段、SHALL NOT 暴露写入方法；不满足者 SHALL 由基线登记为待收口，且 SHALL NOT 通过给持有者加锁、换并发容器或新增基线放行。仅由单一 owner 线程独占的可写运行态 SHALL 在清单中显式标为不适用不可变化。

#### Scenario: S3 目标类型持有裸数组 SHALL 被检出

- **WHEN** 一个被跨族引用的只读快照类型把三个 `final` 数组字段作为状态载体
- **THEN** 门禁 SHALL 报该目标类型持有裸数组字段并给出字段名，SHALL NOT 因字段带 `final` 修饰而放行

#### Scenario: S4 改为不可变集合后恢复绿灯

- **WHEN** 该类型的数组字段在构造期经防御性拷贝改为 JDK 不可变集合，且构造期之后无任何写入路径
- **THEN** 门禁 SHALL 判定其为发布后只读、不再报该项违规，且该类型的查询行为 SHALL 与改动前逐点一致

#### Scenario: S5 owner 线程独占的可写运行态 SHALL NOT 被误判

- **WHEN** 一个战斗内实体类型持有由单条 battle actor 线程写入的环形缓冲数组
- **THEN** 门禁 SHALL 在清单中把它标为「owner 线程独占可写运行态、不适用不可变化」，SHALL NOT 要求把该数组替换为不可变集合

### Requirement: 存量跨族依赖 SHALL 由只减不增基线登记并逐批销项

基线 SHALL 按被引用目标类型登记实测引用数与裸数组 / 非不可变集合字段数；实测引用数或字段数超过登记数 SHALL 报违规，已无跨族引用的条目 SHALL 报 `STALE` 强制销项，目标类型达成发布后只读后 SHALL 从基线销项，基线 SHALL NOT 通过新增条目或抬高计数放行新增违规。

#### Scenario: S6 新增跨族引用与计数抬高被阻断

- **WHEN** 新增一处未登记目标类型的跨族引用，或让已登记目标类型的实测引用数超过登记数
- **THEN** 门禁 SHALL 分别报 `UNDECLARED_CROSS_SCOPE_TARGET` 与 `REFS_INCREASE` 并以非零码失败

#### Scenario: S7 STALE 与只读化销项被强制

- **WHEN** 制造一条已无跨族引用的基线条目，或把某目标类型改造为发布后只读后仍留在基线
- **THEN** 门禁 SHALL 报 `STALE` / `READONLY_TARGET_REGISTERED` 并以非零码失败，销项后恢复绿灯

#### Scenario: S8 真红自测锁定判据

- **WHEN** 把脚本里的裸数组字段匹配或引用计数判据删掉后执行 `--self-test`
- **THEN** 具名真红用例 SHALL FAIL，逐字恢复后 SHALL 恢复 GREEN

### Requirement: 本契约 SHALL 有强制执行点而非只留在文档

门禁 SHALL 接入 `check_all.py` 作为独立步骤，规范条款 SHALL 同步落到规则文档、`openspec/config.yaml` 的 context / rules、评审工作流维度与只读评审 agent 检查表；删除任一注入点 SHALL 被语义锁测试检出。

#### Scenario: S9 注入点缺失被检出

- **WHEN** 移除 `check_all.py` 的对应步骤、删掉 `config.yaml` 的规则注入或删掉语义锁测试
- **THEN** SHALL 分别报步骤缺失 / 注入点缺失 / 语义锁失败并 FAIL，恢复后 GREEN；`openspec validate --changes` 与 `openspec validate --specs` SHALL 通过

#### Scenario: S10 门禁默认模式可复现

- **WHEN** 以仓库根执行门禁默认模式与 `--self-test`
- **THEN** 自测 SHALL 全绿，默认模式 SHALL 输出 `violations=0` 且以零码退出

### Requirement: 门禁 SHALL 识别 Guava 不可变集合与常见可变集合实现

静态门禁 SHALL NOT 因类型名前缀导致集合字段漏判：集合字段识别 SHALL 覆盖 `ImmutableList` / `ImmutableSet` / `ImmutableMap` 等 Guava 不可变集合与 `ArrayList` / `HashMap` / `HashSet` 等常见可变实现；不可变初始化识别 SHALL 覆盖 `ImmutableList.copyOf` / `ImmutableList.of` / `ImmutableMap.copyOf` 等构造期防御性拷贝。

#### Scenario: S11 Guava 不可变集合字段 SHALL 被判为发布后只读

- **WHEN** 一个进程级只读快照类型以 `ImmutableList<Boolean>` 声明字段，并在构造期经 `ImmutableList.copyOf` 归一化防御性拷贝
- **THEN** 门禁 SHALL 把该字段计入集合字段、SHALL NOT 报 `mutable-collection-field`，且该类型 SHALL 被判为发布后只读

#### Scenario: S12 可变集合实现字段 SHALL 被拦截且真红锁定

- **WHEN** 一个进程级只读快照类型把字段声明为 `ArrayList<Boolean>` 且类内无不可变初始化，或把集合识别正则改回只认裸 `List<` 的旧形态
- **THEN** 前者 SHALL 报 `mutable-collection-field` 并给出字段名，后者 SHALL 令 `--self-test` 的具名真红 FAIL；恢复后 GREEN

### Requirement: 登记目标 SHALL 按 J10 三条路径逐批收口

`cross_scope_dependency_allowlist.txt` 的 `process-shared` / `battle-owned` /
`tcpsession-shared` 目标 SHALL 按缺口分流收口：只差 `non-final-class` 的无状态
目标 SHALL 改 `final` 达成发布后只读并销项；契约作用域错位目标 SHALL 对齐
`scope_of()` 后销项；有运行态写入的目标 SHALL 走 command 通道消除跨族引用。
收口 SHALL NOT 抬高 `refs` 计数、SHALL NOT 新增基线条目、
SHALL NOT 靠加锁 / 并发容器或把写入方法改个名字绕过判据。

#### Scenario: S13 三条收口路径 SHALL 可回归

- **WHEN** 把任一已只读目标改回非 `final` 类、回添跨族字段引用，
  或抬高基线的 `refs` 登记数
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` / `REFS_INCREASE` / `STALE_COUNTS` 并 FAIL，
  合规形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

### Requirement: 只差 final 的无状态目标 SHALL 只读化销项

`readonly_reasons()` 只报 `non-final-class` 的无状态 service / 工厂 SHALL 由
`public class` 改为 `public final class`，达成发布后只读后 SHALL 从
`cross_scope_dependency_allowlist.txt` 销项，其跨族引用由只读豁免覆盖。
只读化 SHALL NOT 改动注解、构造器、字段与方法体，SHALL NOT 抬高 `refs` 计数。

#### Scenario: S14 final 只读化 SHALL 可回归

- **WHEN** 把任一已只读化目标改回非 `final` 类，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，`final` 与销项形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

### Requirement: 小扇入跨族目标 SHALL 经无契约窄接口消除跨族引用并销项

被单一持有者跨族引用的登记目标 SHALL 由具名承载者声明无契约窄接口，
持有者的字段与构造参数 SHALL 只依赖该窄接口，窄接口由编译期 DI 图绑定。
收口后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项，
SHALL NOT 抬高 `refs` 计数、SHALL NOT 新增基线条目、
SHALL NOT 改动持有者方法体或借机加宽窄接口 API。

#### Scenario: S15 窄接口收口 SHALL 可回归

- **WHEN** 把任一已收口持有者的字段 / 构造参数改回跨族具体类型，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` / `STALE` / `REFS_INCREASE`
  并 FAIL，窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 双向跨族引用 SHALL 由成对窄接口收口且装配期绑定不成环

互为跨族引用的两个登记目标 SHALL 各自声明无契约窄接口，
持有方字段、构造参数与装配期绑定参数 SHALL 只依赖窄接口；
后置绑定 SHALL NOT 因换型形成编译期 DI 图环路。
收口后两个目标 SHALL 同时从 `cross_scope_dependency_allowlist.txt` 销项。

#### Scenario: S16 成对窄接口收口 SHALL 可回归

- **WHEN** 回添任一方向的跨族具体类型字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  成对窄接口与销项形态恢复后 GREEN
- **AND THEN** 编译期 DI 图与其余 18 步门禁、全库测试 SHALL 保持绿

### Requirement: 契约作用域对齐 SHALL 与第 14 步销项同批完成

`declared != measured` 的登记目标对齐契约族时，SHALL 先以既有窄接口 / 局部取值
消除对齐后新增的跨族字段与构造参数引用，再同批销
`thread_ownership_contract_scope_allowlist.txt` 与
`cross_scope_dependency_allowlist.txt` 的对应条目。
SHALL NOT 靠抬高基线计数、扩基线或改判据放行对齐连锁。

#### Scenario: S17 契约对齐连锁 SHALL 可回归

- **WHEN** 回添任一已消除的跨族字段 / 构造参数，把契约改回错位族，
  或回添两份基线的对应条目
- **THEN** 第 3 步 SHALL 报 `CONTRACT_SCOPE_CHANGED` / `CONTRACT_SCOPE_MISMATCH` / `STALE`，
  第 14 步 SHALL 报 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET` / `STALE` 并 FAIL，
  合规形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

### Requirement: 多持有者目标 SHALL 按调用面复用 / 拆分窄接口

已有无契约窄接口已覆盖部分持有者时 SHALL 直接复用，SHALL NOT 新造重复接口；
剩余调用面 SHALL 按读写语义另立专用窄接口，SHALL NOT 把写方法混入只读窄接口。
门面与后置绑定参数 SHALL 同步换型，保证 84 处既有调用点源码零改动。

#### Scenario: S18 多持有者窄接口复用 SHALL 可回归

- **WHEN** 回添任一持有者的跨族具体类型字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  复用 / 拆分形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 已有能力窄接口的 DI 绑定 SHALL NOT 形成自我注入环

当承载者与被注入目标通过同一既有能力窄接口互相依赖时，
SHALL 以「派生具名窄接口 + 绑定到 service 本体」消除跨族引用，
SHALL NOT 把承载者构造参数直接换成该能力接口形成自我注入环。
派生窄接口 SHALL 零新方法、SHALL NOT 声明三族契约，
既有能力接口绑定与方法体 SHALL 保持不变。

#### Scenario: S19 派生具名窄接口收口 SHALL 可回归

- **WHEN** 回添任一承载者的跨族具体类型字段 / 构造参数、
  把 provider 改回经 gateway 绑定，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  编译期 DI 图 SHALL 无环，派生窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 零使用跨族字段 SHALL 直接删除而非换型

跨族字段 / 构造参数在持有者源码中无任何调用点时 SHALL 直接删除字段、
构造参数与赋值，SHALL NOT 换成窄接口类型保留空依赖；
其余持有者的实际调用面 SHALL 由无契约窄接口承接并销项。

#### Scenario: S20 死字段删除与入口收口 SHALL 可回归

- **WHEN** 回添已删除的零使用字段 / 构造参数、把窄接口持有者改回跨族具体类型，
  或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  删除与收口形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 多表配置管理器 SHALL 逐层归一化且保持有序语义

持有嵌套集合字段的进程级配置管理器只读快照化时，
SHALL 对每层 `Map` / `List` 分别经 `Map.copyOf` / `List.copyOf`
构造期防御性拷贝，SHALL NOT 只归一化外层；
原依赖有序容器的查询语义 SHALL 由查询逻辑显式保证，
SHALL NOT 因 `Map.copyOf` 不保证迭代顺序而改变 C++ 对齐结论，
SHALL NOT 用 `Collections.unmodifiable*` 只读视图冒充快照。

#### Scenario: S22 多表快照与有序语义 SHALL 可回归

- **WHEN** 去掉任一内层集合的 `copyOf` 归一化、回添 public `register` 写入方法，
  或把有序查询改回依赖容器迭代顺序
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，合规形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 配置源 SHALL 由无契约窄源承接且按场隔离

战斗内 L0 承载者 SHALL NOT 以字段 / 构造参数直接持有多个跨族配置管理器；
SHALL 由无契约具名配置源承接，源 SHALL 由编译期图按场提供同一实例，
SHALL NOT 变成跨战斗共享的可变全局入口。委托 getter / setter SHALL 保持
既有配置查询接口签名与装配期回填语义，调用面 SHALL 零改动。

#### Scenario: S24 具名配置源 SHALL 可回归

- **WHEN** 回添任一具体配置管理器字段 / 构造参数、把配置源改成进程级单例，
  或回添已销项的基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `STALE_COUNTS` / `UNDECLARED_CROSS_SCOPE_TARGET`
  并 FAIL，配置源与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 只读快照上的纯应用动作 SHALL 带结果而非 void

只读快照上不写自身状态、只把配置应用到参数对象的动作 SHALL 声明为
带返回值的动作（返回应用条数），SHALL NOT 以 `public void` 形态暴露；
SHALL NOT 通过把写入方法改名或把真正的状态写入伪装成应用动作来绕过判据。
达成发布后只读后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项。

#### Scenario: S23 纯应用动作形态 SHALL 可回归

- **WHEN** 把已快照化目标的应用动作改回 `public void`、回添 public `register`
  写入方法，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，合规形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 进程级配置管理器 SHALL 构造期装载为只读快照

被跨契约族以字段 / 构造参数持有的进程级配置管理器 SHALL 为 `final` 类、
全 `final` 字段，SHALL 在构造期以 JDK `Map.copyOf` / `List.copyOf`
对装载结果逐层防御性拷贝，SHALL NOT 暴露 public / protected 写入方法或
`public void` 方法；XML / 回退默认装载 SHALL 只作用于构造期局部可变容器。
达成发布后只读后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项，
其跨族引用由只读豁免覆盖，持有者调用面 SHALL 零改动。

#### Scenario: S21 配置只读快照 SHALL 可回归

- **WHEN** 把任一已快照化目标改回非 `final` 类、回添 public `register` 写入方法、
  去掉构造期 `Map.copyOf` 归一化，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，合规形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 下发型配置管理器 SHALL 以最小只读查询面跨族共享

仍有 CS 消息下发装载的进程级配置管理器 SHALL NOT 向跨契约族持有者暴露
装载 / 注册方法；跨族共享 SHALL 经只包含实际查询方法的最小无契约窄接口，
下发装载 SHALL 留在同族 handler。达成无跨族引用后 SHALL 销项，
SHALL NOT 靠改名或扩基线放行。

#### Scenario: S25 下发型最小查询面 SHALL 可回归

- **WHEN** 回添任一持有者的具体配置管理器字段 / 构造参数，
  或把装载方法加入窄接口 / 回添基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  最小查询面与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 能力域 bundle / provider SHALL 经无契约窄接口互访

战斗能力域集合（bundle）与单位能力域提供者（provider）之间的跨契约族
互访 SHALL 经无契约窄接口；窄接口 SHALL 覆盖持有者实际调用面，
构造点与实现类声明保持具体类型；真实使用的实体构造链 SHALL NOT 误作死字段删除。

#### Scenario: S26 能力域窄接口互访 SHALL 可回归

- **WHEN** 回添任一跨族具体类型字段 / 构造参数、回添已销项的基线条目，
  或把已下调的计数改回原值
- **THEN** 第 14 步 SHALL 报 `STALE` / `STALE_COUNTS` /
  `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 每单位运行态管理器 SHALL 经无契约全调用面窄接口跨族共享

每单位一份的运行态管理器 SHALL NOT 直接以字段 / 集合值类型跨契约族共享；
SHALL 由实现类追加无契约全调用面窄接口，持有者接口返回类型与调用点声明
SHALL 同步换型，SHALL NOT 改变 `new` 构造点与 owner 线程归属。
达成无跨族引用后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项。

#### Scenario: S27 每单位运行态管理器窄接口 SHALL 可回归

- **WHEN** 回添任一持有者的具体类型字段 / 集合值类型 / 返回类型，
  或回添已销项的基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 实体构造链上下文 SHALL 经运行时方法参数传递

进程级工厂 SHALL NOT 以字段 / 构造参数持有战斗级能力集合；
当该集合只能以具体类型传入实体构造链（`InBattlePojo` 受 J5 约束不得
直接持有 Service 实现类的窄接口）时，SHALL 经工厂创建方法的运行时参数传入，
调用方经具名入口取得同一实例。达成无跨族引用后 SHALL 销项。

#### Scenario: S28 上下文方法参数化 SHALL 可回归

- **WHEN** 回添进程级工厂的跨族能力集合字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  方法参数化与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 第 3 步在册 pojo SHALL 经无契约视图跨族持有

同时登记在第 3 步契约作用域基线中的 pojo SHALL NOT 直接改动契约声明或类形态；
跨族持有 SHALL 经无契约只读视图与构造期快照实现，查询接口边界 SHALL
还原既有 pojo 返回类型，调用面 SHALL 零改动。达成无跨族引用后 SHALL 销项。

#### Scenario: S29 在册 pojo 视图隔离 SHALL 可回归

- **WHEN** 回添持有者的具体 pojo 字段 / 集合值类型，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  视图隔离与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 进程级注册表 SHALL 经无契约状态视图持有战斗信息

进程级注册表 SHALL NOT 以字段直接持有跨契约族战斗信息 pojo；
SHALL 经无契约只读状态视图持有，统计经视图状态查询完成，
既有查询接口签名与调用面 SHALL 零改动。达成无跨族引用后 SHALL 销项。

#### Scenario: S30 注册表状态视图 SHALL 可回归

- **WHEN** 回添注册表的具体 `BattleInfo` 字段 / 返回类型，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  状态视图与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 在册 pojo 的 copy-on-write 容器 SHALL 经无契约存储承接

同时登记在第 3 步契约作用域基线中的 pojo SHALL NOT 直接改动契约声明；
以复制整张表 → 修改副本 → 整体替换字段为访问形态的持有者，
SHALL 把容器收敛到无契约具名存储接口，由编译期图按同一 owner 线程提供，
copy-on-write 语义与所有公开方法签名 SHALL 保持不变。
达成无跨族引用后 SHALL 销项。

#### Scenario: S31 copy-on-write 配置表存储 SHALL 可回归

- **WHEN** 回添持有者的具体 pojo Map 字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  无契约存储与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

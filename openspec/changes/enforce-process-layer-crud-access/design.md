# Design

## Context

实测口径（2026-12-26，`python /c/tmp/survey_process_layer.py`）：按 `implements` 直接声明
统计，8 个模块共 151 个 Process* 实现类：

| 层 | 数量 | 形态 |
|---|---|---|
| `ProcessController` | 9 | 8 个 `*RuntimeBootstrap` + `common/actor/ProcessGlobalActorRuntime` |
| `ProcessService` | 81 | 业务服务、配置服务、注册表封装 |
| `ProcessDao` | 48 | 配置表管理器 / 注册表 / JDBC repository |
| `ProcessPojo` | 13 | 配置值对象、Row、枚举、快照 |

- controller 直接引用 dao 类型 **48 处**（集中在 8 个启动壳，全部为 `new Xxx(...)` +
  `configure(...)` 显式装配）；controller 引用 service 类型 53 处（正向）。
- service 引用 ProcessPojo **22 处**：`ServerConfig` 8、`BattleType` 7、
  `AiRobotIdentity` 3，其余各 1。
- pojo 手写方法：`ExplicitHandlerCollection` / `ExplicitDeserializerConfigCollection`
  各 1 个；其余 11 个已贫血或 Lombok。
- dao 已有具名 CRUD 入口：`findById` 4、`save` 6、`update` 3、`delete` 3、
  `deleteById` 3、`existsById` 3、`findByPlayerId` 4、`findByUsername` 3。
- 既有进程级判据：`CommonLayerContractTest.dependenciesAreOneWay` 与
  `ProcessLayerContractTest.dependenciesAreOneWay` 按 `rankOf()` 检查**字段 / 构造参数 /
  方法签名**（类型级）；`check_layer_hygiene.py` 的 J1~J4 / J10 三族通用，
  J6/J7 只认 `InBattleEntity`；`BattleLayerContractTest` 的
  `upperLayersDoNotBypassServiceBoundary` 等只认 `InBattle*`。

## Goals / Non-Goals

**Goals**：进程级具备与 InBattle 同构的调用级 ctrl→service→dao 单向、
pojo 只允许由 dao 以类 DB 增删改查入口访问的硬门禁；13 个 pojo 贫血；
存量违规逐批销项至零；全 15 步与全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改 TcpSession* 族（本轮仅 Process*）；
不改 `ProcessGlobalActorRuntime` / `ProcessGlobalInbox` 等命令通道骨架的合法性；
不扩其它基线；不给 `VirtualExecutors` 引入新用法。

## Decisions

### D1 装配期例外（核心裁定，SHALL 与 CODEBUDDY.md 目标态一致）

用户选定「与 InBattle 完全同构」，但直接把 `upperLayersDoNotBypassServiceBoundary`
（controller 不得持有战斗状态容器字段）套到进程级会与项目目标态冲突：
每个模块由手写 `main()` 完成「读配置 → 显式装配 → 启动 → 关闭」，启动壳必然
`new` 出 dao 并注入 service；`check_di_contract_coverage.py` 的
`ASSEMBLY_FILE_MARKERS` 也明确豁免装配类。
故裁定：判据 SHALL 区分**装配期构造 / 注入**与**运行期业务方法调用**——
controller 里 `new XxxDao(...)` 与把 dao 作为参数传给 `configure(...)` 合法；
controller 在运行期方法里对 dao 类型接收者调用 CRUD / 查询方法 SHALL 报违规。
SHALL NOT 通过把启动壳改成非 controller 或给 controller 加豁免清单来绕过。

### D2 pojo 访问口径：只禁状态变更，不禁数据流

InBattle 的 J7 只禁「controller / service 源码里对实体类型接收者的 setter 调用」，
pojo 作为参数 / 返回值传递是合法数据流。进程级 SHALL 同构：
禁 `setXxx` / `addXxx` / `putXxx` / `clear` / `remove` 等状态变更调用，
允许把 `ServerConfig` / `BattleType` / `*Row` 等不可变值对象作为参数传递。
`ServerConfig` 等 22 处 service 引用中绝大多数是读配置值，SHALL NOT 误判为违规。
状态变更 SHALL 走 dao 的具名 CRUD 入口（按主键），SHALL NOT 用函数式参数 / lambda。

### D3 dao 具名 CRUD 入口形态

dao 层 SHALL 提供 `insert` / `update` / `delete` / `query`（或既有 `findById` /
`save` / `deleteById` / `existsById`）这类按主键定位的具名入口；
service / controller SHALL 只传主键与不可变值，SHALL NOT 接受 `Consumer` /
`Function` / `Supplier` / `Runnable` 参数（A10 / J7 同源）。
判据的可判定子集：dao 层方法签名 SHALL NOT 出现函数式接口参数。

### D4 调用级单向判据

- P1：controller 运行期调用 dao 业务方法 / service 反向调用 controller /
  dao 调用 service / controller ⇒ 违规；装配期构造与注入按 D1 排除。
- P2：controller / service 对 ProcessPojo 类型接收者的状态变更调用 ⇒ 违规。
- P3：ProcessPojo SHALL 用 Lombok 生成访问器、源码只保留字段 / 构造器 / 注解，
  SHALL NOT 声明手写方法（含 getter / setter / 值查询 / `toString`）。
- P4：dao 层方法签名 SHALL NOT 出现函数式接口参数。
- 存量由 `process_layer_access_allowlist.txt` 以只减不增方式登记（每行
  `<rel_key>|<judge>|<calls>|<reason>`），一致性按 `STALE` 与调用数增加判据强制，
  SHALL NOT 追加新违规文件放行。

### D5 分批顺序

门禁与语义锁先行 → 基线登记存量 → 按模块逐批收口直接 POJO 访问与 dao 入口 →
pojo Lombok 化 → 基线清零后转纯全量硬门禁 → 回归与归档。
每批独立跑第 15 步门禁、定向测试、单独本地 commit（不 push）。

### D6 Risks / Trade-offs

- **装配期与运行期的词法区分**是保守静态检测（非完整 Java 解析器），
  误报 SHALL 按规则补例外并同步脚本，SHALL NOT 直接放宽门禁。
- **pojo 贫血改造**会改变 2 个类的对外方法（属 P1 结构变更），
  发布 SHALL 走停服更新；SHALL NOT 为过门禁而保留手写方法。
- 不是「全库已零锁」：线程归属 16 条框架合法边界仍按规则 5 保留。

## Architecture Principles Compliance

1. A1 线程边界：本轮不动运行态线程归属，只加层次依赖判据，不适用。
2. A2 依赖方向 / DIP：P1 强制 controller → service → dao 单向，满足。
3. A3 异步统一走 VirtualExecutors：本轮不改异步，不适用。
4. A4 单一职责：pojo 贫血、dao 具名 CRUD 入口，满足。
5. A5 开闭：判据以基线只减不增逐批销项，不改动既有门禁形态，满足。
6. A6 不引入 Java 自造兜底：P4 禁函数式参数，满足。
7. A7 唯一归属：判据按 `implements` 契约族判定，不适用路由。
8. A8 值对象不可变：pojo 贫血 + 值对象传递，满足。
9. A9 不照抄死代码：改造时删除无调用点访问，满足。
10. A10 一文件一主体、禁 lambda / 匿名类 / switch：新脚本为 Python，
    Java 侧改造 SHALL 遵守，P4 额外禁函数式参数，满足。
11. A1-A10 之外的检查项（一至十九）按 `openspec/architecture-principles.md`
    走查：本轮不新增 Spring 注解、不新增业务单例、不改 BattleSession、
    不改消息 ID / 线格式、不动只读外部源码，均不适用。
12. 执行点：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、
    `check_all.py` 第 15 步与新增源码语义锁，满足「规范必须有强制执行点」。

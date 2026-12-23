# Proposal

## Why

`process-global-actor` 与 `thread-ownership-no-lock` 两份 spec 已规定：进程级注册表 SHALL 由唯一一条全局 actor 线程独占读写、SHALL NOT 需要并发容器或锁，跨线程 SHALL 只经并发队列投递命令消息。但 `scene-server/.../process/BattleSessionRegistry.java` 的 `battleSessions` / `battleInfos` / `userToBattle` 仍是三个 `ConcurrentHashMap`：实测写侧散落在装配线程、battle owner 线程与全局 actor 线程，读侧散落在收包线程与统计/出站链，并发容器正在给这些越界读写兜底。它没有被 CI 拦住不是漏检——`check_thread_ownership_no_lock.py` 实测命中 `ConcurrentHashMap`、`scope_of()` 判 `process`，只是该文件已登记在 `thread_ownership_allowlist.txt`（`process|ConcurrentHashMap|进程级注册表 / 全局单例（跨线程共享，待逐批销项）`），`scan()` 只校验「已登记 + API 属 `allowed_apis` 子集 + scope 一致」即放行；全库实跑 `allowlist=85 used=85 violations=0 stale=0`。由于 `STALE` 只在文件已不含登记 API 时触发，只要字段还是并发容器，条目就永远 `used`，基线不会自动到期，销项必须由 change 主动做。

本 change 由此发起「战斗会话注册表分批销项」路线图：按注册表逐条把越界读写收口到全局 actor 命令通道、把容器降级为普通 `HashMap` 并从基线销项，让实现追上既有 spec，而不是继续保持「文档规定单线程、代码靠并发容器兜底」的偏差。

## What Changes

- **本 change（批 1）**：以销 `BattleSessionRegistry` 这 **1 条**基线为界，把该注册表的越界读写收口到进程全局 actor 的具名命令，三字段降级为普通 `HashMap`，从 `thread_ownership_allowlist.txt` 销项；补语义锁测试与定向回归，锁定「回添并发容器或非 owner 线程就地写」为真红。为达成收口，允许改动该注册表的直接调用面（`EnhancedBattleSessionManager` 与其入站/出站入口、新增具名命令类），但 SHALL NOT 触碰其它注册表或别模块的基线条目。
- **后续批次（另开 change，本 change 只登记路线图，不实施）**：
  - 批 2：`UserNetRegistry`（`guid -> netInfo`、`(gsid,gcnid) -> guid`）同口径收口销项。
  - 批 3：`GateServerManager`（`gsid -> channel`）同口径收口销项。
  - 批 4+：scene-server 其余登记项（配置表、ID 序列、存量业务态）与 `central-server` / `common` / 各服的剩余基线条目，按模块分批，每批独立验证、独立本地 commit。
- **门禁增强不在本 change**：用户裁定「基线到期 / 批次判据」另开 change，本 change SHALL NOT 修改 `check_thread_ownership_no_lock.py` 的判据、SHALL NOT 新增基线条目、SHALL NOT 抬高任何基线计数，只做既有门禁下的销项。
- **BREAKING**：无外部 API / 协议变化；但入站消息由「连接线程就地查注册表并投递」改为「投递全局命令」，同步返回的成功/失败判定改为命令内日志，可观测行为有变化（见 Impact）。

## Capabilities

### New Capabilities

- `battle-session-registry-single-owner`：定义战斗会话注册表三张索引表的全局 actor 单线程归属、跨线程写命令化、无并发容器以及基线销项后可回归的行为契约（S1/S2/S3）。命名对齐既有 `battle-id-single-owner`，便于把后续同类注册表收口的结论沉淀到同一族能力下。

### Modified Capabilities

无。既有 `process-global-actor`（「全局线程独占注册表」「连接线程只投递命令」）与 `thread-ownership-no-lock`（三作用域零额外并发保护、跨线程只投命令）的 Requirement 已经描述目标行为，本 change 对齐实现、不修改其 Requirement；`cross-thread-dispatch-only` 亦不修改。

## Impact

- 代码：`scene-server` 的 `process/BattleSessionRegistry.java`、`process/EnhancedBattleSessionManager.java`、`handler/` 与 `service/` 中调用其查表入口的文件、`process/` 下新增的具名 `ProcessGlobalCommand` 实现类；测试新增 `BattleSessionRegistrySingleOwnerContractTest` 并调整相关定向用例。
- 门禁与基线：`thread_ownership_allowlist.txt` 删除 1 条（85 → 84），`check_all.py` 第 3 步、`check_cross_thread_dispatch.py` 第 13 步、`check_layer_hygiene.py` 第 11 步、`check_cross_scope_dependency.py` 第 14 步、`check_java_size.py` 第 12 步、`check_hotswap_shape.py` 第 5 步 SHALL 全绿；SHALL NOT 向任何 `*_allowlist.txt` 追加条目或抬高计数。
- 可观测行为：入站 handler 当前用 `submitBattleMessage` / `submitPlayerMessageByUser` 的 `boolean` 返回值 WARN/DEBUG 记录投递成败；改为命令投递后，成败日志 SHALL 移到全局 actor 线程内的命令体，消息键与语义保持可检索，SHALL NOT 静默丢包。协议线格式、消息 ID、战斗数值与 C++ 对齐结论逐字不变（A8）。
- 结构变更与发布：新增具名命令类、`implements` / 字段类型变更属 `JVM热更友好编码规范` 的 P1/P6，SHALL 走停服更新，SHALL NOT 走热更 patch。
- 架构原则与项目约束：触及 **A1**（线程边界与职责边界不得下沉）、**A2**（业务单例由编译期 DI 图持有，无 Spring 容器注解 / `getInstance()`）、**A3**（虚拟线程统一走 `VirtualExecutors`，本 change 不新建线程）、**A6**（完整复刻 C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、禁 lambda/匿名类/switch、J1~J10 与源文件规模）。不触及 A4（Nacos）、A5（路由唯一归属）、A7（ID 规则）、A8（线格式）、A9（只读外部源码）。无刻意偏离。
- 文档：本 change 是纯 Java 线程归属收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明中注明「无 C++ 语义变更，不同步对应服务器知识库」。

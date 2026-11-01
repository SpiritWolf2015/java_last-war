## 1. 建立 battle 域线程归属 spec

- [ ] 1.1 新建 `openspec/changes/audit-battle-thread-ownership/specs/battle-thread-ownership/spec.md`，
      固化 owner 线程唯一性、外部线程只能走 battle command、`volatile` 使用准则、
      `volatile` 引用不豁免对象内部字段、逐字段分类清单、越界写入登记六条需求（**已完成，待评审确认口径**）
- [ ] 1.2 在 `design.md` 的 Architecture Principles Compliance 表中逐条核对 1-16 项（**已完成**）
- [x] 1.3 执行 `openspec validate --changes` 确认 spec 格式与场景（4 个 `#`）合规

## 2. 审计 battle 域 `volatile` 字段并产出逐字段分类清单

- [x] 2.1 全量列出 battle 域 `volatile` 字段：`BattleSession`（14 处）、`BattleLifecycleCoordinator`（4 处）、
      `BattleActorRuntime`（1 处）、`GuideBattleSession`（3 处）、`BattleRuntimeContext`（1 处）
- [x] 2.2 对每个字段写明三要素：写线程、读线程、两者之间的发布边（`Thread.start()` / command 通道 / 无）
- [x] 2.3 按 spec 口径归类：`navMap`、`mapId`、`battleInfo`（装配期写入，判“冗余待删”但需标注 `refreshExistingRuntime` 例外）；
      `battleState`、`battleRushNpcUnlocked` 等（跨线程读写，判“保留/改为 command 收口”）
      实测结论：23 个字段中 18 个冗余待删、5 个保留（其中 4 个应改为 command 收口）；
      battleRushNpcUnlocked 实测为 owner 线程内读写，判冗余待删（见报告第 3 节）
- [x] 2.4 产出审计报告 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md`，含分类清单与判定依据，
      并标注审计基准 commit

## 3. 登记越界写入缺口清单

- [x] 3.1 登记**装配/刷新路径**：`EnhancedBattleSessionManager.createBattleWithId` → `refreshExistingRuntime`
      （运行期在 `ss-Session-N` 线程重设 `battleInfo` / `mapId` / `navMap`，无同步）
      实测订正：refreshExistingRuntime 已由归档 change 2026-10-31-align-cpp-reject-duplicate-create-battle 删除，
      Java 源码零命中；现存仅装配期写入（start() 之前，有 Thread.start() 发布边），风险降为低（见报告缺口 1）
- [x] 3.2 登记**心跳阶段推进路径**：`BattleHeartbeatManager.processHeartbeat`（`scene-battle-heartbeat` 线程）
      → `BattleService.processBattleHeartbeat` 直改 `BattleInfo` 阶段状态与截止时间
- [x] 3.3 登记**生命周期终止路径**：`endBattle` / `removePlayerFromBattle` 在连接线程写 `battleState` 并 `stop()`
- [x] 3.4 对每条缺口标注：入口、执行线程、被写状态、风险等级、收口方向；写入同一份审计报告

## 4. 核验 `volatile` 引用的对象内部字段

- [x] 4.1 核验 `BattleInfo` 内部字段（`status` / `startTime` / `*Deadline` / `inProgressInitialized` 等）的可见性修饰现状，
      确认零 `volatile` 且被心跳线程与连接线程写入，按 spec 判为越界写入并登记
- [x] 4.2 核验 `BattleState` 阶段切换中的 check-then-act（先读 `getStatus()` 再 `setStatus()`）落在哪条线程，
      跨线程的判为“应改为 command 收口”

## 5. 验证（不改代码，只确认审计未引入变更）

- [x] 5.1 确认本次改动只落在 `openspec/` 与 `docs/thread/` 下，`git status` 无 Java 源码改动
- [x] 5.2 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
      再跑定向回归确认未受影响：
      `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- [x] 5.3 `openspec validate --changes` 通过

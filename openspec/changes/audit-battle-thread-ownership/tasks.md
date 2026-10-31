## 1. 建立 battle 域线程归属 spec

- [ ] 1.1 新建 `openspec/changes/audit-battle-thread-ownership/specs/battle-thread-ownership/spec.md`，
      固化 owner 线程唯一性、外部线程只能走 battle command、`volatile` 使用准则、
      `volatile` 引用不豁免对象内部字段、逐字段分类清单、越界写入登记六条需求（**已完成，待评审确认口径**）
- [ ] 1.2 在 `design.md` 的 Architecture Principles Compliance 表中逐条核对 1-16 项（**已完成**）
- [ ] 1.3 执行 `openspec validate --changes` 确认 spec 格式与场景（4 个 `#`）合规

## 2. 审计 battle 域 `volatile` 字段并产出逐字段分类清单

- [ ] 2.1 全量列出 battle 域 `volatile` 字段：`BattleSession`（14 处）、`BattleLifecycleCoordinator`（4 处）、
      `BattleActorRuntime`（1 处）、`GuideBattleSession`（3 处）、`BattleRuntimeContext`（1 处）
- [ ] 2.2 对每个字段写明三要素：写线程、读线程、两者之间的发布边（`Thread.start()` / command 通道 / 无）
- [ ] 2.3 按 spec 口径归类：`navMap`、`mapId`、`battleInfo`（装配期写入，判“冗余待删”但需标注 `refreshExistingRuntime` 例外）；
      `battleState`、`battleRushNpcUnlocked` 等（跨线程读写，判“保留/改为 command 收口”）
- [ ] 2.4 产出审计报告 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md`，含分类清单与判定依据，
      并标注审计基准 commit

## 3. 登记越界写入缺口清单

- [ ] 3.1 登记**装配/刷新路径**：`EnhancedBattleSessionManager.createBattleWithId` → `refreshExistingRuntime`
      （运行期在 `ss-Session-N` 线程重设 `battleInfo` / `mapId` / `navMap`，无同步）
- [ ] 3.2 登记**心跳阶段推进路径**：`BattleHeartbeatManager.processHeartbeat`（`scene-battle-heartbeat` 线程）
      → `BattleService.processBattleHeartbeat` 直改 `BattleInfo` 阶段状态与截止时间
- [ ] 3.3 登记**生命周期终止路径**：`endBattle` / `removePlayerFromBattle` 在连接线程写 `battleState` 并 `stop()`
- [ ] 3.4 对每条缺口标注：入口、执行线程、被写状态、风险等级、收口方向；写入同一份审计报告

## 4. 核验 `volatile` 引用的对象内部字段

- [ ] 4.1 核验 `BattleInfo` 内部字段（`status` / `startTime` / `*Deadline` / `inProgressInitialized` 等）的可见性修饰现状，
      确认零 `volatile` 且被心跳线程与连接线程写入，按 spec 判为越界写入并登记
- [ ] 4.2 核验 `BattleState` 阶段切换中的 check-then-act（先读 `getStatus()` 再 `setStatus()`）落在哪条线程，
      跨线程的判为“应改为 command 收口”

## 5. 验证（不改代码，只确认审计未引入变更）

- [ ] 5.1 确认本次改动只落在 `openspec/` 与 `docs/thread/` 下，`git status` 无 Java 源码改动
- [ ] 5.2 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
      再跑定向回归确认未受影响：
      `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- [ ] 5.3 `openspec validate --changes` 通过

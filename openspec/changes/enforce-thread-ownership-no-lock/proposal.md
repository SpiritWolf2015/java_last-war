# Proposal：把「零额外加锁」规则从战斗内扩到三作用域并全库强制

## Why

2026-11-28 只读核查 `MatchmakingService#matchPlayers`（`ConcurrentHashMap`）时发现两个偏差：

1. **规则覆盖面不足**：`.codebuddy/rules/战斗内线程安全与零额外加锁规则.md` 的适用范围只写了
   `scene-server/src/main/java/.../sceneserver/`；`scripts/ci/check_battle_no_lock.py:29` 的
   `SCENE_REL` 也只扫这一个目录。全库实测 **87 文件 / 358 处**并发 API 命中，其中
   `scene-server` 22 文件全部在 22 项白名单内（门禁绿），**其余 65 文件 / 300 处完全不在
   扫描范围**（common 27、central-server 16、robot-client 10、gate-server 3、login-server 4、
   balance-server 3、all-in-one 2）。`BattleIdGenerator` 的 `AtomicLong` 冗余此前也是人工质疑
   才发现（`align-battle-id-generator-single-owner`），CI 从未报过——同一盲区再次命中。
2. **线程归属与契约脱节**：`MatchmakingService implements ProcessService`，但
   `ProcessService` 是四层契约里的空标记接口，只表达进程级 DI 作用域，不表达线程归属。
   实测 `ReportGCMsgHandler`（`@MessageHandler(peer=GS)`，GS→CS 连接虚拟线程）在
   `:134/143/152/161` **直接调用** 4 个 `handle*`（写 `matchPlayers`），而
   `CentralProcessGraphEntry.java:131` 的 100ms periodicTask 在**全局 actor** 上跑
   `updateMatchMgr()` → `onBattleMatched()` → `createBattle()`。同一个进程级服务被两条线程
   写，容器用并发 Map 压症状、字段用 volatile 兜可见性，正是规则 §10.4 禁止的
   「用恢复并发容器替代 command 通道收口」。

C++ 老服的三层其实同构：CS 主线程串行、每 TCP 会话一个处理线程、每 battle 一个
`BattleLogicThreadActor`，**层内零锁**，跨线程只经 `Active` 的 `concurrent_queue` 投递字节 /
命令。Java 侧应把这条规则写成三作用域通用，而不是只管战斗内。

## What Changes

- **规则改名 + 重写**：`战斗内线程安全与零额外加锁规则.md` → `线程归属与零额外加锁规则.md`；
  适用范围改为**进程级 / TCP 会话级 / 战斗内**三作用域：每个作用域内的业务运行态 SHALL
  在**同一个 owner 线程**内串行访问、SHALL NOT 用额外加锁 / 可见性修饰 / 并发容器；
  **不同线程之间 SHALL 只用并发队列投递命令消息**通信（command 通道），不得共享可变对象。
- **门禁改名 + 全库化**：`check_battle_no_lock.py` → `check_thread_ownership_no_lock.py`；
  扫描 8 个模块 `src/main/java`，按三作用域分类；命令队列类标为合法跨线程边界；
  新建 `thread_ownership_allowlist.txt` 全库基线（逐文件 scope / allowed_apis / reason）
  + STALE 销项 + `--self-test`；新增 / 改动文件默认硬阻断。
- **补强制执行点**：`openspec/config.yaml` context/rules 注入、
  `.codebuddy/workflows/change-review.js` 评审维度、相关 agent 检查项，
  以及 `CODEBUDDY.md` / `check_all.py` / `check_hotswap_shape.py` / 4 处现行 docs 引用同步。
  `openspec/changes/archive/` 历史文字按「只增不改」冻结。
- **收口 `MatchmakingService`**：`ReportGCMsgHandler` 的 8280 / 8284 / 8285 / 8287 分支改为
  经既有 `commandSink` 投递 4 个具名 `Runnable` 命令（A10 一文件一主体）；
  `matchPlayers` 降级为 `HashMap`、去掉 `lastSceneNotReadyLogMs` 的 `volatile`、
  订正 `:309` 与代码矛盾的注释；更新受影响测试与语义锁。

其余 65 个存量盲区文件本轮**登记基线并留后续逐批销项**，SHALL NOT 在本 change 里顺手
重写业务代码（「不静默扩范围」）。

## Capabilities

- `thread-ownership-no-lock`：三作用域线程归属与零额外加锁的可判定契约（ADDED）。

## Impact

- 规则 / 脚本 / 配置：`git mv` 2 个文件、`check_all.py` 第 3 步脚本名、
  `check_hotswap_shape.py` 注释、`CODEBUDDY.md`、4 处 SceneServerAnalysis / servers docs
  （改动文档按 docs-information-architecture 补 front matter 并保持原行尾）、
  `openspec/config.yaml`、workflow / agent。
- 新增：`scripts/ci/thread_ownership_allowlist.txt`（基线）、4 个 `*MatchCommand.java`、
  语义锁测试。
- 生产代码：`ReportGCMsgHandler.java`、`MatchmakingService.java`（容器降级 + 注释订正）。
- 门禁：`check_all.py` 10 步、`openspec validate`、`mvn clean test`、`git diff --check`、
  编码 / 行尾、真红（门禁回退 + 命令投递回退各 FAIL / 恢复 GREEN）。
- 发布口径：新增类与方法属 P1 结构变更，按**停服更新**发布，SHALL NOT 走 JVM 热更 patch。
- change 实施完成后保持 ACTIVE，待用户手动 push 后按同一流程同步主 spec 并归档。

# Tasks（修复 SS 装配期 owner 线程未启动导致的建战 NPE）

> 用户 2026-12-06 反馈：匹配后 Java 服务器仍报错、Unity 客户端仍未进选择英雄 UI。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 运行日志实证上一轮修复生效（`Sent CreateBattle to SceneServer`）与新 NPE
      堆栈、`CreateBattleResponse success=false` 连锁（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/EnhancedBattleSessionManager.java`
      （`battle/manager`，`InBattleService`）：`addPlayerToBattle` 的日志取值改为先取局部
      `Thread ownerThread = session.getProcessingThread()`，末位用
      `ownerThread != null ? ownerThread.getName() : "pending-start"`；不改装配 / 启动顺序。
      该文件仍只声明 `EnhancedBattleSessionManager` 一个顶层类型（A10），
      无 lambda / 方法引用 / 匿名类 / 嵌套类 / switch（三元表达式）；`implements InBattleService`
      不变（J2/J3），新增局部变量不新增 `static final` 常量（J1）、无 `transient`（J4）；
      不增删方法/字段/接口（P1/P5/P6 零变更）。规模：`addPlayerToBattle` < 200 有效行、
      类有效行 < 2000，SHALL NOT 动 `java_size_allowlist.txt`。
- [x] 1.2 新增 `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/manager/CreateBattleThreadStartOrderTest.java`
      （`src/test/java` 的 `sceneserver.battle.manager` 包，与被测类同包）：
      - `scenarioS1_pendingSessionAcceptsPlayerThenStarts`（对应 spec S1）：按
        `BattleSessionRuntimeFactoryTest.newFactory()` 先例构造真实 factory 与真实 manager，
        断言装配期 `getProcessingThread() == null`、`addPlayerToBattle` 返回 true、
        `startBattle` 后线程非 null 且 running，`finally` 中 `session.stop()`。
      - `scenarioS2_createBattleRequestSucceeds`（对应 spec S2）：
        `BattleMessageService.handleCreateBattle` 配真实 manager 与 mock
        `GateServerManager` / `ServerConnectionManager`，构造带 1 个真人 userinfo 的
        `CSToSS.CreateBattle`，断言返回 true、session running、玩家数 1。
      **真红验证**：把 1.1 改回 `session.getProcessingThread().getName()` 后两例 SHALL
      FAIL / ERROR，恢复后全绿。
      该文件只声明一个顶层类型（A10），无 lambda / 匿名类 / 嵌套类 / switch；
      `src/test` 不受源文件规模规范约束。

## 2. 验证

- [x] 2.1 真红验证：回退 1.1 后 `Tests run: 2, Failures: 1, Errors: 1`，
      且复现生产同一条 NPE 与 `Error handling create battle message`；恢复后
      `mvn -pl scene-server -Dtest=CreateBattleThreadStartOrderTest test` → exit=0、
      `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`、BUILD SUCCESS。
- [x] 2.2 形态与规模门禁：三项分别 scanned=1293 / violations=0，java size
      `allowlist=2 skipped=2 stale=0`，均 exit=0。
- [x] 2.3 `python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`（exit=0），
      `openspec validate --changes --specs` `159 passed, 0 failed`（exit=0）。
- [x] 2.4 全量 `mvn test`（8 模块，同一改动树）：exit=0、BUILD SUCCESS，
      各模块 158 / 1290 / 24 / 15 / 228 / 13 / 18 / 16，合计 1762，
      0 failures / 0 errors（`/tmp/mvn-test-evidence-2.log`）。
- [x] 2.5 运行实证（对应 spec S3 的服务端可观测部分）：`python scripts/lastwar.py build`
      BUILD SUCCESS；启动后 5 端口全 OPEN；以 `jshell` 生成 `CSToSS.CreateBattle` 字节并
      按小端帧注入 SS 50001（battleId=9999），日志实证 `thread=pending-start` 无 NPE、
      `Started battle owner thread`、`CreateBattleResponse ... success=true`、
      `Created battle 9999`、CS 侧 `ok=true`，SS/CS 新增日志 ERROR 均为 0；
      按后台任务精确停止后端口全释放、Nacos 未受影响。
      客户端 6/6 后进入选择英雄界面需 Unity 侧联调触发，本环境无法触发客户端匹配，
      该子项 SHALL NOT 记为已由本环境验证，由用户侧联调确认。
      （上述命令、exit code、用例数的被测树 commit hash 见 design 实施复核。）

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-create-battle-pending-thread-npe -y` 同步主 spec，
      归档产物本地 commit（不 push）。

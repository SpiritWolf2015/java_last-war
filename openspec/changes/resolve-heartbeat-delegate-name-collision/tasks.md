> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（默认 JDK 11 无法编译本工程）。

## 1. 全库实证

- [x] 1.1 全库 Grep `HeartbeatTickDelegate`（含 import / 同包 / 全限定名字符串 / 反射），确认 Java 生产仅 2 个类定义 + 2 处 `new`，测试零引用。
- [x] 1.2 实证两者串联在同一条 owner 线程 100ms 心跳链：`BattleActorRuntime:170` → `BattleTickDispatcher:78` → di 版 → `BattleSession:2340-2341` → manager 版 → `BattleHeartbeatTickSystem.tick` → `BattleService.advanceBattlePhase`；结论「两者都活跃，都不能删」。

## 2. 改名与调用点同步

- [x] 2.1 `git mv` di 版 → `SessionHeartbeatDelegate.java`、manager 版 → `BattlePhaseHeartbeatDelegate.java`；改类名 / 构造器名 / Javadoc（写明职责、链路位置、改名来源）。
- [x] 2.2 同步 `BattleAssembler.java:193` 与 `BattleSessionRuntimeFactory.java:193` 的 `new` 调用；保留 `setHeartbeatTickDelegate` 方法名与 `heartbeatTickDelegate` 字段名。
- [x] 2.3 全库复核 Java 生产侧旧类名零残留（仅保留方法名与 Javadoc 改名说明）、4 个 Java 文件保持纯 CRLF / UTF-8 无 BOM；`mvn -pl scene-server -am compile -DskipTests` 通过。

## 3. 文档勘误（只增不改）

- [x] 3.1 `08-Java迁移代码对照表.md` §31.2 同名类辨析段后追加「2026-11-25 已改名」勘误。
- [x] 3.2 `details/01-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md` §12.2 同名类辨析段后追加同口径勘误。
- [x] 3.3 归档 change / 历史文档里的旧类名按只增不改保留原文，不回写 C++ 知识库（无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节注明「无 C++ 语义变更，不同步对应服务器知识库」）。

## 4. 回归与收尾

- [x] 4.1 定向 8 个测试类 + `mvn -pl scene-server test` + `mvn clean test` 全量 → 全绿。
- [x] 4.2 `python scripts/ci/check_all.py` 8 步 + `openspec validate --changes` / `--specs` + `git diff --check` → 全部通过。
- [x] 4.3 本地 `git commit`（不 push），change 保持活动，待用户 push 后由用户要求归档。

## 验证证据（2026-11-25，Java 21）

被验证树基线 HEAD=9a614cb1（归档 `align-cpp-battle-thread-ownership` 后、用户已 push）；本批 commit hash 见最终提交报告。

- 编译：`mvn -pl scene-server -am compile -DskipTests -q` → exit 0（COMPILE_OK）。
- 旧类名残留核查：Java 生产 0 处类名残留（4 处命中均为 `setHeartbeatTickDelegate` 方法名与新类 Javadoc 的改名说明）。
- 行尾 / 编码：4 个 Java 文件均 CR=LF、UTF-8 无 BOM、末尾单换行；change 产物与知识库追加均按目标文件原行尾构造。

### 回归结果（2026-11-25 全部完成）

- 定向基线：8 个测试类（BattleHeartbeatTickSystemTest / BattleActorRuntimeTest / BattleLifecycleCoordinatorTest / BattleSessionRuntimeFactoryTest / BattleUnitTickSystemTickTest / BattleSightTickSystemTickTest / PhaseBridgeTest / BattleServiceSelectRunePhaseTest）全绿。
- 模块 / 全量回归：`mvn -pl scene-server test`、`mvn clean test` 依次 exit 0；全量 surefire **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件）。
- `python scripts/ci/check_all.py`：8 步 ALL CHECKS PASSED（编码 0 / 语言 0 / 战斗零锁 0 / 热更形态 --all 0 / 结构 diff report / spotless / checkstyle / 契约测试全过）。
- `openspec validate --changes` 9 passed / 0 failed；`--specs` 118 passed / 0 failed；`git diff --check` CLEAN。
- 文档勘误：`08` §31.2 / `details/01` §12.2 各追加 1 条 2026-11-25 勘误（numstat 7/0、8/0，纯追加），旧同名类坑点登记按只增不改保留。
- 归档与提交：本 change 为 `skip_specs: true`，归档不产生主 spec；本地 commit hash 见最终提交报告，**未 push，由用户手动 push**；归档待用户 push 后明确要求。

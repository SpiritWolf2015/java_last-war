# Tasks（D4 门禁退场 / 彻底迁到承载者）

> 用户 2026-12-05 裁定：彻底迁到承载者，连续做完、不中途打断，可拆多个本地 commit，
> 最后归档；仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线（已完成）

- [x] 0.1 全库实测：28 个门禁方法 / 33 处 `gateHelper.` / 36 个门禁命令类 /
      约 1199 处 `session.` 调用点 / 145 个文件 / 3 个强源码锁 / 规则第 5 节与
      2 个 agent 检查表 / 现行主 spec 结论（见 design 立项实测表）。
- [x] 0.2 用户裁定本轮范围 = 彻底迁到承载者（根对象删 28 个 facade 方法）。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / 2 个 spec delta /
      `tasks.md`；`openspec validate --changes` 通过（旧门禁 requirement 用 REMOVED 退场）。
- [x] 0.4 上一 change 已归档并推送，工作区干净、无活动 change。

## 1. 承载者先行（保证可编译）

- [x] 1.1 新建 `BattleCommandAccess` 窄接口（28 方法）与 `BattleCommandAccessImpl`
      （`implements BattleCommandAccess, InBattleService`，唯一字段 `final BattleSession session`），
      方法体 = 原根对象同步执行体 + 保留 `shouldSkip` 参数校验，委托到 `session.getXxx()`
      装配 getter；SHALL NOT 出现 `gateHelper` / `guardVoid` / `new XxxCommand`。
- [x] 1.2 `BattleSession` 补所需装配 getter；`BattleAssembler` 早构造 `commandAccess`
      并作为第 16 个实参注入 `BattleCapabilityBundle`；bundle 增字段 / implements /
      28 个单行委托；`TestCapabilitySource` / `TestBundles` 同步补接口与委托。
- [x] 1.3 编译通过，定向回归基线不回归。

## 2. 根对象收敛与调用点迁移

- [x] 2.1 删除 `BattleSession` 的 28 个 facade 方法、`gateHelper` 字段与构造、
      `BattleThreadGateHelper` 依赖；保留 `BattleCommand` 基类与 actor 命令通道。
- [x] 2.2 按编译日志驱动把 `session.xxx(...)` 调用点迁移到
      `session.getCapabilityBundle().xxx(...)`；`TestCapabilitySource` 的 `session.xxx`
      桥接改到 `bundle().xxx`；SHALL NOT 误伤 `service.` / `space.` 等同名接收者。
- [x] 2.3 删除 33 个门禁 `*Command` 类（保留 `BattleCommand` / `FinishBattleCommand` /
      `StopInBattleThreadCommand`）、`BattleThreadGateHelper.java` 与 4 个门禁辅助类；
      `BattleThreadContext` 的 `shouldEnqueueToBattleThread` / `submitCommand` 保留
      供 actor 命令通道使用。
- [x] 2.4 场景-server 全量 1282 用例全绿（含此前依赖门禁行为的测试按 B4 终态演进断言）。

## 3. 规则、agent、源码锁与收尾

- [x] 3.1 修订 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节与
      `.codebuddy/agents/{architecture-reviewer,java-implementer}.md` 的门禁检查项，
      SHALL NOT 留下「所有 battle 写操作必须由 BattleSession 线程门禁收口」旧口径。
- [x] 3.2 演进 3 个强门禁锁（`BattleThreadGateNoDuplicationTest` /
      `BattleFacadeBehaviorParityTest` / `BattlePartialCapabilityGatewayParityTest`）与
      8 个 B3 结构终态锁到 B4 终态：根对象零门禁、命令类不在位、承载者零门禁模板、
      16 接口 / 17 parents / 245 方法计数；回添即 FAIL。
- [x] 3.3 `mvn test`（8 模块）+ `python scripts/ci/check_all.py` 12 步 +
      `openspec validate --changes` 全绿；记录命令 / exit code / 用例数 / commit hash。
- [x] 3.4 据实补记 design 实施复核、勾齐本 tasks.md、本地 commit（不 push）。

## 4. 归档

- [x] 4.1 `openspec archive retire-battle-thread-gate -y`：同步 delta spec 到主 spec
      （`battle-command-access` 新建、`battle-session-real-slimming` 演进 /
      旧门禁 requirement REMOVED）、归档 change 目录。
- [x] 4.2 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，归档说明中注明理由与已接受的行为等价性风险。
- [x] 4.3 归档产物本地 commit（不 push）；`openspec validate --specs` 与
      `openspec list` 复核无活动 change。

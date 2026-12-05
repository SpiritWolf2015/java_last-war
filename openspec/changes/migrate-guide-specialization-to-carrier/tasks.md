# Tasks（GuideBattleSession 特化判定迁移）

> 用户 2026-12-05 裁定：按 D5 只迁标志，连续做完、不中途打断，可拆多个本地 commit，
> 最后归档；仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线（已完成）

- [x] 0.1 全库实测：4 个覆写、6 类判定/钩子调用点、6 个相关测试与源码锁、
      现行主 spec「白名单职责保留」结论（见 design 立项实测表）。
- [x] 0.2 用户裁定本轮范围 = 按 D5 只迁标志；3 个生命周期钩子与建战分支保留。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / 2 个 spec delta /
      `tasks.md`；`openspec validate --changes` 通过。
- [x] 0.4 上一 change 已归档并推送，工作区干净、无活动 change。

## 1. 实施（单批）

- [x] 1.1 `BattleGuideAccessImpl` 增加 `final boolean guideSpecialized`，构造签名改为
      两参；`supportsGuideBattleSpecialization()` 返回标志，删除委托回 session 的语句。
- [x] 1.2 `BattleAssembler` 早构造 `guideAccess` 时按 `session instanceof GuideBattleSession`
      写入标志，SHALL 在 `BattleCapabilityBundle` 构造前完成。
- [x] 1.3 删除 `BattleSession.supportsGuideBattleSpecialization()` 入口与
      `GuideBattleSession` 覆写；`BattleSession.handleGuideStepComp` 门禁与 LOGGER 参数
      改为 `getCapabilityBundle().supportsGuideBattleSpecialization()`；
      `BattleSessionModule:64` 改为 `assembler.guideAccess.supportsGuideBattleSpecialization()`。
- [x] 1.4 演进源码锁与测试：`BattlePartialCapabilityGatewayParityTest:205` 反向断言 +
      承载者标志源码锁；`BattleSessionGuideSpecializationTest` /
      `BattleSessionRuntimeFactoryTest` 的 `session.supports...()` 断言改经能力域集合；
      `TestCapabilitySource` 相应分支核对。SHALL NOT 删除断言或降低强度。
- [x] 1.5 定向回归（上述 4 个测试 + `BattleDiSmokeTest` + `SolderWaveSpawnTest`）、
      `mvn -pl scene-server test`（1282 用例）、8 模块 `mvn test` 全绿。

## 2. 门禁与收尾

- [x] 2.1 `python scripts/ci/check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 通过；记录命令 / exit code / 用例数 / commit hash。
- [x] 2.2 据实补记 design 实施复核（改动文件清单、实证订正、回归结果），勾齐本 tasks.md。
- [x] 2.3 本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」。

## 3. 归档

- [x] 3.1 `openspec archive migrate-guide-specialization-to-carrier -y`：
      同步 delta spec 到主 spec（`guide-specialization-carrier` 新建、
      `battle-session-real-slimming` 演进）、归档 change 目录。
- [x] 3.2 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，归档说明中注明理由。
- [x] 3.3 归档产物本地 commit（不 push）；`openspec validate --specs` 与
      `openspec list` 复核无活动 change。

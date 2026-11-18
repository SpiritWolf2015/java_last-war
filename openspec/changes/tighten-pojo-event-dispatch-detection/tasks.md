## 1. 建 change 与格式校验

- [x] 1.1 建活动 change `tighten-pojo-event-dispatch-detection`（proposal / design / tasks /
      `battle-pojo-anemia` 的 ADDED delta spec）。
- [x] 1.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0。

## 2. 收紧门禁实现

- [x] 2.1 给 `BattleLayerContractTest.hasBusinessFeature` 的 `cross` 追加
      `|| b.contains(".forEach(")`；先不登记，跑定向测试确认精确命中范围。
- [x] 2.2 记录组 A 真红证据：未登记时 `pojoClassesHaveNoBusinessMethods` SHALL FAIL
      并精确列出 7 个 `GameUnit.notifyXxx`，零误伤。
      证据：EXIT=1，`未登记的 pojo 业务方法: [GameUnit.notifyDamageTaken, notifyHealthRestored, notifyManaRestored, notifyDead, notifyRevived, notifyMoved, notifyKillAchieved]`，清单正好 7 项、无其它方法。
- [x] 2.3 按 `battle-pojo-anemia` req1 把 7 个事件通知逐方法论证后登记进
      `D1_ALLOWED_METHODS`（1 项 → 8 项），同步修订该名单 Javadoc。
- [x] 2.4 补 2 个语义锁定测试：未登记的 lambda 事件派发 SHALL 被识别；
      7 个 notify SHALL 在登记名单中。用例数 14 → 16。
- [x] 2.5 不改 `GameUnit` 生产代码、不引 Lombok、不改 `battle-pojo-anemia` req1 文本。

## 3. 验证

- [x] 3.1 定向 `mvn -pl scene-server -Dtest=BattleLayerContractTest test` 全绿，记录用例数。
      证据：EXIT=0，16 例全绿（原 14 例 + 2 个语义锁定测试）。
- [x] 3.2 组 B 真红验证：临时去掉 `.forEach(` 特征，
      `unregisteredEventDispatchShallBeDetected` SHALL FAIL；`try/finally` 自动恢复后复跑全绿。
      证据：`BROKEN` EXIT=1，16 例中仅 `unregisteredEventDispatchShallBeDetected` FAIL
      （expected <true> but was <false>），其余 15 例绿；`RESTORED=1` 后 EXIT=0。
- [x] 3.3 全量 `mvn test` 通过，记录退出码与各模块用例数。
      证据：EXIT=0 / BUILD SUCCESS；common 93 / scene-server 1124 / gate 18 / login 14 /
      central 172 / balance 14 / robot 18，全模块 0 Failures / 0 Errors。
      scene-server 由批次 1 的 1122 升至 1124，正好 +2 个语义锁定测试。
- [x] 3.4 `python scripts/ci/check_all.py` 端到端 EXIT=0（确认 `*ContractTest` CI 门禁仍绿）。
      证据：EXIT=0，四步全绿，`encoding: scanned=2295 violations=0`，JDK 21.0.12。
- [x] 3.5 `git diff --check` 通过；修改既有文件保持纯 CRLF；全库编码 0 违规。
      证据：`git diff --check` EXIT=0；`BattleLayerContractTest.java` CR=635 LF=635；
      编码检查 2295 文件 0 违规。
- [x] 3.6 **单独本地 commit（不 push）**，commit message 注明本 change 名与「第二批：门禁收紧」。

## 4. 归档

- [x] 4.1 勾选本文件全部条目并补齐证据；`openspec validate --changes` 通过。
- [x] 4.2 归档 change（移入
      `openspec/changes/archive/2026-11-18-tighten-pojo-event-dispatch-detection/`），
      按 ADDED delta 把新 Requirement 追加进主 spec `battle-pojo-anemia/spec.md`，
      本地 commit（不 push）。

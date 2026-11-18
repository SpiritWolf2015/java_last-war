## 0. 建 change 产物

- [x] 0.1 本 change 的 `proposal.md` / `design.md` / `tasks.md` 与
      `specs/battle-pojo-anemia/spec.md` delta（ADDED 3 个 Scenario）。
- [x] 0.2 `openspec validate --changes` 通过，勾选时记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0（含本 change）。

## 1. A 档 5 类 Lombok 化与销项

- [x] 1.1 `scene-server/.../battle/di/BattleSeed.java`：加 `@Getter`，删除 6 个手写 getter；
      保留 `public final class ... implements InBattlePojo`、构造器、Javadoc、4 个 import。
- [x] 1.2 `scene-server/.../battle/model/BattleMessageContext.java`：加 `@Getter`，
      删除 5 个手写 getter；保留构造器（含 `System.currentTimeMillis()`）、
      `ChannelHandlerContext` import。
- [x] 1.3 `scene-server/.../battle/model/BattlePlayer.java`：加 `@Getter`/`@Setter`，
      删除 3 getter + `isReady()` + `setReady()`；保留构造器、`ready` 字段初值。
- [x] 1.4 `scene-server/.../battle/model/BattleUserInfoId.java`：加
      `@Getter`/`@Setter`/`@EqualsAndHashCode`，删除 2 getter + 2 setter + `equals` + `hashCode`；
      删除 `java.util.Objects` import；保留 `implements InBattlePojo, Serializable`、
      `serialVersionUID`、两个构造器。
- [x] 1.5 `scene-server/.../damage/CombatResult.java`：加 `@Getter`，删除 3 个手写 getter
      与自定义 `toString()`（零调用点死代码，SHALL NOT 用 `@ToString` 替代）；
      保留构造器、3 个 `final` 字段。
- [x] 1.6 `scene-server/src/test/.../battle/layer/BattleLayerContractTest.java`：
      从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删除 5 个 FQN（35 → 30）、Javadoc 计数同步；
      新增 `batchADtoClassesShallBeCleanAndUnregistered` 语义锁定测试
      （断言 5 类零手写方法、未登记、访问器签名仍可用：`getBattleId`/`isReady`/`isTargetKilled`/`getBattleId(Long)` 等）。

## 2. 验证

- [x] 2.1 `mvn -q spotless:apply` 后 `test-compile` 通过（确认 Lombok 生成的方法签名
      与全库调用点一致）；`mvn checkstyle:check` 硬门禁通过（Lombok import 分组正确）。
      证据：`spotless:apply` EXIT=0；`test-compile -DskipTests` EXIT=0（162 处 `getBattleId()`
      等调用点全部匹配 Lombok 生成签名）；`checkstyle:check` EXIT=0。
- [x] 2.2 定向 `mvn -pl scene-server -Dtest=BattleLayerContractTest test` 全绿，记录用例数
      （应为 21 例：原 20 + 新增 1）。
      证据：EXIT=0 / BUILD SUCCESS，21 例全绿。
- [x] 2.3 真红验证：临时把一个手写 getter 写回某个已销项类（如 `BattleSeed.getBattleId()`），
      `pojoClassesHoldNoHandwrittenMethods` 与语义锁定测试 SHALL FAIL；
      `try/finally` 自动恢复后复跑全绿。记录 FAIL 用例名与退出码。
      证据：`BROKEN` EXIT=1，21 例中仅 2 例 FAIL：`pojoClassesHoldNoHandwrittenMethods` 与
      `batchADtoClassesShallBeCleanAndUnregistered`（精确报 `BattleSeed SHALL 零手写方法`）；
      `RESTORED=1` 后 `BASELINE_GREEN=1` EXIT=0。
- [x] 2.4 全量 `mvn test`（BUILD SUCCESS、记录各模块用例数）+
      `python scripts/ci/check_all.py`（6 步）端到端 EXIT=0；
      `git diff --check` 通过；全库编码 0 违规；既有 Java 文件保持纯 CRLF。
      证据：全量 `mvn test` EXIT=0 / BUILD SUCCESS（common 93 / scene-server 1129 /
      gate 18 / login 14 / central 172 / balance 14 / robot 18，0 Failures）；
      `check_all.py` 6 步 EXIT=0 / ALL CHECKS PASSED（encoding 2315 / language 1050 /
      battle-no-lock 396 全 0 违规），JDK 21.0.12；`git diff --check` EXIT=0；
      6 个改动文件均纯 CRLF。

## 3. 提交与归档

- [x] 3.1 勾选本文件全部条目并补齐证据；`openspec validate --changes` 通过。
      **单独本地 commit（不 push）**，message 注明「A 档 5 类 Lombok 化销项」。
- [x] 3.2 本轮纯 Java 重构、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      工程化例外不派 doc-syncer；归档说明里注明理由。
      证据：仅改动 5 个 POJO + 门禁测试 + 总索引进度登记（纯工程化进度，非 C++ 语义结论），
      `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` 待办段把「其余 35 个」
      更新为 30 并登记 4 档分级与后续分批方针；未触碰 ss 知识库任何 C++ 语义文档。
- [x] 3.3 归档 change（`mv` 到 `openspec/changes/archive/<日期>-lombok-pojo-batch-a-dto/`）
      并按 `specs/battle-pojo-anemia/spec.md` 的 ADDED Requirements 追加到主 spec；
      最终本地 commit（不 push），报告汇总与 commit hash。
      证据：change 移入 `openspec/changes/archive/2026-11-18-lombok-pojo-batch-a-dto/`；
      主 spec `battle-pojo-anemia` 追加 ADDED requirement「渐进缺口清单 SHALL 随批次收敛」
      与 3 个 Scenario；归档前 validate 12 passed / 0 failed，归档后 11 passed / 0 failed。

## 4. 后续待办（本轮不实施，登记）

- B 档 9 个枚举、C 档 11 个值对象：按用户裁定「枚举查找 / 值对象原语一律迁出到
  service」逐批销项；执行时需评估修订 `battle-pojo-primitive-exceptions` spec。
- D 档 10 个大类（`GameObject→GameUnit→Hero/NPC` 继承体系）单独开后续 change 逐层拆子批。
- `BattleMessageContext` / `BattlePlayer` 构造器自带 `System.currentTimeMillis()`，
  与 `battle-pojo-anemia`「构造器不触达时间源」requirement 相悖，属既存缺口，
  单独 change 参数化修复。

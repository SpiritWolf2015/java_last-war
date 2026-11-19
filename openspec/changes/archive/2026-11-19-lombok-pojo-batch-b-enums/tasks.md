## 0. 建 change 产物

- [x] 0.1 `proposal.md` / `design.md` / `tasks.md` + 2 个 spec delta
      （`battle-pojo-anemia` ADDED、`battle-pojo-primitive-exceptions` MODIFIED）。
- [x] 0.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0（含本 change）。

## 1. 子批 B1：8 个纯枚举迁出 + 销项

- [x] 1.1 8 个枚举加 `@Getter`、删除手写字段 getter；`boolean affectedByBuff → isAffectedByBuff()`
      等签名由 Lombok 生成、与调用点一致。
- [x] 1.2 新建 4 个就近静态 service（`implements InBattleService`，中文 Javadoc）：
      `damage/DamageTypeService`（`fromCode`/`canBeDefended`/`isDOT`）、
      `gameobject/base/GameObjectCampService`（`fromCode`）、
      `passive/PassiveSkillTriggerTypeService`（`fromCode`）、
      `skill/SkillStateService`（`isRunning`/`canBeInterrupted`）。
- [x] 1.3 8 个枚举删掉全部查找/谓词/toString 方法；零调用死代码
      （`BattleState.fromCode`、`GameObjectType.fromCode/fromName`、`GameUnitType.fromCode`、
      `SkillState.fromValue`、`AttributeType.getByPropertyName`、`SkillState.toString`）
      SHALL 直接删除而非迁到 service。
- [x] 1.4 改生产调用点到 service（严格甄别 `isRunning` 接收者）：
      `SkillStateSyncSystem:97,102,103,107,129,143`、`GameUnit:1060,1068`、
      `MoveRejectStateSyncService:101`、`Skill.java:379`（`canBeInterrupted`）、
      `GameObjectCamp.fromCode` 6 处（`BattleMapNpcManager`/`BattleSpawnSystem`×3/`SightSystem`×2）、
      `PassiveSkillConfigManager:240`；`Skill`/`BattleActorRuntime`/`BattleSession` 的同名
      `isRunning` SHALL NOT 改动。
- [x] 1.5 改测试调用点到 service：`DamageTypeTest`（47）、`GameObjectCampTest`（9）、
      `CampRelationServiceTest`（5）等；确认全库 `Enum.fromCode(` / `.isDOT()` /
      `.canBeDefended()` / `SkillState 接收者 .isRunning()` 零残留。
- [x] 1.6 门禁测试：从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删 8 FQN（30→22）、Javadoc 计数；
      新增 `batchBEnumsShallBeCleanAndUnregistered` 语义锁定测试（9 类零手写方法、未登记、
      service 方法语义正确）。
- [x] 1.7 B1 定向回归：`mvn -pl scene-server -Dtest=BattleLayerContractTest,DamageTypeTest,GameObjectCampTest,CampRelationServiceTest,SkillManagerTest,SkillCastSwitchTest,HeroAutoAttackSupportTest test`；
      记录用例数、退出码。**单独本地 commit（不 push）**。
      证据：`spotless:apply` EXIT=0；`test-compile -DskipTests` EXIT=0（Lombok 生成签名与
      全库调用点匹配，暴露并修正所有遗漏）；定向 153 例全绿（BattleLayerContractTest 22、
      DamageTypeTest 31、GameObjectCampTest 10、CampRelationServiceTest 6、GameUnitTest 41、
      SkillManagerTest 39、SkillCastSwitchTest 4）；`checkstyle:check` 首轮因 GameUnit:1060
      全限定名行 130 字符 FAIL，改短名 + import 后 EXIT=0；`git diff --check` 通过；
      全库枚举类直接调查找/谓词方法残留 ZERO。

## 2. 子批 B2：AttributeModifier 迁移 + 销项

- [x] 2.1 `AttributeModifier` 加 `@Getter`/`@Setter`，删 10 个手写 getter、
      `update`/`deactivate`/`toString`；保留 3 个构造器（含参数化 `nowMillis`）与内部
      `enum ModifierType`。
- [x] 2.2 新建 `attribute/AttributeModifierService`（`implements InBattleService`，静态
      `update(AttributeModifier,long)`/`deactivate(AttributeModifier)`），经
      `isActive/getEndTime/setActive` 读写，行为与原方法体一致。`deactivate` 经全库复核
      当前生产零调用，按 design 决策 2 以对称 API 形式保留于 service（与 `update` 并列），
      不落回 pojo。
- [x] 2.3 改 `HeroAttribute:272` 调用点；`isModifierExpired` 的 `isActive/getEndTime`
      getter 调用不变（Lombok 生成）。
- [x] 2.4 门禁测试销最后 1 FQN（22→21）、Javadoc 计数（22→21）、语义锁定测试补第 9 类
      （`batchBClassesShallBeCleanAndUnregistered`，含 `update`/`deactivate` 语义断言）。
- [x] 2.5 B2 定向回归：`mvn -pl scene-server -Dtest=BattleLayerContractTest,HeroAttributeTest test`；
      记录用例数、退出码。**单独本地 commit（不 push）**。
      证据：`mvn spotless:apply` EXIT=0；`mvn -pl scene-server test-compile` 首轮 FAIL
      （`BattleLayerContractTest:672,677` 缺 `AttributeType` import——上一轮
      `test-compile -DskipTests` 因 `skip-tests-fully` 跳过测试代码编译而未暴露，
      也是定向后台任务卡住的根因），补 import 后 EXIT=0；定向回归 49 例全绿
      （HeroAttributeTest 27、BattleLayerContractTest 22），0 Failures / 0 Errors，
      EXIT=0，24.338s；`mvn -pl scene-server checkstyle:check` EXIT=0；
      `git diff --check` 通过；4 个改动文件实测纯 CRLF（CR=LF）、行尾保持；
      全库 `modifier.update(` / `modifier.deactivate(` / `.deactivate()` 零残留，
      `AttributeModifierService.` 命中 4 处（HeroAttribute:272 生产 + 语义锁定测试 3 处）；
      3 参数 `new AttributeModifier(...)` 属 `BuffEffect` / `AttributeCalculator` /
      `EffectConfig` 的同名静态内部类，与本批顶层 `attribute.AttributeModifier` 无关。

## 3. 子批 B3：全量验证、归档

- [x] 3.1 真红验证：把一个已迁出的查找/谓词方法写回某销项枚举，
      `pojoClassesHoldNoHandwrittenMethods` 与语义锁定测试 SHALL FAIL；恢复后全绿。
      证据：给 `DamageType` 临时写回 `public boolean isDOT()`，跑
      `mvn -pl scene-server -Dtest=BattleLayerContractTest test` 得 22 例 2 Failures
      （`pojoClassesHoldNoHandwrittenMethods:555` 报 `[DamageType.[isDOT]]`、
      `batchBClassesShallBeCleanAndUnregistered:658` 断言零手写方法失败），BUILD FAILURE；
      `git checkout --` 恢复后重跑 22 例 0 Failures，BUILD SUCCESS。
- [x] 3.2 全量 `mvn test`（各模块用例数、0 Failures）+ `mvn clean install -DskipTests`；
      `python scripts/ci/check_all.py` 6 步 EXIT=0；`git diff --check` 通过；
      全库编码 0 违规；既有文件行尾保持。
      证据：全量 `mvn test` 10 模块 Reactor 全 SUCCESS，surefire 汇总
      289 测试类 / 1459 例 / 0 Failures / 0 Errors，03:40 min；
      `mvn clean install -DskipTests -q` EXIT=0；`python scripts/ci/check_all.py`
      6 步 ALL CHECKS PASSED（encoding 2325 文件 0 违规 / language 1055 文件 0 违规 /
      battle-no-lock 401 文件 allowlist 22 used 22 0 违规 / spotless:check /
      checkstyle:check / `*ContractTest` 门禁）；`git diff --check` 通过；
      4 个待编辑 md 实测纯 LF、B2 的 4 个 Java 改动文件纯 CRLF，行尾保持。
- [x] 3.3 勾齐 tasks、补证据；`openspec validate --changes` 通过。
      本轮纯 Java 重构、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节工程化例外
      不派 doc-syncer，归档说明里注明。
      证据：归档前 `openspec validate --changes` 12 passed / 0 failed，EXIT=0
      （含 11 个其它活动 change）；仅改动 Java 源码、门禁测试、openspec 产物与
      `docs/cppToJava/servers/00` 的工程进度待办段（纯工程化进度，非 C++ 语义结论），
      未触碰任何 C++ 语义知识库文档，故不派 doc-syncer。
- [x] 3.4 归档 change（`mv` 到 `openspec/changes/archive/<日期>-lombok-pojo-batch-b-enums/`）；
      同步 2 个主 spec（`battle-pojo-anemia` ADDED 追加、
      `battle-pojo-primitive-exceptions` MODIFIED 替换 Requirement 1）；
      总索引进度 30→21；最终本地 commit（不 push），报告三批汇总与 commit hash。
      证据：change 移入 `openspec/changes/archive/2026-11-19-lombok-pojo-batch-b-enums/`；
      主 spec `battle-pojo-anemia` 追加 ADDED requirement「枚举与带状态 POJO 的查找、
      谓词、状态逻辑 SHALL 迁入就近 service 并销项」与 4 个 Scenario；
      主 spec `battle-pojo-primitive-exceptions` 用 MODIFIED 替换 Requirement 1
      （新增「枚举查找与谓词不登记例外」Scenario）；`docs/cppToJava/servers/00`
      待办段 30→21、B 档 9 类登记为已完成；归档后 `openspec validate --changes`
      11 passed / 0 failed；最终本地 commit（不 push）。

## 4. 后续待办（本轮不实施）

- C 档 11 个值对象（`Position`/`Vector3` 等，`add` 543 处调用）与 D 档 10 个大类
  （`GameUnit` 228 方法、继承体系）逐批 / 单独 change。
- `BattleMessageContext`/`BattlePlayer` 构造器时间源（既存缺口）单独 change 参数化。

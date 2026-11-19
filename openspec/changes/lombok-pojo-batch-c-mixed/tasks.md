## 0. 建 change 产物

- [x] 0.1 `proposal.md` / `design.md` / `tasks.md` + 2 个 spec delta
      （`battle-pojo-anemia` ADDED、`battle-pojo-primitive-exceptions` MODIFIED）。
- [x] 0.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0（含本 change 与 11 个其它活动 change）。

## 1. 子批 C1：4 个遗留枚举（本轮实施）

- [x] 1.1 4 个枚举加 `@Getter`、删 10 个手写 getter；`name`/`description`/`typeId`/`code`
      字段 getter 由 Lombok 生成，签名与调用点一致。
- [x] 1.2 新建 3 个就近静态 service（`implements InBattleService`，中文 Javadoc）：
      `effect/StatusTypeService.isCrowdControl`、`goods/GoodsTypeService.isEquipment/isConsumable`、
      `skill/SkillTypeService.fromCode`。`AIState` 无真实调用，不建 service。
- [x] 1.3 13 个零调用死代码直接删除（`AIState` 4 谓词、`StatusType` 3 谓词 + `getByTypeId`、
      `GoodsType.isMaterial` + `getByTypeId`、`SkillType` 3 谓词），SHALL NOT 迁入 service。
- [x] 1.4 改 4 处真实调用点到 service：`StatusEffectManager:232`、`GoodsConfig:167,174`、
      `SkillConfig:771`；`skillManager.canCastSkill`（SkillManagerTest，3 处）、
      `config.isEquipment/isConsumable`（GoodsUseSystem，GoodsConfig 自身方法）、
      注释里的 `SkillConfig.isAOE()` SHALL NOT 改动。
- [x] 1.5 门禁测试销 4 FQN（21→17）、Javadoc 计数（21→17）、新增
      `batchC1EnumsShallBeCleanAndUnregistered` 语义锁定测试（4 类零手写方法、未登记、
      3 个 service 方法语义正确，8 条断言）。
- [x] 1.6 C1 回归：`mvn -pl scene-server test`（scene-server 全模块，含
      `BattleLayerContractTest` 门禁）+ `spotless:apply` / `checkstyle:check` /
      `git diff --check`；记录用例数、退出码。**单独本地 commit（不 push）**。
      证据：全库实测 21 类 677 手写方法、访问器占比 90%+；逐方法接收者甄别确认
      C1 仅 4 处真实调用（`StatusType.isCrowdControl` 1、`GoodsType.isEquipment/isConsumable`
      各 1、`SkillType.fromCode` 1），其余 13 个零调用直接删除；
      `mvn spotless:apply` EXIT=0（3 个新 service 由 LF 转 CRLF）；
      `mvn -pl scene-server test-compile` EXIT=0（Lombok 生成签名与全库调用点匹配）；
      `mvn -pl scene-server test` 1131 例全绿（0 Failures / 0 Errors），BUILD SUCCESS，
      44.230s；`mvn -pl scene-server checkstyle:check` EXIT=0；`git diff --check` 通过；
      `openspec validate --changes` 12 passed / 0 failed；
      7 个 Java 改动文件实测纯 CRLF（CR=LF）、5 个 md 产物纯 LF，行尾保持；
      全库 `SkillType.fromCode(` / `goodsType.isEquipment(` / `goodsType.isConsumable(` /
      `.isCrowdControl(` / `.getByTypeId(` / `.isDamageSkill(` / `.isHealSkill(` /
      `.isMaterial(` 零残留，3 个 service 生产调用点 4 处 + 门禁语义断言 8 处。

## 2. 子批 C2：4 个小 DTO（本轮实施）

- [x] 2.1 `EnterBattleResult`/`MoveDirResult`/`NavMapSnapshot`/`InventoryItem` Lombok 化；
      `isSuccess` 迁就近 service，`isEmpty`/`clone`/`toString` 与带 `Math.max` 的
      `setQuantity`/`setLevel` 按零调用死代码直接删除（不迁 service）；
      `quantity`/`level` 用 `@Setter(AccessLevel.NONE)` 避免 Lombok 纯赋值破坏下限约束。
      证据：逐方法接收者甄别——`InventoryItem` 全库仅自身 + 门禁 FQN 清单出现，
      零生产零测试引用；`NavMapSnapshot.get/size` 粗估 1029/510 命中几乎全是别的
      Map/List，真实调用仅 `NavMapManager:46,57` 2 处；`EnterBattleResult.isSuccess`
      真实调用 3 处（`AskEnterBattleMessageHandler:32`、`EnterBattleTest:62,83`）、
      `MoveDirResult.isSuccess` 2 处（`BattleMovementAppService:65`、
      `AskMoveDirMessageHandler:35`）；`AStarPathResult.isSuccess`、Netty future 的
      `isSuccess()` 等属别的类，SHALL NOT 改动。
      新建 3 个就近静态 service（`EnterBattleResultService` / `MoveDirResultService` /
      `NavMapSnapshotService`，均 `implements InBattleService`）；改 5 处生产/测试调用点；
      门禁销 4 FQN（17→13）、Javadoc 计数（17→13）、新增
      `batchC2DtosShallBeCleanAndUnregistered` 语义锁定测试（4 类零手写方法、未登记、
      3 个 service 语义断言 6 条）。
- [x] 2.2 门禁销 4 FQN（17→13）+ 语义锁定测试 + 全模块回归 + **单独本地 commit（不 push）**。
      证据：`mvn spotless:apply` EXIT=0（3 个新 service 由 LF 转 CRLF）；
      `mvn -pl scene-server test-compile` EXIT=0；`mvn -pl scene-server test`
      1132 例全绿（0 Failures / 0 Errors），BUILD SUCCESS，58.379s；
      `mvn -pl scene-server checkstyle:check` EXIT=0；`git diff --check` 通过；
      `openspec validate --changes` 12 passed / 0 failed；
      7 个 Java 改动文件实测纯 CRLF（CR=LF），行尾保持；
      全库 `result.isSuccess()` 仅剩 `AStarPathResult`（`NavigationService:85`、
      `BattleUnitMovementService:871`）属别的类，`snapshot.get(` / `snapshot.size()` 零残留，
      3 个 service 生产调用点 5 处 + 门禁语义断言 6 条。

## 3. 子批 C4：4 个中型 DTO/配置（后续轮次）

- [ ] 3.1 `DamageResult`/`GoodsConfig`/`PassiveEffectConfig`/`PassiveSkillConfig` Lombok 化；
      `getTotalBonus`/`clampPermille`/`getRarityLevel`/`toString` 等派生计算迁就近 service 或删。
- [ ] 3.2 门禁销 4 FQN（13→9）+ 语义锁定测试 + 定向回归 + **单独本地 commit**。

## 4. 子批 C5：2 个协议/用户态类（后续轮次）

- [ ] 4.1 `BattleInfo`/`BattleUserInfo` 的 `fromProto`/`toProto`/`fromCode`/`toRobotAiType`/
      `canUseHero` 等迁就近 service，协议字段编号与默认值 SHALL 不变。
- [ ] 4.2 门禁销 2 FQN（9→7）+ 语义锁定测试 + 定向回归（含协议测试）+ **单独本地 commit**。

## 5. 子批 C3：3 个值对象原语（后续轮次）

- [ ] 5.1 `Position`/`Vector3`/`AttributeValue` 的 `add`/`subtract`/`dot`/`cross`/`normalized`/
      `distance`/`directionTo`/`isWithinRange`/`getFinalValue` 等迁就近 service；逐接收者甄别
      全库散布调用点（769/1739/195）。
- [ ] 5.2 门禁销 3 FQN（7→4）+ 语义锁定测试 + 定向回归 + **单独本地 commit**。

## 6. 全量验证、归档（C1~C5 全部完成后）

- [ ] 6.1 真红验证：把一个已迁出的查找/谓词方法写回某销项类，
      `pojoClassesHoldNoHandwrittenMethods` 与语义锁定测试 SHALL FAIL；恢复后全绿。
- [ ] 6.2 全量 `mvn test` + `mvn clean install -DskipTests` + `python scripts/ci/check_all.py`
      6 步 EXIT=0；`git diff --check`；全库编码 0 违规；既有文件行尾保持。
- [ ] 6.3 勾齐 tasks、补证据；`openspec validate --changes` 通过；
      本轮纯 Java 重构、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节工程化例外
      不派 doc-syncer，归档说明里注明。
- [ ] 6.4 归档 change（`mv` 到 `openspec/changes/archive/<日期>-lombok-pojo-batch-c-mixed/`）；
      同步 2 个主 spec；总索引进度 21→4；最终本地 commit（不 push），报告五批汇总与 hash。

## 7. 后续待办（本轮不实施）

- D 档继承体系 4 类（`GameObject` 42 / `GameUnit` 229 / `Hero` 44 / `NPC` 25 方法，
  `GameObject implements Serializable`）**另开 change**，内部按父类→子类再拆子批。
- `BattleMessageContext`/`BattlePlayer` 构造器时间源（既存缺口）单独 change 参数化。

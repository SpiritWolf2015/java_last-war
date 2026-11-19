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

## 3. 子批 C4（拆 C4a / C4b 两小批）

### 3.A 子批 C4a：DamageResult + GoodsConfig（本轮实施）

- [x] 3.A.1 `DamageResult`/`GoodsConfig` Lombok 化；`toString` 与 4 个兼容别名方法迁
      `DamageResultService`，`setAttacker`/`setTarget` 联动 setter 零调用，用
      `@Setter(AccessLevel.NONE)` 禁用以免生成语义不同的纯 setter；
      `isConsumable`/`isEquipment` 委托已有 `GoodsTypeService`（改 `GoodsUseSystem` 3 处），
      `getRarityLevel`/`getTotalBonus`/`toString` 零调用直接删。
      证据：实测 C4 四类共 127 手写方法，两个 Passive*Config 有大量带不变量约束的
      setter（`clampPermille`/`Math.max`/null 兜底/`unmodifiableList`/adder 懒初始化），
      调用点约 150 处、20+ 文件，用户裁定拆 C4a/C4b，本轮只做 C4a；
      `design.md` 决策 8、`tasks.md` 3.B、`proposal.md` 拆分说明同步。
      `DamageResult` 加 `@Getter`/`@Setter`（`attacker`/`target` 字段
      `@Setter(AccessLevel.NONE)`）、4 个构造器（含既存时间源缺口）保留，删 39 个手写方法；
      `toString`（`DamageResultTest.testDamageResultSerialization` 断言依赖）与
      `getAttackerId`/`getDefenderId`/`getTimestamp`/`setTimestamp` 迁新建
      `DamageResultService`（5 个静态方法），改 `DamageResultTest` 10 处调用点。
      `GoodsConfig` 加 `@Getter`、删 24 个手写方法；`isConsumable`/`isEquipment`
      改调已有 `GoodsTypeService`（`GoodsUseSystem` 3 处），
      `getRarityLevel`/`getTotalBonus`/`toString` 零调用直接删。
      逐接收者甄别：`setTarget` 命中是 `GameUnit.unit.setTarget(null)`、
      `getTarget()` 是 selection/buff、`.toString()` 73 命中几乎全是别的类
      （`sb.toString()` / `Path.toString()`），均 SHALL NOT 改动；
      `getRarityLevel`/`getTotalBonus` 全库零调用。
      门禁销 2 FQN（13→11）、Javadoc 计数（13→11）、新增
      `batchC4aDtosShallBeCleanAndUnregistered` 语义锁定测试（2 类零手写方法、未登记、
      `DamageResultService` + `GoodsTypeService` 语义断言 8 条）。
- [x] 3.A.2 门禁销 2 FQN（13→11）+ 语义锁定测试 + 全模块回归 + **单独本地 commit（不 push）**。
      证据：`mvn spotless:apply` EXIT=0（新 service 由 LF 转 CRLF）；
      `mvn -pl scene-server test-compile` EXIT=0（Lombok 生成的 `isCritical()` /
      `setCritical(boolean)` 等签名与全库调用点匹配）；
      `mvn -pl scene-server test` 1133 例全绿（0 Failures / 0 Errors），BUILD SUCCESS，
      49.074s；`mvn -pl scene-server checkstyle:check` EXIT=0；`git diff --check` 通过；
      `openspec validate --changes` 12 passed / 0 failed；
      6 个 Java 改动文件实测纯 CRLF（CR=LF）、3 个 md 产物纯 LF，行尾保持；
      全库 `config.isConsumable(` / `config.isEquipment(` / `.getAttackerId(` /
      `.getDefenderId(` / `.getTimestamp(` / `.setTimestamp(` / `getRarityLevel(` /
      `getTotalBonus(` 零残留，`DamageResultService` 调用点 16 处
      （`DamageResultTest` 10 + 门禁语义断言 6）。

### 3.B 子批 C4b：PassiveEffectConfig + PassiveSkillConfig（本轮实施）

- [x] 3.B.1 两个配置类 Lombok 化；带不变量约束的 8 + 14 个 setter / adder / 防御性
      getter 迁就近 service，逐接收者甄别 `setTargetType` 等与 `SkillConfig` 同名的调用，
      SHALL NOT 误改。
      证据：逐方法接收者实证——`PassiveEffectConfig` 8 个约束 setter 共 35 处真实调用；
      `PassiveSkillConfig` 15 个逻辑方法共约 83 处 TARGET 调用；`setTargetType` 48 命中
      中仅 12 处是 `PassiveSkillConfig`（其余 36 处是 `EffectConfig`/`SkillConfig`），
      `setConsumeCp`/`setEndNextEffectIds`/`setStartNextEffectIds` 亦有同名干扰。
      两类加 `@Getter`/`@Setter`、分别删 22 / 41 个手写方法，保留 enum 与构造器；
      新建 `passive/effect/PassiveEffectConfigService`（8 个约束 setter + `clampPermille`）
      与 `passive/PassiveSkillConfigService`（13 个约束方法 + 2 个只读视图 getter），
      承载千分比截断、`Math.max` 下限、null 兜底、`unmodifiableList` 与 adder 过滤。
      按接收者类型批量替换 13 文件 / 115 处调用点并自动补 import；改后核对
      「leaked TARGET 直接调用 = 0」，剩余 50 处直接调用经显式类型核实全部是
      `EffectConfig`/`SkillConfig` 的 `cfg`，SHALL NOT 改动。
      门禁销 2 FQN（11→9）、Javadoc 计数（11→9）、新增
      `batchC4bConfigsShallBeCleanAndUnregistered` 语义锁定测试（2 类零手写方法、
      未登记、两个 service 的不变量语义断言 11 条）。
- [x] 3.B.2 门禁销 2 FQN（11→9）+ 语义锁定测试 + 全模块回归 + **单独本地 commit（不 push）**。
      证据：`mvn spotless:apply` EXIT=0（2 个新 service 由 LF 转 CRLF、import 重排）；
      `mvn -pl scene-server test-compile` EXIT=0；`mvn -pl scene-server test`
      1134 例全绿（0 Failures / 0 Errors），BUILD SUCCESS（含
      `PassiveEffectValueTruncationTest` 等约束语义测试），折行修复后重跑仍 1134 全绿；
      `checkstyle:check` 首轮报 `PassiveSkillConfigManager.java:65` 行宽 141>120
      （批量替换使日志行变长），按 `, ` 折行后 EXIT=0；`git diff --check` 通过；
      `openspec validate --changes` 12 passed / 0 failed；
      18 个 Java 改动文件实测全部纯 CRLF（CR=LF，非纯 CRLF 数 0），行尾保持。

## 4. 子批 C5：2 个协议/用户态类（本轮实施）

- [x] 4.1 `BattleInfo`/`BattleUserInfo` 全部迁就近 service，协议字段编号与默认值 SHALL 不变。
      证据：两类共 109 手写方法、真实调用点约 200 处；new 3 个就近静态 service
      （`BattleInfoService` 12 个方法、`BattleTypeService` 4 个协议/AI 映射方法、
      `BattleUserInfoService` 13 个非标准访问器与 null 兜底方法，均 `implements InBattleService`）。
      实测推翻决策 9 的两处死代码判定：`getBattleUsers()` 有 55 处 `battle.getBattleUsers()`
      真实调用（收敛为 Lombok `getPlayerInfos()`）、`getUserBattleInfo(long)` 有 2 处
      `battleInfo::getUserBattleInfo` 方法引用（迁 service 后改 lambda），详见 design 订正。
      真正零调用直接删：`getAllBattleInfos`/`isCancelled`/`setTeam1Players`/`setTeam2Players`/
      `canUseHero`。两个 pojo 加 `@Getter/@Setter`（enum `BattleType` 加 `@Getter` 生成
      `getCode()`），删全部手写方法，保留字段/构造器/enum；纯 CRLF 保持。
      按接收者类型批量替换 244 处调用点并自动补 import（排除 central/balance 同名
      `BattleRoom.setStatus` 等别的类），2 处链式接收者漏网由 `test-compile` 兜底补改，
      1 处 `@DisplayName` 文字同步。
- [x] 4.2 门禁销 2 FQN（9→7）+ Javadoc 计数（9→7）+ 新增
      `batchC5DtosShallBeCleanAndUnregistered` 语义锁定测试（2 类零手写方法、未登记、
      3 个 service 的协议映射 / 状态别名 / null 兜底断言）+ 全模块回归 + **单独本地 commit（不 push）**。
      证据：`mvn spotless:apply` EXIT=0（3 个新 service 由 LF 转 CRLF、import 重排）；
      `mvn -pl scene-server test-compile` 首轮暴露 3 处链式漏网，逐处补改后 EXIT=0；
      `mvn -pl scene-server test` 1135 例全绿（0 Failures / 0 Errors），BUILD SUCCESS
      （较 C4b 的 1134 正好 +1 个 C5 语义锁定测试）；`mvn -pl scene-server checkstyle:check`
      EXIT=0；`git diff --check` 通过；`openspec validate --changes` 通过；
      42 个 Java 改动文件实测全部纯 CRLF（非纯 CRLF 数 0），md 产物 LF；
      全库 `getBattleUsers(` / `getIsAI(` / `setIsObserver(` / `BattleInfo.BattleType.fromProto(`
      等旧方法直接调用零残留，3 个 service 语义断言由门禁测试锁定。

## 5. 子批 C3：3 个值对象原语（本轮实施）

- [x] 5.1 3 个 pojo `@Data` 化、原语/派生计算迁就近 service、调用点改造完成。
      证据：逐接收者实测——`add`(574)/`set`(92)/`equals`(73)/`length`(46)/`toString`(44)
      绝大多数是 List/AtomicBoolean/String/Path 等别的类，真实目标类调用约 100 处。
      `PositionService`(2 方法)/`Vector3Service`(12 方法)/`AttributeValueService`(4 方法)
      均 `implements InBattleService`；`Vector3.toString` 因 `Vector3Test` 断言
      `x=3.00` 格式迁 `toDebugString`，其余 toString / clone / set / isWithinRange /
      getFinalValueAsInt 等零调用死代码直接删；Object 方法由 Lombok 接管。
      调用点按编译错误清单 (文件,行,方法) 精确替换并自动补 import，4 处链式接收者
      误吞按原始语义订正；详见 design 决策 10。
- [x] 5.2 门禁销 3 FQN（7→4）+ Javadoc 计数（7→4）+ 新增
      `batchC3ValueObjectsShallBeCleanAndUnregistered` 语义锁定测试 + 全模块回归 +
      **单独本地 commit（不 push）**。
      证据：`mvn -q spotless:apply` EXIT=0（3 个新 service 由 LF 转 CRLF、import 重排）；
      `mvn -pl scene-server compile` 首轮 36 处 main 错误、`test-compile` 66 处 test 错误
      （含 javac 100 上限截断），2 轮迭代 + 4 处手工订正后 EXIT=0；
      `mvn -pl scene-server test` 1136 例全绿（0 Failures / 0 Errors），BUILD SUCCESS
      （较 C5 的 1135 正好 +1 个 C3 语义锁定测试）；`mvn -pl scene-server checkstyle:check`
      首轮报 `MoveManagerTest:116,118` 行宽 131/132，按 `/` 折行后 EXIT=0；
      `git diff --check` 通过；`openspec validate --changes` 通过；旧方法零残留
      （`Document.normalize()` / `Path.normalize()` 属别的类，SHALL NOT 改动）；
      14 个 Java 改动文件实测全部纯 CRLF，md 产物 LF。

## 6. 全量验证、归档（C1~C5 全部完成后）

- [x] 6.1 真红验证：把一个已迁出的查找/谓词方法写回某销项类，
      `pojoClassesHoldNoHandwrittenMethods` 与语义锁定测试 SHALL FAIL；恢复后全绿。
      证据：给 `Position` 临时写回 `public double distance(Position)`，跑
      `mvn -pl scene-server -Dtest=BattleLayerContractTest test` 得 28 例 2 Failures
      （`pojoClassesHoldNoHandwrittenMethods` 与
      `batchC3ValueObjectsShallBeCleanAndUnregistered` 失败），BUILD FAILURE；
      恢复后重跑 28 例 0 Failures，BUILD SUCCESS。
- [x] 6.2 全量 `mvn test` + `mvn clean install -DskipTests` + `python scripts/ci/check_all.py`
      6 步 EXIT=0；`git diff --check`；全库编码 0 违规；既有文件行尾保持。
      证据：全量 `mvn test` 9 模块 Reactor BUILD SUCCESS，296 个 surefire 汇总块、
      0 Failures / 0 Errors；`mvn -q clean install -DskipTests` EXIT=0；
      `python scripts/ci/check_all.py` 6 步 ALL CHECKS PASSED
      （encoding 2345 文件 0 违规 / language 1070 文件 0 违规 /
      battle-no-lock 416 文件 allowlist 22 used 22 0 违规 / spotless:check /
      checkstyle:check / `*ContractTest` 门禁）；`git diff --check` 通过；
      全库编码 0 违规；改动 Java 文件全部纯 CRLF、md 产物 LF，行尾保持。
- [x] 6.3 勾齐 tasks、补证据；`openspec validate --changes` 通过；
      本轮纯 Java 重构、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节工程化例外
      不派 doc-syncer，归档说明里注明。
      证据：归档前 `openspec validate --changes` 12 passed / 0 failed，EXIT=0
      （含 11 个其它活动 change）；仅改动 Java 源码、门禁测试、openspec 产物与
      `docs/cppToJava/servers/00` 的工程进度待办段（纯工程化进度，非 C++ 语义结论），
      未触碰任何 C++ 语义知识库文档，故不派 doc-syncer。
- [x] 6.4 归档 change（`mv` 到 `openspec/changes/archive/2026-11-19-lombok-pojo-batch-c-mixed/`）；
      同步 2 个主 spec；总索引进度 21→4；最终本地 commit（不 push），报告五批汇总与 hash。
      证据：change 移入 `openspec/changes/archive/2026-11-19-lombok-pojo-batch-c-mixed/`；
      主 spec `battle-pojo-anemia` 追加 ADDED requirement「值对象值语义、派生计算与
      协议转换逻辑 SHALL 迁入就近 service 并销项」与 4 个 Scenario；
      主 spec `battle-pojo-primitive-exceptions` 合并 MODIFIED Requirement 1
      （新增值对象原语段与「值对象原语不登记例外」Scenario）；
      `docs/cppToJava/servers/00` 待办段 21→4、C 档 17 类登记为已完成；
      归档后 `openspec validate --changes` 11 passed / 0 failed；最终本地 commit（不 push）。

## 7. 后续待办（本轮不实施）

- D 档继承体系 4 类（`GameObject` 42 / `GameUnit` 229 / `Hero` 44 / `NPC` 25 方法，
  `GameObject implements Serializable`）**另开 change**，内部按父类→子类再拆子批。
- `BattleMessageContext`/`BattlePlayer` 构造器时间源（既存缺口）单独 change 参数化。

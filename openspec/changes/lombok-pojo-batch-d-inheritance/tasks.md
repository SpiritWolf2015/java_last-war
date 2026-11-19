## 0. 建 change 产物

- [x] 0.1 `proposal.md` / `design.md` / `tasks.md` + 1 个 spec delta
      （`battle-pojo-anemia` ADDED）。
- [x] 0.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0（含本 change 与 11 个其它活动 change）；
      4 个 md 产物实测纯 LF。

## 1. 子批 D1：GameObject（本轮实施）

- [x] 1.1 `GameObject` 加 `@Getter`/`@Setter`、删全部 42 个手写方法（34 纯访问器 +
      8 派生）；8 个派生迁就近 `GameObjectService`（`getPosition`/`setPosition`/
      `getDirection`/`setDirection`/`getDistance`/`getDebugString`/`isAlive`/
      `toDebugString`）；`toString` 因 `GameObjectTest` 断言格式串迁 service。
      保留 18 字段、`serialVersionUID`、`Serializable`、构造器（含既存时间/随机源缺口）；
      字段行尾注释收敛为 Javadoc。详见 design 决策 8。
      证据：实测 `GameUnit`/`Hero`/`NPC` 仅 override `isAlive`/`toString`，其余 6 个派生
      方法继承自父类，删父类后子类调用点约 230 处由编译清单驱动 4 轮迭代收敛；
      3 处隐式 this 调用（`GameUnit.getPosition()` ×2 / `getDistance()` ×1）手工改 `this`；
      2 处 Mockito `verify(...).setPosition(...)` 改 `setPosX(anyDouble())`。
- [x] 1.2 按编译错误清单精确替换调用点，排除其它类同名方法；Object 方法调用点单独实测；
      门禁销 1 FQN（4→3）、Javadoc 计数（4→3）、新增
      `batchD1GameObjectShallBeCleanAndUnregistered` 语义锁定测试。
      证据：77 处 `when(GameObjectService.getPosition/getDirection(...))` stub 因静态
      service 无法 Mockito stub，全部改造成底层 Lombok getter stub（多值 thenReturn
      拆为逐次取值）；`GameObjectTest` 的 toString 断言改调 `toDebugString`、
      `TestGameObject.onHeartBeat` 隐式 `isAlive()` 改调 service；
      `MoveManagerTest.testMoveToInvalidTargetUnit` 因 null stub 语义消失诚实适配断言。
      语义锁定测试覆盖位置/方向派生、距离、展示串与 `isAlive` 活跃判定。
- [x] 1.3 全模块回归 + checkstyle / spotless / diff / 行尾 / 残留核查 +
      **单独本地 commit（不 push）**。
      证据：`mvn -pl scene-server clean test-compile` EXIT=0（首轮增量编译缓存曾造成
      假通过，改 `clean` 强制重编译）；`mvn -pl scene-server test` 1137 例全绿
      （0 Failures / 0 Errors，较 C3 的 1136 正好 +1 个 D1 语义锁定测试），BUILD SUCCESS；
      `mvn -pl scene-server checkstyle:check` 首轮报 5 处行宽 123~134，按 `, ` / `:`
      折行后 EXIT=0；`mvn -q spotless:apply` EXIT=0；`git diff --check` 通过；
      `openspec validate --changes` 12 passed / 0 failed；52 个 Java 改动文件实测
      全部纯 CRLF、md 产物 LF；`when(GameObjectService.` 零残留，53 处同名命中经甄别
      均为别的类方法（GameUnit.isAlive / BattleUserInfo.getPosition / Thread.isAlive）。

## 2. 子批 D2：GameUnit（后续轮次，内部再拆方法组）

- [ ] 2.1 实测 229 方法按方法组（纯访问器 / 派生 getter / 联动 setter / 14 逻辑与 7 notify）
      拆小批并定范围。
- [ ] 2.2 逐小批 Lombok 化、逻辑迁就近 service、同步改造 `D1_ALLOWED_METHODS` 判据与
      相关门禁测试，每小批单独 commit。

## 3. 子批 D3：Hero（后续轮次）

- [ ] 3.1 已有 `@Data` 的 44 手写方法甄别，派生数组访问与 2 逻辑迁 service，销项 + 单独 commit。

## 4. 子批 D4：NPC（后续轮次）

- [ ] 4.1 5 个派生 getter 迁 service，销项 + 单独 commit。

## 5. 全量验证、归档（D1~D4 全部完成后）

- [ ] 5.1 真红验证、全量 `mvn test` + `mvn clean install -DskipTests` +
      `python scripts/ci/check_all.py` 6 步 EXIT=0；`git diff --check`；编码与行尾核查。
- [ ] 5.2 勾齐 tasks、补证据；`openspec validate --changes` 通过；纯 Java 重构、
      无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节工程化例外不派 doc-syncer。
- [ ] 5.3 归档 change（`mv` 到 `openspec/changes/archive/<日期>-lombok-pojo-batch-d-inheritance/`）；
      同步主 spec；总索引进度 4→0；最终本地 commit（不 push）。

## 6. 后续待办（本轮不实施）

- GameObject 构造器 `UUID.randomUUID()` / `System.currentTimeMillis()` 时间/随机源参数化，
  与 `BattleMessageContext` / `BattlePlayer` 构造器时间源既存缺口同批，另开 change。
- `D1_ALLOWED_METHODS` 与相关判据测试随 D2 GameUnit 销项改造（见决策 6）。

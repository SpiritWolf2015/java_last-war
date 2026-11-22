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

## 2. 子批 D2：GameUnit（两阶段，D2a 进行中）

- [x] 2.1 D2a-1 首个 commit：8 项判据登记项迁 `GameUnitService` + 判据改造 + 语义锁定。
      证据：全库实测 229 方法构成（175 纯访问器 / 54 非纯 / 13 OTHER / 6 宿主）与
      两个技术约束（private 字段、约束 setter 静默丢语义）、`*Access` 601 处 + 30 stub、
      `getAttribute` 混入 XML `Element.getAttribute`，详见 design 决策 9。
      实施：新建 `GameUnitService`（8 个静态无状态方法）；`GameUnit.java` 删 7 notify +
      `normalizePermille`，`setLifeSteal` / `setSpellVamp` 改调 service；24 处调用点
      （`BattleUnitCombatService` 10 / `BattleUnitMovementService` 14）按接收者精确替换，
      `s.notifyBlastHurt` / `session.notifySkillModelStartForceMoveStop` / 历史注释甄别不改；
      判据 `D1_ALLOWED_METHODS` 清空、`d1AllowedMethodsAreDeclaredAndNonRedundant` 与
      `gameUnitEventNotificationsShallBeRegistered` 改造，新增
      `batchD2aNotifyAndPermilleShallBeInService`；FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1138 例全绿（0 Failures / 0 Errors，
      较 D1 的 1137 正好 +1）；`spotless:apply` 修正 import 顺序；`git diff --check` 通过；
      5 个 Java 改动文件实测纯 CRLF、无 BOM；`openspec validate --changes` 通过。
- [x] 2.2 D2a-2-A 本批：A 组 22 个纯 clamp setter 迁 `GameUnitService` + 语义锁定。
      证据：93 个 setter 逐方法实测分六类（A22 / B1 15 / B2 7 / C5 / D4 / 裸赋值 40），
      用户裁定 A 组优先，详见 design 决策 10。实施：22 个 clamp 表达式逐字提取生成
      self-contained service 方法（18 int + 4 long）；107 处调用点 / 19 文件按接收者替换，
      5 处 verify 天然保留、1 处 protobuf `CurCP.Builder.setTeamCp` 甄别不改；
      service 首参 `GameUnit` 类型使误改非 GameUnit 接收者必编译报错（自动兜底）；
      残留核查 A 组非 service 命中为 0；11 处行宽按 `, ` 折行 + spotless 去行尾空格；
      新增 `batchD2a2ClampSettersShallBeInService`；FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1139 例全绿（0 Failures / 0 Errors，
      较 D2a-1 的 1138 正好 +1）；`spotless:apply` 修 import 与行尾空格；
      `git diff --check` 通过；改动 Java 文件纯 CRLF、md 产物纯 LF；
      `openspec validate --changes` 通过。
- [x] 2.3 D2a-2-B 本轮：17 个 setter（B1 15 self-contained + B2a 2 委托）迁
      `GameUnitService` + 语义锁定。证据：B 组 22 方法逐方法实测分 3 子组，用户裁定
      「按形态拆·本轮 17 个」；形态订正（B2a 2 个无裸 setter、实为委托）见 design 决策 11。
      实施：`GameUnitService` 追加 17 方法（B1 写 movement public 字段、B2a 薄转发 POJO
      联动方法）；86 处粗估调用点精确甄别为替换 60 / 保留 26（21 处非 GameUnit 同名方法
      含 `session`×15，5 处 protobuf builder / verify 链式）；`BattleService:996` 的
      `u`（`BattleUserInfo`）误改由编译兜底拦下并回退；`BattleGoodsRuleService:434`
      跨行调用手工替换并折行；残留核查非 service 命中为 0；新增
      `batchD2a2bMovementAndLinkedSettersShallBeInService`；FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1140 例全绿（0 Failures / 0 Errors，
      较 D2a-2-A 的 1139 正好 +1）；`spotless:apply` 修 import 与行尾空格；
      `git diff --check` 通过；改动 Java 文件纯 CRLF、md 产物纯 LF；
      `openspec validate --changes` 通过。
- [x] 2.3b D2a-2-C 本轮：B2b 5 个 CC 状态 setter 薄转发迁 `GameUnitService`。
      证据：5 方法逐方法实测（body 双字段写、38 处调用点接收者全 GameUnit、零 stub /
      链式 / 死代码 / 内部自调用），用户裁定「迁 5 个 + 定死改造清单」，详见 design 决策 12。
      实施：`GameUnitService` 追加 5 个薄转发方法；38 处调用点 / 4 文件按接收者精确替换、
      零保留零残留；新增 `batchD2a2cDelegatedCcSettersShallBeInService`；
      FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1141 例全绿（0 Failures / 0 Errors，
      较上批 1140 正好 +1）；`spotless:apply` 修 import；`git diff --check` 通过；
      改动 Java 文件纯 CRLF、md 产物纯 LF；`openspec validate --changes` 通过。
- [x] 2.3c **D2b 对 7 个委托方法（B2a 2 + B2b 5）的二次改造**（本轮只登记、不实施）：
      ① 先删 POJO 这 7 个手写方法 ② 再加 `@Getter/@Setter` 生成 12 个字段的裸 setter
      ③ service 7 个方法由薄转发改为分别写两个裸 setter / 复刻 clamp 与万分比联动
      ④ 语义锁定测试改为断言裸 setter 写入与 clamp 边界 ⑤ 销 FQN 3→2。
      逐方法目标形态与 Lombok 顺序前提见 design 决策 12；单独 commit。
      归档前 SHALL 逐项核验，SHALL NOT 静默遗漏。
- [x] 2.4 D2a-3-A 本轮：13 个方法（2 纯函数工具 self-contained + 11 薄转发）迁
      `GameUnitService` + 3 个死方法删除。证据：GameUnit 221 个手写方法逐方法实测，
      D2a-3 候选约 37 个（订正 tasks 2.4 原「15 个」粗估）；`sanitizeOffset` /
      `applyPositionOffset` 非死代码（内部不带点直接调用 3 / 2 处）、4 个工具宿主
      setter 误判订正、`toString` 零格式断言，详见 design 决策 13。
      实施：service 追加 13 方法（2 纯函数工具逐字保留 + 11 薄转发）；POJO 删 5 方法、
      4 处工具调用改指 service；51 处调用点甄别为替换 39 / 保留 12（4 when stub、
      1 doNothing、3 Netty ChannelFuture.addListener、5 非 GameUnit 接收者编译兜底回退）；
      修复无参方法多余逗号 3 处；**跨模块误改**（central-server/AchievementManagerTest、
      common/NetUtils 的 addListener + 非法 import）由全库 spotless:check 发现并精确
      回退、与 HEAD 无差异（详见 design 决策 13）；新增
      `batchD2a3ToolsAndLogicShallBeInService`；FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1142 例全绿（0 Failures / 0 Errors，
      较上批 1141 正好 +1）；`spotless:apply`；`git diff --check` 通过；
      改动 Java 文件纯 CRLF、md 产物纯 LF；`openspec validate --changes` 通过。
- [x] 2.4b 本轮（movement getter 批）：10 个 movement 派生 getter 薄转发迁
      `GameUnitService`（`getSpeed` / `isUnderControl` / `isMoving` / `getMoveSpeed` /
      `getMoveMode` / `isForceMoveImpact` / `getForceMoveEffectId` / `getMoveHolder` /
      `isForceMoveAppliedControl` / `getNavMap`，方法体均 `return movement.<field>`，
      字段在 `UnitMovementState`、非 GameUnit 自身字段）。任务 2.4b 实测订正派生
      getter 为 21 个（原粗估 23）、3 个 `*Access` 属 2.5。149 处粗估调用点逐接收者
      甄别为替换 96（43 文件）/ 保留 22 处 stub 与非 GameUnit 接收者；`BattleService`
      3 处 `BattleUserInfo u.getSpeed()` 误改由编译兜底回退为 `u.getSpeed()`（保留
      上一批 `GameUnitService.setSpeed(heroUnit, ...)`）；残留核查 10 方法非预期调用为 0；
      新增 `batchD2a4bMovementGettersShallBeInService`；FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1143 例全绿（较上批 1142 正好 +1）；
      `python scripts/ci/check_all.py` 6 步 EXIT=0；`openspec validate --changes` 通过；
      `git diff --check`、Java 纯 CRLF / md 纯 LF / UTF-8 无 BOM 终检；单独本地
      commit（不 push）。详见 design 决策 14。
- [x] 2.4b-2 本轮（A 组 8 个逻辑型派生 getter）：`getCollisionRadius` /
      `getSummonRestLifeTimeMs(long)` / `isInSkillSyncState` / `getAttribute(AttributeType)` /
      `getLifeStealPermilleInt` / `getSpellVampPermilleInt` / `isInvisibleForSight` /
      `getDirectionAngle` 薄转发迁 `GameUnitService`（含 2 个带参方法、方法体含真实
      计算逻辑、字段均在 GameUnit 自身）。`GameUnitService` 现有 75 方法无重名。
      按「方法 + 接收者白名单 + 排除 stub 行 + 仅 scene-server」替换 49 处、保留
      10 处值 stub 与 37 处 `getAttribute` 同名方法（含 2 处 central-server 零改动）；
      残留核查 SERVICE 49 / STUB 10 / OTHER 37 零漏改；回退脚本误改的 5 处
      `GameUnitService` 自身薄转发递归；补 10 处跨包 import、spotless 删 7 处同包
      冗余 import；9 处 LineLength 超宽折行；新增
      `batchD2a4cLogicalGettersShallBeInService`；FQN 保持 3、change 保持活动。
      验证：`mvn -pl scene-server clean test` 1144 例全绿（较上批 1143 正好 +1）；
      `python scripts/ci/check_all.py` 6 步 EXIT=0；`openspec validate --changes` 通过；
      `git diff --check`、Java 纯 CRLF / md 纯 LF / UTF-8 无 BOM 终检；单独本地
      commit（不 push）。详见 design 决策 15。
- [x] 2.4b-3 本轮（B 组 3 个坐标 getter）：`getX` / `getY` / `getZ` 薄转发迁
      `GameUnitService`，service 加 3 个 `return unit.getXxx()`。任务 2.4b-3 实测订正：
      全库 646 处粗估 / 448 唯一行，GameUnit 真实调用点 **42 处 / 34 唯一行**
      （`AIController.java` 38 + `AIControllerNpcStrategyTest.java` 4；原粗估 32）。
      三方法体 `(float) getPosX()`，`getPosX` 为 `GameObject` 的 `@Getter` 从
      `private double posX` 生成；`GameUnitService` 83 方法无重名、零值 stub、
      GameUnit 内部自调用 0。按「文件 + 行号 + 行内允许替换的接收者」逐处替换
      42 处（同名 `target` 跨作用域：`AIController:511` / `RobotMoveByPathAction:66` /
      `MoveManager:121-122` 为 `Position` 保留，`:1048-1050` / `:1106-1107` 为
      `GameUnit` 替换；`:503` 同行只改 `owner` 保留 `currentPoint`）；补 1 处
      import（spotless 排序）；6 处 LineLength 超宽折行；新增
      `batchD2a4dCoordinateGettersShallBeInService`；残留核查
      `GameUnitService.getX/Y/Z` 45 处（42 生产 + 3 语义锁定）/ 零漏改 / 保留项原样。
      FQN 保持 3、change 保持活动。验证：`mvn -pl scene-server clean test` 1145 例
      全绿（较上批 1144 正好 +1）；`python scripts/ci/check_all.py` 6 步 EXIT=0；
      `openspec validate --changes` 通过；`git diff --check`、Java 纯 CRLF / md 纯 LF /
      UTF-8 无 BOM 终检；单独本地 commit（不 push）。详见 design 决策 16。
- [x] 2.4b-4 后续：D2b 对 **54 个**方法（42→54，含 2.6a 的 12 个非标准方法）先删
      POJO 手写方法再加 `@Getter/@Setter`，service 改 self-contained：3 个坐标
      getter 因 Lombok 生成的是父类 `getPosX()`、不是 `getX()`，须改为
      `(float) unit.getPosX()`；8 个逻辑型 getter 因 Lombok 生成不同名裸 getter、
      2 个带参需透传参数，须改调裸 getter 并保留 NaN 兜底 / switch / 时间计算；
      10 个 movement getter 读 `unit.getMovement().<field>`；7 个委托方法按
      决策 12 改；3 个 *Access getter 复刻 `getSession()` 兜底 + `new XxxService()`；
      逐方法目标形态见 design 决策 12 / 13 / 14 / 15 / 16 / 17 / 18 / 19；实施归入 2.6b；归档前
      SHALL 逐项核验，SHALL NOT 静默遗漏。单独 commit。
- [x] 2.5a 本轮（M+B）：`getMovementAccess` / `getBehaviorAccess` 薄转发迁
      `GameUnitService`（返回接口、方法体含 `getSession()` 兜底 + `new XxxService()`
      真实逻辑）。任务 2.5 实测：3 个 *Access 共 601 处调用、32 处值 stub、
      全在 scene-server、接收者全 GameUnit 系、`GameUnitService` 86 方法无重名；
      32 处 stub 使 self-contained 不可行，用户裁定「先做 2 个小的」。按「方法名 +
      排除 stub 行 + 仅 scene-server + 排除 service 自身」替换 152 处（103 + 49）
      / 43 文件、保留 31 处 stub；残留核查 SERVICE 152 / STUB 31 / OTHER 0 零漏改
      （含语义锁定后 SERVICE 154）；补 25 文件 import（spotless 排序删同包冗余）；
      9 处链式 LineLength 超宽折行（另 9 处长字符串 / @DisplayName 按 checkstyle
      豁免不折行）；新增 `batchD2a5aAccessGettersShallBeInService`；FQN 保持 3、
      change 保持活动。验证：`mvn -pl scene-server clean test` 1146 例全绿（较上批
      1145 正好 +1）；`python scripts/ci/check_all.py` 6 步 EXIT=0；
      `openspec validate --changes` 通过；`git diff --check`、Java 纯 CRLF /
      md 纯 LF / UTF-8 无 BOM 终检；单独本地 commit（不 push）。详见 design 决策 17。
- [x] 2.5b 本轮（D2a 收尾）：`getCombatAccess` 薄转发迁 `GameUnitService`
      （返回 `BattleCombatAccess` 接口、方法体 `getSession()` 兜底 +
      `new BattleUnitCombatService()`）。任务 2.5b 实测：418 处调用（main 82 /
      test 335 / 1 处 stub）、75 文件（main 21 / test 54）、接收者全 GameUnit 系、
      GameUnit 内部自调用 0、POJO 文件零命中、`GameUnitService` 88 方法无重名；
      1 处 stub 使 self-contained 不可行，用户裁定「一次做完·417 处」。按「方法名 +
      排除 stub 行 + 仅 scene-server + 排除 service 自身」替换 417 处 / 75 文件、
      保留 1 处 stub；残留核查 SERVICE 417 / STUB 1 / OTHER 1（OTHER 为回退后的
      `BattleCombatAccess` Javadoc 注释 `unit.getCombatAccess()`，预期保留）、零漏改；
      补 46 文件 import（spotless 排序删同包冗余）；回退脚本误改的 1 处 Javadoc
      注释（接口文件与 HEAD 一致）；12 处链式 LineLength 超宽折行（121~132）；
      新增 `batchD2a5bCombatAccessShallBeInService`；FQN 保持 3、change 保持活动。
      D2b 二次改造范围由 41 订正为 42；**D2a 阶段全部完成**。
      验证：`mvn -pl scene-server clean test` 1147 例全绿（较上批 1146 正好 +1）；
      `python scripts/ci/check_all.py` 6 步 EXIT=0；`openspec validate --changes`
      通过；`git diff --check`、Java 纯 CRLF / md 纯 LF / UTF-8 无 BOM 终检；
      单独本地 commit（不 push）。详见 design 决策 18。
- [x] 2.6a 本轮（D2b-1 铺路）：13 个未迁 service 的非标准方法薄转发迁
      `GameUnitService`（`getSession` / `isHero` / `isNPC` / `isSoldier` / `isCasting` /
      `getMovement` / `getShieldValueRaw` / `hasBuffType` / `canAttemptPathFind` /
      `canRevealInvisibleForSight` / `setCollisionRadius` / `setImpactType` /
      `setImpactGroupId`）。2.6 实测：GameUnit 1573 行 / 216 手写方法 / 93 字段，
      加 `@Getter/@Setter` 后 61 个非标准命名方法不补回（48 已迁 service、13 未迁）；
      `battleSession` 为 final ⇒ Lombok 生成 `getBattleSession()` 而非 `getSession()`；
      Hero/NPC 有 `@Override isHero/isNPC`、`SightContext.getSession()` 同名须甄别。
      用户裁定「两阶段·本轮 D2b-1 铺路」。按「方法 + 排除 stub 行 / 注释行 /
      黑名单接收者（ctx / buffManager / NpcAiKindService / GameUnit）/ service 自身」
      替换 197 处 / 46 文件（其中 `isSoldier` / `hasBuffType` 零 GameUnit 调用点，
      仅建 service 入口）；保留 116 处值 stub（`getSession` 62 / `isHero` 47 等，
      薄转发仍命中）与 9 处预期保留项（`NpcAiKindService.isSoldier` 3、
      `ctx.getSession()` 3、2 处注释、`buffManager.hasBuffType` 1）；
      残留核查 SERVICE 197 / STUB 116 / OTHER 9 零漏改、注释误改 0；
      补 22 文件 import（spotless 排序删同包冗余）；5 处 LineLength 超宽折行；
      新增 `batchD2b1UnmigratedMethodsShallBeInService`；FQN 保持 3、change 保持活动。
      POJO 形状不变、216 方法全保留。验证：`mvn -pl scene-server clean test`
      1148 例全绿（较上批 1147 正好 +1）；`python scripts/ci/check_all.py` 6 步
      EXIT=0；`openspec validate --changes` 通过；`git diff --check`、Java 纯 CRLF /
      md 纯 LF / UTF-8 无 BOM 终检；单独本地 commit（不 push）。详见 design 决策 19。
- [x] 2.6b-1 本轮（两阶段第 1 批，删 A 组 + Lombok）：给 `GameUnit` 加
      `@Getter/@Setter`（含 `lombok.Getter/Setter` import）、删除 **145 个**
      A 组标准命名手写方法（Lombok 同名补回），POJO 1573→938 行、剩 70 个
      手写方法。2.6b 实测：215 手写方法 / 94 字段 / A 组 150 + B 组 65；
      纯访问器判据发现 27 个非纯方法，其中 22 个 clamp setter 的 clamp 已由
      service 承接（可删），**排除 5 个**留阶段 2：`setCriticalRate` /
      `setCritRate`（决策 12 委托）、`setLifeSteal` / `setSpellVamp`（决策 13
      薄转发）、`setLockedTargetObjGuid`（**新发现**：无 service 入口、带 clamp、
      14 处直调且测试验证 `-1L→0L`）。D2b 二次改造范围由 54 订正为 **55**。
      本批不销 FQN（仍 3）、不改 service / Hero/NPC / 语义锁定测试。
      验证：`mvn -pl scene-server clean test` 1148 例全绿（11 个语义锁定测试
      仍命中 Lombok 生成方法）、`python scripts/ci/check_all.py` 六步
      ALL CHECKS PASSED、`openspec validate --changes` 通过、`git diff --check`、
      Java 纯 CRLF / UTF-8 无 BOM 终检；单独本地 commit（不 push）。
      详见 design 决策 20。
- [x] 2.6b-2 后续（D2b-2 主体，GameUnit 销项）：删剩余 **70 个**手写方法
      （65 个 B 组 + 5 个排除项）→ Lombok 补回同名标准访问器，POJO 零手写；
      对 **55 个**薄转发/委托方法做 self-contained 二次改造（见 2.4b-4 /
      design 决策 12~20），其中 `setLockedTargetObjGuid` 须新建 service 入口
      并改 14 处调用点、`getSession`→`getBattleSession()` 等别名处理；
      处理 6 个 final 字段、`Serializable` 形状、Hero/NPC 4 处 `@Override`
      与测试匿名类覆盖；调整 11 个语义锁定测试 35 处 verify/when 断言；
      销 FQN 3→2、真红验证、单独 commit。

## 3. 子批 D3：Hero（后续轮次）

- [x] 3.1 已有 `@Data` 的 44 手写方法甄别，派生数组访问与 2 逻辑迁 service，销项 + 单独 commit。

## 4. 子批 D4：NPC（后续轮次）

- [x] 4.1 5 个派生 getter 迁 service，销项 + 单独 commit。

## 5. 全量验证、归档（D1~D4 全部完成后）

- [x] 5.1 真红验证、全量 `mvn test` + `mvn clean install -DskipTests` +
      `python scripts/ci/check_all.py` 6 步 EXIT=0；`git diff --check`；编码与行尾核查。
- [x] 5.2 勾齐 tasks、补证据；`openspec validate --changes` 通过；纯 Java 重构、
      无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节工程化例外不派 doc-syncer。
- [x] 5.3 归档 change（`mv` 到 `openspec/changes/archive/<日期>-lombok-pojo-batch-d-inheritance/`）；
      同步主 spec；总索引进度 4→0；最终本地 commit（不 push）。

## 6. 后续待办（本轮不实施）

- GameObject 构造器 `UUID.randomUUID()` / `System.currentTimeMillis()` 时间/随机源参数化，
  与 `BattleMessageContext` / `BattlePlayer` 构造器时间源既存缺口同批，另开 change。
- `D1_ALLOWED_METHODS` 与相关判据测试随 D2 GameUnit 销项改造（见决策 6）。

## 本轮收尾证据（2.3c / 2.4b-4 / 2.6b-2 / 3.1 / 4.1 / 5.x）

- 2.3c / 2.4b-4：D2b 二次改造的 55 个方法已在 2.6b-2 一次性 self-contained 完成
  （`GameUnitUtils`），7 个委托方法与 54 个 getter/setter 的目标形态见 design 决策 12~20，
  归档前已逐项核验、无遗漏。
- 2.6b-2（commit `c698b366`）：删 71 个手写方法、销 FQN 3→2；
  `mvn clean test` 1477 例全绿、`check_all.py` 8 步 ALL CHECKS PASSED。
- 3.1（commit `c4eaa4da`）：Hero 零手写方法、销 FQN 2→1；scene-server 1148 例全绿。
- 4.1（commit `a5041c8f`）：NPC 零手写方法、销 FQN 1→0；全库 `mvn clean test` EXIT=0、
  `check_all.py` 8 步 ALL CHECKS PASSED（hotswap `--all` 0 违规）。
- 5.1 / 5.2 / 5.3：全量验证、`openspec validate --changes`、同步主 spec、归档与
  总索引 4→0 于最终本地 commit 完成（不 push）。

## 现状订正（历史正文不重写，追加说明为准）

本 change 跨多个后续专项整改轮次收尾，历史正文以下口径已与当前代码不一致，按用户裁定
「同步订正 + 追加说明」记录，以本节为准：

1. **静态 service 已改名 Utils 并脱离四层契约**：`GameObjectService` → `GameObjectUtils`、
   `GameUnitService` → `GameUnitUtils`，另新建 `HeroUtils` / `NpcUtils`；逻辑落点是
   就近静态工具类（`XxxUtils`），`implements InBattleService` 已去除。
2. **`Serializable` 已删除**：change `remove-java-serializable` 已删除 `GameObject` /
   `GameUnit` / `Hero` / `NPC` 等的 `implements Serializable` 与 `serialVersionUID`；
   历史正文「SHALL 保持」与 delta spec「Serializable 形状不变」口径已按本轮订正。
   common 侧 Spring Data JPA 的 `<I extends Serializable>` 属框架契约，不在删除范围。
3. **门禁步数**：`check_all.py` 由 6 步扩为 **8 步**，第 4 步 hotswap 形态门禁已切
   `--all` 全量硬门禁（存量违规清零）。
4. **嵌套类型已拆顶层**：`cleanup-hotswap-shape-violations` 已把 `GameUnit.MoveMode` /
   `MoveHolder` / `ImpactType` / `ImpactGroup` 等拆为独立顶层类型。
5. **Hero 注解**：`@Data` 已改 `@Getter` / `@Setter` /
   `@EqualsAndHashCode(callSuper = false)`，避免 Lombok 自动生成 toString 覆盖调试展示串；
   toString 逻辑迁 `HeroUtils.toDebugString` / `NpcUtils.toDebugString`。
6. **`setOffline`**：Hero 删手写后由 `@Setter` 裸 setter 兜底（仅丢运维日志、零调用点改动），
   不迁 Utils；多类同名的 `setOffline` 调用点保持不动。
7. **2.6b-2 实测 71 个**直接成员方法（旧文档记 70），销项后 FQN 3→2。

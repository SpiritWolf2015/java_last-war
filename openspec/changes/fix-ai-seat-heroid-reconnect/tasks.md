## 1. bootstrap 回写 characterTypeId

- [x] 1.1 在 `BattleService.bootstrapBattleWorldIfNeeded` 拿到 `assign(...)` 结果后，
      把每个非 OB 座位的分配结果写回 `BattleUserInfo.setCharacterTypeId(...)`
- [x] 1.2 真人 `characterTypeId > 0` 的座位 SHALL NOT 被覆盖
- [x] 1.3 分配结果为 0（OB 位 / 异常）SHALL NOT 写入
- [x] 1.4 回写位置在分配之后、出场（GOAppear）之前，保证两者同源
- [x] 1.5 评估是否需同步 `setHeroChoosed(true)`：重连侧 `heroSelected` 判定为
      `getHeroChoosed() || (IN_PROGRESS && characterTypeId > 0)`，仅回写 characterTypeId 即可让其变 true；
      但若其它链路直接读 `getHeroChoosed()` 判断选人是否完成，则需一并置位——先检索调用点再决定
- [x] 1.6 核对 `BattleService.java:779-781` 结算路径在回写后的取值是否符合预期
      （原逻辑：`characterTypeId > 0 ? characterTypeId : max(0, userInfo.getCharacterId())`）

## 2. 单测

- [x] 2.1 AI 座位（characterTypeId 为 null）分配后 SHALL 被写回真实 heroTypeId
- [x] 2.2 真人 `characterTypeId=12345` SHALL 保持 12345 不被随机结果覆盖
- [x] 2.3 用写回后的 `BattleUserInfo` 走 `BattleReconnectAssembler`，
      产出的 `heroid` SHALL 等于 GOAppear 的 `obj_type_id`
- [x] 2.4 `ifselected` 对 AI 座位 SHALL 为 true（与 C++ 语义一致）

## 3. 回归

- [x] 3.1 `mvn -pl scene-server test` 通过（含既有 `BattleServiceHeroAppearNotifyTest`）
- [x] 3.2 全量 `mvn test` BUILD SUCCESS
- [x] 3.3 `openspec validate --changes` 本 change SHALL 为 ✓
- [x] 3.4 联调（可选）：AI 座位断线重连，客户端英雄与重连前一致。
      【待确认】本轮未跑真机联调，以定向测试 + 全量回归替代；真机复验留待人工。

## 裁定与验证证据（2026-11-26）

- 1.5 裁定：SHALL NOT `setHeroChoosed(true)`。4 个直接读取点均在 SELECTING_HERO 阶段，
  bootstrap 在 IN_PROGRESS 之后；重连判定有 `IN_PROGRESS && characterTypeId > 0` 兜底。
- 1.6 裁定：结算路径实为 `:779-781`，回写后由 `characterId` 变为真实 heroTypeId，属修正。
- 对抗验证：C++ `SSBattle_MsgPoster.cpp:235-236` + `SSBattle.cpp:232/278` 证实
  AI 座位 `bIfHeroChoosed=TRUE`，`ifselected=true` 与 C++ 一致（见 design §7）。
- 定向：`mvn -pl scene-server -am -Dtest=BattleServiceHeroAppearNotifyTest,... test`
  → 20 tests / 0 failures / 0 errors；新增 4 个测试覆盖 spec 的 5 个 Scenario。
- 真红：把回写调用改为传 null 后 4 个新测试 SHALL FAIL；恢复后 SHALL GREEN。
- 真红实证：把回写调用改为传 `null` → `mvn -pl scene-server -am -Dtest=BattleServiceHeroAppearNotifyTest test` 得 9 tests / **4 Failures**（4 个新测试全 FAIL）；
  恢复后 9 tests / 0 failures / BUILD SUCCESS，源码已字节级还原。
- 全量：`mvn clean test` BUILD SUCCESS；`check_all.py` 9 步 ALL CHECKS PASSED
  （`[4/9] di-contract: points=87 compliant=18 exempt=11 allowlisted=58 changed=2 violations=0 stale=0`）；
  `validate --changes` 9 passed / `--specs` 123 passed；`git diff --check` CLEAN。
- 结构 diff（第 6 步 report 模式）：`BattleService.java` 新增
  `applyAssignedHeroTypeIds` 方法属 P1 预期变更，按停服更新发布，SHALL NOT 走热更 patch。
- 文档收尾：已派 `doc-syncer`（token=ss）回写 `details/` 新主题文档、
  `details/00-索引与写作约定.md`、`08-Java迁移代码对照表.md` §32、主文档 §14，
  均按只增不改留档并显式留【待确认】真机联调段落。

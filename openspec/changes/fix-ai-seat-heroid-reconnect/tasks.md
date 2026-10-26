## 1. bootstrap 回写 characterTypeId

- [ ] 1.1 在 `BattleService.bootstrapBattleWorldIfNeeded` 拿到 `assign(...)` 结果后，
      把每个非 OB 座位的分配结果写回 `BattleUserInfo.setCharacterTypeId(...)`
- [ ] 1.2 真人 `characterTypeId > 0` 的座位 SHALL NOT 被覆盖
- [ ] 1.3 分配结果为 0（OB 位 / 异常）SHALL NOT 写入
- [ ] 1.4 回写位置在分配之后、出场（GOAppear）之前，保证两者同源
- [ ] 1.5 评估是否需同步 `setHeroChoosed(true)`：重连侧 `heroSelected` 判定为
      `getHeroChoosed() || (IN_PROGRESS && characterTypeId > 0)`，仅回写 characterTypeId 即可让其变 true；
      但若其它链路直接读 `getHeroChoosed()` 判断选人是否完成，则需一并置位——先检索调用点再决定
- [ ] 1.6 核对 `BattleService.java:670-671` 结算路径在回写后的取值是否符合预期
      （原逻辑：`characterTypeId > 0 ? characterTypeId : max(0, userInfo.getCharacterId())`）

## 2. 单测

- [ ] 2.1 AI 座位（characterTypeId 为 null）分配后 SHALL 被写回真实 heroTypeId
- [ ] 2.2 真人 `characterTypeId=12345` SHALL 保持 12345 不被随机结果覆盖
- [ ] 2.3 用写回后的 `BattleUserInfo` 走 `BattleReconnectAssembler`，
      产出的 `heroid` SHALL 等于 GOAppear 的 `obj_type_id`
- [ ] 2.4 `ifselected` 对 AI 座位 SHALL 为 true（与 C++ 语义一致）

## 3. 回归

- [ ] 3.1 `mvn -pl scene-server test` 通过（含既有 `BattleServiceHeroAppearNotifyTest`）
- [ ] 3.2 全量 `mvn test` BUILD SUCCESS
- [ ] 3.3 `openspec validate --changes` 本 change SHALL 为 ✓
- [ ] 3.4 联调（可选）：AI 座位断线重连，客户端英雄与重连前一致

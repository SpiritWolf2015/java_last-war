## 1. 立项实测

- [x] 1.1 实测 `BattleSession` 1757 有效行 / 277 方法，48 个 >3 行方法分类
      （GATE 30 / ASSEMBLY 4 / PHASE 3 / BUSINESS 15）。
- [x] 1.2 逐条判定 15 个业务候选：3 个可迁（addHeroAssist / addAllPlayersToSight /
      addUserToSightForReconnect）、2 个须留（反射自检测 / 引导步骤入口，多态与 controller 职责）、
      10 个薄方法留。
- [x] 1.3 建 change 产物 `.openspec.yaml` / `proposal.md` / `design.md` / `tasks.md` / spec delta。

## 2. B1：视野注册方法迁移

- [x] 2.1 实测 2 个视野方法的调用点（`startBattle` / `sendReconnectWorldSnapshots` / 测试）与依赖。
- [x] 2.2 新建 `BattleSightRegistrationService`，迁入方法体，`BattleSession` 改单行委托。
- [x] 2.3 改装配点与调用点，编译期 0 环。
- [x] 2.4 源码锁 + 真红 + 全量验证 + 本地 commit（不 push）。

## 3. B2：addHeroAssist 迁移

- [x] 3.1 实测 `addHeroAssist` 依赖与调用点（`UnitBroadcastListener` / `BattleLifecycleAccess` /
      `BattleResidualCapabilityFacade` / 测试）。
- [x] 3.2 迁入承载者，`BattleSession` 改单行委托，改装配与调用点。
- [x] 3.3 源码锁 + 真红 + 全量验证 + 本地 commit（不 push）。

## 4. B3：验收与归档

- [x] 4.1 全量 `mvn test` + `check_all.py` 12 步 + `openspec validate --changes`。
- [x] 4.2 复核 `BattleSession` 有效行下降、行为等价。
- [x] 4.3 归档 change 并同步 delta spec；所有 commit 注明「留在本地，未推送」。

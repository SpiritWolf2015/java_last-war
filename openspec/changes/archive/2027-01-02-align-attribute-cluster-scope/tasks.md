# Tasks

## 1. 成对预检

- [x] 1.1 7 组组合临时改契约并跑第 17/14 步，得到连锁成本表；
  验证：临时改动逐字回退，`git status` 零残留。
- [x] 1.2 定位 28 处属性簇 pojo 直接调用与 1 处工厂调用点；
  验证：与 `design.md` Context 表一致。

## 2. 跨族调用预收口

- [x] 2.1 给 2 个 WriteDao 加 12 个具名入口、2 个 service 加同名转发方法，
  替换 28 处调用点；验证：`test-compile` exit=0，编译后重跑预检，
  第 17 步 X3 连锁由 4 处降到 1 处 X1。
- [x] 2.2 整簇同族化：7 个类改契约，4 个 service/dao 移包到
  `sceneserver/attribute/`；验证：第 14 步 `refs=128 targets=36 violations=0`、
  第 17 步 `violations=0 mode=full`。
- [x] 2.3 工厂迁移：`BattleValueFactoryAccess` / `BattleValueFactoryDao` 移除
  `attributeValue`，改由 `AttributeValueWriteDao.create` +
  `AttributeValueService.createAttributeValue` 承接唯一调用点；
  验证：X1 归零，`test-compile` exit=0。

## 3. 销项与语义锁

- [x] 3.1 销掉 3 条基线条目；验证：第 3 步 `allowlist=5 violations=0 stale=0`。
- [x] 3.2 同步 `MessageHandlerManagerScopeContractTest` 计数锁 8 → 5、
  `BattleLayerContractTest` 两处 pojo 判定（新增 `assertProcessPojoClean` 辅助方法）；
  验证：`-Dtest=*ContractTest` 通过。

## 4. 验收

- [x] 4.1 `python scripts/ci/check_all.py` 全 20 步 `ALL CHECKS PASSED`；
  `mvnw.cmd -q test` 全库 exit=0；`openspec validate --changes --strict` 与 `--specs` 通过。
- [x] 4.2 第 3 步 16 条 / 第 13 步 8 条 calls=10 / 第 14 步 1 条 /
  第 15-20 步计数零变化或只减不增；5 个 `.proto` 与只读外部源码零改动，
  不适用知识库回写。
- [x] 4.3 change 归档并本地提交（未 push），归档说明登记 D4 剩余 5 条。
  验证：`openspec list` 无该活动 change，`git log -1 --format=%H` 给出 commit hash。

## 5. 归档说明（2027-01-02）

- 本轮按「成对预检 → 跨族调用预收口 → 整簇同族化」销项 3 条错位，
  规则 7 基线 8 → 5（累计 11 → 5）。
- 可复制模式：先用 dao 具名入口把 X3 连锁预收口，再把相关 pojo/service/dao
  整簇改契约 + 移包到 process 作用域，使 J10 引用边同族化；X1 的异族工厂返回
  改由同族 ProcessDao 的 create 入口承接。
- 剩余 5 条（`Vector3` / `Position` / `NPC` / `Hero` / `GameUnit`）见 design.md D4；
  `GameUnit` 建议单独里程碑。
- 验收证据：全 20 步 ALL CHECKS PASSED、全库 `mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` 与 `--specs` 通过；
  第 14 步 `refs=128 targets=36 allowlist=1`、第 17 步 `violations=0 mode=full`。

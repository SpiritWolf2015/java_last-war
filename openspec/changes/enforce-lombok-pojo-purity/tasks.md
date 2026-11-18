## 1. 建 change 与格式校验

- [x] 1.1 建活动 change `enforce-lombok-pojo-purity`（proposal / design / tasks /
      `battle-pojo-anemia` 的 ADDED delta spec）。
- [x] 1.2 `openspec validate --changes` 通过，记录结果与退出码。
      证据：12 passed / 0 failed，EXIT=0。

## 2. 建立严格结构门禁

- [x] 2.1 在 `BattleLayerContractTest` 新增 `KNOWN_POJO_HANDWRITTEN_CLASSES`
      （按 FQN 字符串登记 36 个存量类，试点类销项后为 35 个）。
      实测订正：首版按「直接 implements」正则漏了 `GameObject implements Serializable, InBattlePojo`；
      按 `initLayerClasses` 的 `isAssignableFrom` 继承图重算，44 个类中试点前有
      37 个含手写方法、试点后剩余 **36 个**（含 GameObject）登记为已知缺口，
      8 个已合规（含试点类 AStarPathResult）。
- [x] 2.2 新增 `pojoClassesHoldNoHandwrittenMethods`：正则扫描 `InBattlePojo` 源码，
      排除构造器与 `record`/`class`/`interface`/`enum` 声明，未登记类含手写方法 SHALL FAIL。
- [x] 2.3 新增 `knownPojoHandwrittenClassesAreStillImpure`：登记项 SHALL 在目标类
      确有手写方法，stale 登记 SHALL 报错。
- [x] 2.4 新增语义锁定测试：断言试点类 `AStarPathResult` 不在登记清单中。
- [x] 2.5 不改现有 `hasBusinessFeature` / `D1_ALLOWED_METHODS` / 7 个 notify 登记。

## 3. 试点类 Lombok 化

- [x] 3.1 `AStarPathResult` 加 `@Getter`（+ import），删除 3 个手写 getter；
      确认 `isSuccess()` / `getPath()` / `getExpandedNodes()` 签名不变、调用点零改动。
- [x] 3.2 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 移除 `AStarPathResult` 的 FQN。
- [x] 3.3 同步 `BattleSession拆分开发规则.md` 4.1 节，写入严格判据与门禁落点。

## 4. 验证

- [x] 4.1 定向 `mvn -pl scene-server -Dtest=BattleLayerContractTest test` 全绿，记录用例数。
      证据：EXIT=0，19 例全绿（原 16 例 + 3 个新增门禁/语义锁定测试）。
- [x] 4.2 真红验证：临时给 `AStarPathResult` 加一个手写方法，结构门禁 SHALL FAIL；
      `try/finally` 自动恢复后复跑全绿。
      证据：跳过 spotless 后 `BROKEN` EXIT=1，19 例中仅 2 例 FAIL，
      `pojoClassesHoldNoHandwrittenMethods` 精确报 `未登记的 pojo 手写方法: [AStarPathResult.[debugHandwritten]]`，
      `lombokPilotClassShallBeClean` 报 `AStarPathResult SHALL 零手写方法`；
      `RESTORED=1` 后 EXIT=0。
- [x] 4.3 全量 `mvn test` 通过；`python scripts/ci/check_all.py` EXIT=0
      （含已收紧的 checkstyle 硬门禁）。
      证据：全量 EXIT=0 / BUILD SUCCESS，common 93 / scene-server 1127 / gate 18 /
      login 14 / central 172 / balance 14 / robot 18，0 Failures；
      `check_all.py` EXIT=0，四步全绿（第 3 步已是 `checkstyle:check (blocking)`）。
- [x] 4.4 `git diff --check` 通过；修改既有 Java / 规则文件保持原行尾；编码 0 违规。
      证据：`git diff --check` EXIT=0；三个文件均纯 CRLF（32 / 753 / 150 行）；
      编码检查 2299 文件 0 违规。
- [x] 4.5 **单独本地 commit（不 push）**，commit message 注明本 change 名与「第二批：POJO 严格门禁」。

## 5. 归档

- [x] 5.1 勾选本文件全部条目并补齐证据；`openspec validate --changes` 通过。
- [x] 5.2 归档 change（移入
      `openspec/changes/archive/2026-11-18-enforce-lombok-pojo-purity/`），
      按 ADDED delta 把新 Requirement 追加进主 spec `battle-pojo-anemia/spec.md`，
      本地 commit（不 push）。

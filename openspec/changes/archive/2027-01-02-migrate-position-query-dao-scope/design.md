# Design

## Context

动机见 `proposal.md`。实证基线（订正论证 change 的试点 B）：

| 检查 | 试点 B 结果 |
|---|---|
| Dagger 编译 | exit=0（`@BattleScope` 战斗根组件内构造） |
| 第 3 步规则 7 | `CONTRACT_SCOPE_MISMATCH declared=battle measured=process` |
| 第 14 步 J10 | `refs=135 targets=39 allowlist=1 violations=0` |
| 其余 5 道门禁 | 全绿 |

`scope_of()` 对 `scene-server` 只在 `/sceneserver/battle|system|sight/...` 判 battle；
`process/dao/` 判 process。因此消除错位的合规路径是**移包到 battle 作用域**，
而不是改 `scope_of()` 口径（会连锁全库判定）。

## Goals / Non-Goals

**Goals**：完成一个可复制的迁移样板；第 3 步错位违规消失、第 14 步不新增条目、
第 20 步仍覆盖迁移后的承载者；全 20 步与全库测试保持绿；给出批量推广的落点清单。

**Non-Goals**：不批量迁移其余 19 个 `Process*Dao`；不把首参从 pojo 改为主键 /
不可变快照（D3 的最后一步）；不改 `scope_of()` 口径；不改消息 ID / 线格式 / 5 个 `.proto`；
不触碰只读外部源码。

## Decisions

### D1 落点与命名

- 新落点 `scene-server/.../sceneserver/battle/world/PositionQueryDao.java`，
  `implements InBattleDao` + `@BattleScope`（与同目录 `BattleValueFactoryDao` /
  `BattlePojoQueryDao` 形态一致），`@Inject` 无参构造由编译期图提供。
- 类名去掉 `Process` 前缀、变量名 `processPositionQueryDao` → `positionQueryDao`，
  避免「`Process*` 类名却声明 `InBattleDao`」的命名与契约语义冲突（规则 21）。
- 替代（只移包不改类名）：减少 154 处引用改动，但留下 20 个语义错误命名，否决。

### D2 第 20 步判据面

- 现有判据面是「`/process/dao/` 且声明 `ProcessDao`」，迁移后新承载者会脱离门禁。
  加入有限具名集合 `MIGRATED_QUERY_DAOS = frozenset({"PositionQueryDao"})`，
  判据面 = 原判据面 ∪（文件在 `battle/world/` 且类名在该集合）。
- 该集合与 `check_di_single_track.py` 的 `RUNTIME_OWNER_CREATIONS` 同源：
  **有限具名登记、封版后只减不增**，每批增补 SHALL 同步
  `DaoStatementNamingContractTest` 计数锁与 `--self-test` 具名真红，
  SHALL NOT 变成可扩充豁免清单。
- 替代（按方法体「首参 pojo + 单行透传」自动识别）：会把 `battle/world/*WriteDao`
  的 `setXxx` 大量误判为违规，否决。

### D3 门禁连锁的验收口径

| 门禁 | 期望 |
|---|---|
| 第 3 步规则 7 | 无 `CONTRACT_SCOPE_MISMATCH`，`allowlist` 不新增条目 |
| 第 4 步 DI 覆盖率 | 作用域与 DI 作用域匹配，无新增 allowlist |
| 第 14 步 J10 | `allowlist=1` 不变，无 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE` |
| 第 17 步 X1~X3 | `violations=0 mode=full` |
| 第 18 步单轨 | `hits=0` |
| 第 20 步 | `violations=0 mode=full`，`MIGRATED_QUERY_DAOS` 真红可回归 |

### D4 批量推广的落点清单（本轮 Non-Goal）

后续 19 个 dao 按同一模式迁移时 SHALL 同步：类名 / 变量名 / import、
`BattleCapabilityModule` 的 `@Provides` 绑定、第 20 步 `MIGRATED_QUERY_DAOS`
与语义锁计数锁、六处执行点、规则 7 错位基线销项。每批单独本地 commit（不 push）。

## Risks / Trade-offs

- [154 处引用跨约 40 个文件] → 按 `(旧 FQN / 旧类名 / 旧变量名)` 全局映射逐文件替换，
  每批编译 + 定向测试，禁止无审阅的整库 sed。
- [Dagger 生成代码引用旧类名] → `mvn compile` 重新生成，`target/` 不入库。
- [类名 / implements 变化属 P1 / P6] → 发布走停服更新、不作 hotfix patch。

## Migration Plan

D1 迁移 → 全局替换引用 → 编译 / 定向测试 → D2 判据面与语义锁 → 执行点文字 →
全 20 步 + 全库测试 + `openspec validate` → 归档 change。
回滚按本地 commit 单独 revert（不 push）。

## Architecture Principles Compliance

1. SRP / 2. OCP / 4. DIP / 5. ISP / 6. LoD：不改职责与依赖方向，满足。
3. LSP / 7. CARP：不新增继承，不适用。
8. A1：不改 `BattleSession`，不适用。
9. A2：实例仍由编译期 DI 图构造注入，无手写 `new` 四层实例、无 Spring 注解 / `getInstance()`，满足。
10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
11. A4：未加静态兜底，满足。
13. A6：无 C++ 移植语义改动，满足。
16. A9：只读外部源码零改动，满足。
17. A10：新文件一文件一主体，禁 lambda / 匿名类 / switch，满足。
18. A10：类名 / 包 / implements 变化已在 Impact 标注，停服更新，满足。
19. A10 / 4.1.2：不改常量、后缀层次、`transient`、J6~J9，满足。

# Design

## Context

动机见 `proposal.md` 的 Why。实证口径（2027-01-02，词法扫描 1555 个 `src/main/java` 文件）：

| 项 | 实测 | 说明 |
|---|---|---|
| `Process*Dao` 文件 | 20 | 全部 `implements ProcessDao`，位于 `scene-server/.../process/dao/` |
| 透传方法 | 256 | `getXxx` / `setXxx` / `isXxx` / `x` / `z` / `getByMapId` / `create` |
| 调用点 | 1032 | `ProcessGameUnitQueryDao` 559、`ProcessHeroQueryDao` 157、`ProcessBattleUserInfoQueryDao` 100、`ProcessBattleInfoQueryDao` 77、`ProcessNpcQueryDao` 39 等 |

**按主键化不可达的三条实证依据**：

1. **Dagger 作用域**：`UnitTable.java:30-31` / `GameUnitTableDao.java:14-15` /
   `BattleDataSource.java:20-21` 均为 `@BattleScope` + `InBattleDao`；
   `ProcessGameUnitQueryDao.java:16-18` 是 `ProcessDao` + `@Inject` 无参构造（进程级）。
   进程级单例 SHALL NOT 依赖 `@BattleScope` 子组件实例。
2. **J10 第 14 步**：`cross_scope_dependency_allowlist.txt` 仅剩
   `GameUnit|11|4|owner-thread-writable`，只减不增；进程级 dao 新增战斗级数据源字段
   会报 `UNDECLARED_CROSS_SCOPE_TARGET`，SHALL NOT 通过新增条目放行。
3. **规则 7 与 design 裁定**：`milestone-cross-family-pojo-ownership/design.md:16-18`
   已裁定 `scene-server/process/` 的 `ProcessService` 与 `scope_of()` 判 process 一致，
   SHALL NOT 靠改契约声明 / 移包绕过（会新增契约作用域错位）。

因此本轮不改首参形态、不动 DI 图，只消除**命名层面**的可达差距。

## Goals / Non-Goals

**Goals**：256 个透传入口与 1032 处调用点规范为语句式命名；第 20 步纯全量硬门禁 +
语义锁 + 六处执行点锁定形态；全 20 步与全库测试保持绿；按主键化的阻塞结论与后续路径
写进本 design。

**Non-Goals**：不把首参从 pojo 改为主键 / 不可变快照；不改三族契约声明与包路径；
不改 Dagger 图、线程归属、第 14 步基线；不改消息 ID / 线格式 / 5 个 `.proto`；
不触碰只读外部源码 `cpp_lastwar` / `unity_lastwar`。

## Decisions

### D1 语句式命名规则

- `get*` / `is*` / `getByMapId` / `x` / `z` 等只读透传 → `query*`：
  `getPosX` → `queryPosX`，`isDead` → `queryDead`，`getPlayerInfos` → `queryPlayerInfos`，
  `getByMapId` → `queryByMapId`，`x` → `queryX`。
- `set*` → `update*`：`setNickname` → `updateNickname`。
- `create` 保持（属插入式构造入口，T4 合法形态）。
- 由 `ProcessDao` 实现的窄接口（`ProcessGameUnitQueryAccess` 等）同步改名，
  保证调用点与实现一致。
- 替代方案（新增一层 `*StatementDao` 包装）：会引入第二套入口与死代码风险（A6），否决。

### D2 判据口径

- `scripts/ci/check_dao_statement_naming.py` 按 `implements ProcessDao` 识别承载类，
  只检 `public` 方法声明名，SHALL 以 `query|update|insert|delete|create` 开头；
  构造器、私有辅助方法、接口声明不纳入判定面。
- 判据 SHALL NOT 检查方法体（dao 内部委托 pojo 访问器是合法形态），
  SHALL NOT 检查 `InBattleDao` / `TcpSessionDao`（避免扩大范围到 `@BattleScope` 工厂入口）。
- 纯全量硬门禁：无基线文件、无基线读取、无 STALE 销项分支，任何命中直接报
  `VIOLATION` 并以非零码阻断；`--self-test` 含具名真红与绿色对照。

### D3 先改名、后接门禁

- 机械重命名与调用点替换先行，接门禁时全库已零违规，因此无需只减不增基线，
  新写代码即被纯全量硬门禁阻断。替代方案（先接门禁再登记基线逐批销项）会引入
  一轮无业务价值的基线往返，否决。
- 改名按目录分批：`process/dao/` 与窄接口 → 调用点 → 测试夹具；
  每批编译 + 定向测试，最后全 20 步与全库测试。

### D4 按主键化的后续路径（本轮 Non-Goal）

要真正把首参改为主键，SHALL 先解决 D1 三条作用域约束：另开里程碑论证
「`scene-server/process/` 战斗逻辑承载类的契约作用域对齐」，按规则 7 逐批销项
`thread_ownership_contract_scope_allowlist.txt` 的错位条目，并把 J10 基线收敛后，
才可能让进程级 dao 持有战斗级数据源。SHALL NOT 在本轮顺手改契约声明 / 移包 /
扩基线绕过。该结论随本 change 归档留痕，不静默放过。

## Risks / Trade-offs

- [机械改名可能漏掉反射 / 字符串形式的方法名引用] → 全库 `grep` 核对旧名零残留，
  全库测试与第 20 步门禁共同兜底。
- [1032 处调用点跨越多文件] → 按 `(旧名 -> 新名)` 全局映射逐文件替换，
  每批 `mvn -pl scene-server -am test-compile` 验证，禁止无审阅的整库 sed。
- [方法名变化属 P1 结构变更] → 发布走停服更新、不作 hotfix patch，
  由 `check_hotswap_structural_diff.py --patch-mode` 与 `hotswap-reviewer` 复核。
- [语句式命名不等于按主键化，语义差距仍在] → 显式写进 Non-Goals 与 D4，
  不把「门禁绿」写成「dao 已完全拥有 pojo」。

## Migration Plan

D1 重命名 dao 与窄接口 → 全局替换调用点与测试夹具 → 编译 / 定向测试 →
接入第 20 步与语义锁、六处执行点 → 全 20 步 + 全库测试 + `openspec validate` →
归档 change。回滚按批次单独 revert 本地 commit（不 push）。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查项 1-19 走查：

1. SRP：判据脚本只管语句式命名，dao 仍只做具名入口，满足。
2. OCP：以新增纯全量判据扩展，不改既有 19 步口径，满足。
3. LSP：不新增继承 / 子类替换，不适用。
4. DIP：上层仍依赖 dao 窄接口，不改契约声明，满足。
5. ISP：不新增契约方法，满足。
6. LoD：不改跨层访问面，满足。
7. CARP：不新增继承，不适用。
8. A1：不改 `BattleSession`，不适用。
9. A2：不新增业务单例、不出现手写 `new` 四层实例、不引入 Spring 注解 / `getInstance()`，
   dao 仍由编译期 DI 图 `@Inject` 构造，满足。
10. A3：不起虚拟线程，不适用。
11. A4：不为判据 / 配置缺失加静态兜底或静默降级，满足。
12. A5：不触碰消息路由 `(namespace, msgId)`，不适用。
13. A6：无 C++ 移植语义改动，不新增无调用点的包装层，满足。
14. A7：不改 battle 内 ID，不适用。
15. A8：不改线格式，不适用。
16. A9：只读外部源码零改动，满足。
17. A10：不新增 Java 顶层类型（除判据 Python 脚本与语义锁测试类）；
   若新增测试类仍一文件一主体、禁 lambda / 匿名类 / switch，满足。
18. A10：方法名变化属 P1 结构变更，已在 Impact 与 Risks 标注，
   发布走停服更新、不作 patch，满足。
19. A10 / 4.1.2：不改 `static final` 常量、不改类名后缀与契约层次、
   不写无序列化语义的 `transient`、不出现实体 setter 调用（J7）、
   不注入业务 `*Utils`（J8）、不新增 `BattleSession` 根对象字段（J9），满足。

补充：第 15 步 P1-P4、第 17 步 X1-X3、第 18 步单轨、第 19 步禁 static 层方法、
第 12 步规模规范均由全 20 步门禁逐项复核；第 14 步基线不新增条目、不抬高计数。

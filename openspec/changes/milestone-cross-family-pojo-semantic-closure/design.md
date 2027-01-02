# Design

## Context

动机见 `proposal.md` 的 Why。约束与实测口径（2027-01-02，词法扫描 1552 个 `src/main/java` 文件）：

- 第 17 步现为纯全量硬门禁（`violations=0 mode=full`），基线文件已删除；
  `cross-family-pojo-access-gate/spec.md` 的 S17 明文「`declared_vars` 全文件变量名覆盖造成的词法误报
  SHALL NOT 计入」，M1-4 D1 为消误报加了 `has_pojo_method()` 过滤。
- 两处漏报：`declared_vars()` 全文件覆盖 + `FIELD_RE` 把 `return existing;` 解析成
  `type=return, var=existing`；Lombok 字段推导正则不含空格，推不出
  `BattleInfo.playerInfos`（`Map<Long, BattleUserInfo>`）。实测 `BattleInfo` 只推出 34 个方法，
  `getPlayerInfos` / `isInProgressInitialized` 均缺失。
- 按宽容推导重算，`scene-server/.../process/BattleService.java` 至少 22 处跨族 pojo 接收者调用
  本应报 X3，其中 `joinBattle` 老玩家分支占 7 处（含 `battle.getPlayerInfos()`）。
- `scope_of()`（`check_thread_ownership_no_lock.py:89-95`）对 `scene-server` 只在
  `/sceneserver/battle|system|sight/...` 判 battle，`sceneserver/process/` 判 process；
  因此 `BattleService implements ProcessService` 与包路径一致，规则 7 不报错位，
  第 14 步 J10 又只看字段 / 构造参数，方法局部的 pojo 流转不在任何既有判据面内。
- `milestone-cross-family-pojo-ownership/design.md:16-18` 已承认这 7 个大文件是「历史契约族错配」
  并裁定唯一合规路径是收口到 dao 具名入口；M1-4 D2 的落地形态是机械替换
  `<var>.<method>(` → `<Dao>.<method>(<var>, ...)`，`Process*QueryDao` 至今是 pojo 作首参的一行透传。

## Goals / Non-Goals

**Goals**：X3 判据不再漏报同名变量跨方法污染与泛型 / boolean 访问器推导；修复后暴露的存量全部
登记并逐批收口到 dao 具名入口（含 `joinBattle` 老玩家分支）；收官后回纯全量硬门禁并同步主 spec
与六处执行点；全 19 步与全库测试保持绿。

**Non-Goals**：不改 X1 / X2 判据口径；不改三族契约声明与包路径；不改线程归属 16 条框架合法边界；
不把 `Process*QueryDao` 的「pojo 透传首参」改为按主键 / 不可变快照（单列后续子 change 论证）；
不改消息 ID / 线格式 / 5 个 `.proto`；不触碰只读外部源码 `cpp_lastwar` / `unity_lastwar`。

## Decisions

### D1 变量名解析按方法 / 作用域收敛

- 选择：逐方法体建立「变量名 → 类型」映射，局部变量声明与参数按出现顺序生效，
  `FIELD_RE` 只匹配真正的类级字段行；`return existing;` 等语句 SHALL NOT 被解析为字段声明。
  保留 `has_pojo_method()` 真实方法过滤（S17 的正当部分），但不再用它压制同名污染。
- 替代 A（保留全文件表 + 扩大方法名例外）：会继续漏报，与用户实证冲突，否决。
- 替代 B（引入 Java 解析器 / 读编译产物）：新增第三方依赖且破坏「词法保守静态检测」的既有口径
  （`JVM热更友好编码规范.md` §3.3 同源），否决。
- 保守性：无法可靠解析的部位 SHALL 记为待人工复核项输出，SHALL NOT 静默跳过，
  SHALL NOT 变成可扩充豁免清单；判据脚本仍为 Python（跨平台长期约定）。

### D2 Lombok 访问器推导覆盖泛型字段与 boolean

- 字段类型正则放宽空白（`Map<Long, X>` / `List<X>`），按字段名推导 `getXxx` / `setXxx`；
  boolean `isXxx` 字段补 `isXxx` 与 `setXxx` 两种形态；record 与继承链逻辑沿用既有实现。
- 替代（从 class 文件读方法表）：CI 阶段不保证有编译产物，且会引入 JDK 版本耦合，否决。
- 三类具名真红 `X3_VAR_SHADOW_TRUE_RED` / `X3_GENERIC_FIELD_GETTER_TRUE_RED` /
  `X3_BOOLEAN_IS_GETTER_TRUE_RED` 与绿色对照共同锁定，见 delta spec S22~S25。

### D3 真红暴露后按只减不增基线逐批销项

- 判据修复必然让第 17 步真红；修复期内**临时回添** `cross_family_pojo_access_allowlist.txt`
  （`<rel_key>|<judge>|<calls>|<reason>`，只减不增 + `STALE` 强制销项），
  与既有 S20「基线 SHALL 已删除」冲突由 delta spec 的 MODIFIED 显式订正，
  收官后删除基线、回 `mode=full`（无基线读取、无销项分支）。
- 替代（一次性改完全部文件）：改动面不可控（7 个大文件 + 可能扩散到全库），否决；
  沿用 `milestone-cross-family-pojo-ownership` 的 M1-1~M1-7 分批先例。
- S1 先出 `--report` 全量真红清单再排批次；每个子 change 独立跑第 17 步、`--self-test`、
  定向测试与全 19 步，单独本地 commit（不 push）。

### D4 收口形态沿用 dao 具名入口，SHALL NOT 改契约 / 移包

- `scene-server/process/` 的 `ProcessService` 与 `scope_of()` 判 process 一致；
  改 `implements` 或移包只会新增契约作用域错位，规则 7 与第 14 步基线均不允许新增条目。
- 调用点按 M1-4 D2 既定形态替换为 `scene-server/.../process/dao/` 下已有
  `Process*QueryDao` / `Process*WriteDao` 的具名入口；新增入口 SHALL 是**实例方法**
  （这些 dao 已由 `@Inject` 构造器纳入编译期 DI 图，S-34 已消除静态入口），
  SHALL NOT 声明 `static` 方法（第 19 步纯全量硬门禁），SHALL NOT 接受函数式参数（P4 / A10）。
- `joinBattle` 老玩家分支的 6 处 setter / getter 与 `battle.getPlayerInfos()` 按同样形态收口，
  `existing` 的取得改由 dao 具名入口承担，service 只传主键与不可变值。
- 不新增 Java 顶层类型：本轮只扩展 `scene-server/.../process/dao/` 下已有 dao 文件；
  若某批确需新 dao，落点仍是该目录并声明恰好一个 `ProcessDao` 契约（4.2 落点规则）。

### D5 子 change 序列（里程碑 → 子 change）

| 序 | 子 change | 内容 |
|---|---|---|
| S1 | `enforce-x3-lexical-precision` | D1/D2 判据、三类具名真红、`CrossFamilyPojoAccessContractTest` 与源码锁、临时基线回添、第 17 步接线与执行点订正 |
| S2 | `close-x3-exposed-batch-a` | 前 3 个大文件 + `joinBattle` 老玩家分支（S26 验收项） |
| S3 | `close-x3-exposed-batch-b` | 后 4 个大文件 |
| S4 | `close-x3-exposed-batch-c` | 其余暴露文件 |
| S5 | `finalize-x3-semantic-closure` | 基线清零删除、转纯全量硬门禁、同步主 spec 与六处执行点、归档本里程碑 |

本里程碑之外的后续 change：`semanticize-process-query-daos`（把透传首参改为按主键具名入口
与不可变快照），方向写进 S5 的归档说明，SHALL NOT 静默放过。

## Risks / Trade-offs

- [词法保守检测仍可能漏报新形态] → 每批实证复核 `--report` 清单，新增形态 SHALL 补具名真红并同步脚本，
  SHALL NOT 放宽门禁（§3.3）。
- [修复后真红面可能远超 22 处] → S1 出全量清单后再定 S2~S4 批次边界，基线只减不增、不追加新违规文件放行。
- [临时回添基线与既有纯全量硬门禁形态冲突] → delta spec MODIFIED 订正 S20 + 语义锁同步，收官删除；
  SHALL NOT 保留可扩充基线读取分支。
- [dao 方法签名 / 判据函数返回值变化属 P1 / P6 结构变更] → 发布 SHALL 走停服更新，不作 hotfix patch；
  由 `check_hotswap_structural_diff.py --patch-mode` 与 `hotswap-reviewer` 复核。
- [透传首参形态未改，语义差距仍在] → 显式 Non-Goal + 后续 change 登记，不把「门禁绿」写成「语义已闭环」。

## Migration Plan

S1 修判据并出真红清单 → 回添只减不增基线 → S2~S4 逐文件收口并销项 →
S5 基线清零删除、转 `mode=full`、同步主 spec 与六处执行点 → 归档本里程碑。
回滚按子 change 单独 revert 本地 commit（不 push）；每批以 `check_all.py` 全 19 步、
`--self-test` 与定向 `mvn -pl scene-server -Dtest=... test` 作为准入门槛。
纯 Java 架构门禁与收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
不适用知识库回写。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查项 1-19 逐条走查：

1. SRP：判据脚本按「变量解析 / 访问器推导 / 基线评估」分离，不改业务类职责，满足。
2. OCP：以新增具名真红与判据精确化扩展，不改 X1/X2 口径、不扩豁免清单，满足。
3. LSP：不新增继承 / 子类替换关系，不适用。
4. DIP：上层只依赖 dao 具名入口窄接口，不改契约声明，满足。
5. ISP：不新增契约方法，满足。
6. LoD：收口后上层不再跨族碰 pojo，减少跨层访问，满足。
7. CARP：不新增继承，不适用。
8. A1：不改 `BattleSession`，不适用。
9. A2：不新增业务单例、不出现手写 `new` 四层实例、不引入 Spring 注解 / `getInstance()`，
   dao 实例仍由编译期 DI 图 `@Inject` 构造，装配期构造注入属 D1 例外，满足。
10. A3：不起虚拟线程，不适用。
11. A4：不为判据 / 配置缺失加静态兜底或静默降级，满足。
12. A5：不触碰消息路由 `(namespace, msgId)`，不适用。
13. A6：无 C++ 移植语义改动，不照抄无调用点死代码，满足。
14. A7：不改 battle 内 ID，不适用。
15. A8：不改线格式，不适用。
16. A9：只读外部源码零改动，满足。
17. A10：不新增 Java 顶层类型；若新增 dao 文件仍一文件一主体、禁 lambda / 匿名类 / switch，满足。
18. A10：判据返回形态与 dao 签名变化属 P1 / P6 结构变更，已在 Impact 与 Risks 标注，
   发布走停服更新、不作 patch，满足。
19. A10 / 4.1.2：不改 `static final` 常量、不新增带四层后缀却无契约的类、类名后缀与层次一致、
   不写无序列化语义的 `transient`、不出现实体 setter 调用（J7）、不注入业务 `*Utils`（J8）、
   不新增 `BattleSession` 根对象字段（J9），满足。

补充：第 15 步 P1-P4（Process* 调用级单向、pojo 只经 dao 具名入口、Lombok 贫血、
dao 签名不带函数式参数，装配期构造注入为 D1 例外）、第 17 步 X1-X3（dao 不返回 pojo、
上层不构造 / 持有 / 写 pojo、不碰异族 pojo）、第 18 步单轨（无手写 `new` 构造边）、
第 19 步禁 static 层方法、第 12 步规模规范，均由各子 change 的验证步骤逐项复核。

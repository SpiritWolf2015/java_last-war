# Design

## Context

M1-1 的 X2 基线实测 101 文件 / 564 处。按词法形态逐条分类：
386 处方法内局部变量声明（同族只读 getter 数据流，规则 4.2.3 明确合法）、
19 处类级字段持有 pojo、63 处 `new` 本族 pojo、89 处对本族 pojo 接收者调用状态变更方法。
`63 + 89 = 152` 且恰好分布在 38 文件，与里程碑 A D3 表 M1-3「X2 38 文件 152 处」
逐字吻合，证明 D3 原口径就是「写入」而非「声明」。

`new` 的类型分布：`Vector3` 25 / `Position` 22 / `ServerConfig` 6 / `StartupArgs` 2 /
其余 8 个值对象各 1；mutator 的接收者分布：`Hero` 24 / `BattleUserInfo` 19 /
`PassiveSkillConfig` 12 / `PassiveEffectConfig` 8 / `BattleInfo` 6 / `GameObject` 6 /
其余 6 类各 1~3。

既有合规形态是 `GameUnitWriteDao`（`InBattleDao`，静态具名 `setXxx(GameUnit unit, v)`
入口，service 静态调用），J7 / P2 / X2 都只拦 controller / service 源码里的 setter，
dao 内部构造 / 持有 / 更新 pojo 合法。M1-2 已把 X1 精确化为「异族返回」，
本批同族值对象工厂返回同族 pojo 不触发 X1。

## Decisions

### D1 X2 判据精确化（恢复 D3 原口径）

`analyze()` 增加花括号深度跟踪，`FIELD_RE` 命中仅在类级（depth<=1）计 X2；
`LOCAL_RE` 命中的方法内局部变量声明不再计 X2（只读数据流合法）。
`new` 本族 pojo 与 `CALL_RE` + `STATE_MUTATORS` 的状态变更调用判据一字不改，
局部变量接收者的 setter 仍报 X2，`SHALL NOT` 因此漏掉真实写入。
X1（异族返回）/ X3（跨族碰 pojo）口径不变。

### D2 值对象工厂与具名写入口形态

- 新增 dao 类按「值对象工厂」与「按 pojo 分组的具名更新」拆分，
  每个类恰好声明一个契约（`InBattleDao` / `ProcessDao`）、`@BattleScope` + `@Inject`
  空构造器，方法为 `public static`，与 `GameUnitWriteDao` 同构。
- 工厂 dao 的 `public` 方法返回同族 pojo，按 M1-2 D1 属合法同族数据源形态，
  SHALL NOT 改成基本类型或自造快照（A6）。
- 写入 dao 的具名入口只做「计算值 → setter」或裸 setter，边界约束（`Math.max` 等）
  留在原 service 算法内，SHALL NOT 顺手改业务语义。
- 调用点替换后 service 里出现 `<Dao>.<method>(` 形态，`CALL_RE` 按变量名类型查
  `pojos` 不命中，不新增 X2 / X3；新 dao 不被 `new`，第 18 步 DI 基线不变。

### D3 批次

1. 判据精确化 + 具名真红 + 规则 / 语义锁 / 执行点口径同步 + 基线重算。
2. 63 处 `new` 收口（值对象工厂 dao + ProcessPojo 工厂入口）。
3. 89 处状态变更调用收口（按 pojo 分组的写入 dao）。
4. X2 写入类基线条目销零，剩余 19 处类字段留后续子批 `close-upper-layer-pojo-field`。

### D4 Risks / Trade-offs

- 词法静态检测是保守的，深度跟踪非完整 Java 解析器；误报 SHALL 补例外并同步脚本，
  SHALL NOT 放宽门禁。
- 19 处类字段涉及 `@BattleScope` 运行态与 DI 图，本批不动，
  SHALL NOT 靠改契约声明或移包绕过（规则 4.2.3 作用域约束）。
- 新增 dao 为纯静态入口类，SHALL NOT 由 `new` 产生、SHALL NOT 手写装配。

## Architecture Principles Compliance

1. A2 依赖方向：写入经 dao 具名入口，controller / service 不碰 pojo 状态，满足。
2. A4 单一职责：工厂与写入按 pojo 分组独立成类，满足。
3. A6：不引入函数式参数、不造值对象快照绕过，满足。
4. A9 / A10：新脚本为 Python；Java 侧一文件一主体、禁 lambda / 匿名类 / switch。
5. 检查项一至二十五按 `openspec/architecture-principles.md` 走查，判据口径由具名真红锁定。

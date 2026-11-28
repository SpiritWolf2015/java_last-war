# Tasks：audit-di-contract-handwritten-new-gaps（评估 + 实施）

第 0-1 章为已完成的只读评估；第 2 章经用户 2026-11-28 裁定启动实施，
`.openspec.yaml` 的 `skip_specs: true` 已移除并补 spec delta。评估阶段
「SHALL NOT 改脚本 / 补契约 / 扩 allowlist」的约束仅适用第 0-1 章，
实施阶段的边界见文末「约束」与 `design.md` 实施态订正。

## 0. 全库实证（本轮完成）

- [x] 0.1 扫描 8 个模块 69 个装配类文件，剔除注释后提取 `new Xxx(` 类型 335 个。
- [x] 0.2 与 `check_di_contract_coverage.py` 的 89 个构造点对比，产出四象限分类：
  A `NOT_A_POINT` 无契约 187、B `NOT_A_POINT` 有契约 52、
  C `POINT` 无契约 32（全在 allowlist）、D compliant 11。
- [x] 0.3 统计 A 类按模块分布：`scene-server` 70 / `central-server` 48 /
  `robot-client` 23 / `common` 17 / `gate-server` 9 / `login-server` 8 /
  `balance-server` 7 / `all-in-one` 5。
- [x] 0.4 复核门禁逻辑：构造点只认 4 类 Dagger 锚点（`:96-137`）、
  `scope` 用 `"/battle/"` 子串（`:119-120`）、violating 报法（`:247-257`）、
  STALE 销项（`:259-267`）。
- [x] 0.5 复核 allowlist 现状 57 条、`check_all.py` 第 4 步
  `points=89 compliant=21 exempt=11 violations=0 stale=0`。

## 1. 评估结论（本轮完成）

- [x] 1.1 判定「直接把装配类 `new` 纳入构造点」不可行：会新增约 187 个
  violating 点，规则禁止新增 allowlist 条目，且混入大量 handler / POJO /
  task / 第三方对象。
- [x] 1.2 登记 `scope` 口径缺陷：`central-server/.../battle/` 业务包会被
  误判为战斗级；数十个路径含 `/battle/` 的类型受影响。
- [x] 1.3 给出治理路径：判据先行 → 修 `scope` → 按模块分批补契约 →
  allowlist STALE 销项 → 门禁自身单测。

## 2. 后续实施（2026-11-28 用户裁定启动，已全部完成）

- [x] 2.1 定义「哪些 `new` 算 DI 构造点」的可枚举判据，并在
  `check_di_contract_coverage.py` 实现；SHALL NOT 放宽既有判据。
  **已完成**：`NEW_EXPR_RE` + `BUSINESS_SUFFIXES` / `NON_DI_SUFFIXES` /
  `ASSEMBLY_FILE_MARKERS`，只纳入装配类里 `new` 出的 service / dao / registry /
  manager / facade / repository / coordinator 业务对象；实测纳入 87 类、排除 248 类。
- [x] 2.2 修 `scope` 判定：按模块 + 包路径或显式作用域反推，
  SHALL NOT 用 `/battle/` 子串。
  **已完成**：新增 `scope_of(rel)`，仅 `scene-server` 的 `sceneserver/battle/`
  业务包判战斗内，`central-server/.../battle/` 业务域包判进程级；Dagger 锚点
  按锚点文件路径、手写 new 按被构造类型业务包反推。另补
  `inherited-layer-contract` 与 `battle-state-facade` 两项可枚举豁免
  （前者避免继承契约基类的子类重复声明，后者按 `BattleSession拆分开发规则.md`
  职责白名单豁免战斗状态中心）。
- [x] 2.3 为门禁脚本补单元测试（迷你仓库 fixture）：手写 new 被捕获、
  `scope` 不误判、STALE 销项三个场景。
  **已完成**：`--self-test` **8 CASE**（另含非 DI 对象排除 / 继承豁免 /
  facade 豁免 / 声明契约后合规），真实运行自动先跑自测；
  `DiContractCoverageContractTest` S2 断言同步订正为「allowlist 只缩不增」。
- [x] 2.4 子批 A：`central-server` 48 个 A 类逐类定契约并补齐，
  单独跑 `check_all.py` 第 4 步与全量回归，单独本地 commit（不 push）。
  **已完成**：按判据筛后补 **31 个** DI 构造对象契约声明，本地 commit
  `14548751`；spotless / `CentralServerLayerContractTest` / checkstyle 全绿。
- [x] 2.5 子批 B：`scene-server` 70 个 A 类，区分战斗内 vs 进程级后逐类补齐，
  单独验证与单独本地 commit。
  **已完成**：补 **50 个**（按职责分 Controller / Service / Dao，
  族按 scope 取 `InBattle*` / `Process*`）；`BattleLayerContractTest` 40 例 +
  `ProcessLayerContractTest` 4 例全绿；修 `ProcessLayerContractTest` 的
  可选依赖反射兜底（scene-server 刻意排除 Caffeine / SQLite）。
- [x] 2.6 子批 C：其余 6 个模块（`robot-client` 23 / `common` 17 /
  `gate-server` 9 / `login-server` 8 / `balance-server` 7 / `all-in-one` 5），
  逐批验证与提交。
  **已完成**：按判据筛后补 **15 个**，全库 `mvn clean test` BUILD SUCCESS。
- [x] 2.7 每批同步 allowlist STALE 销项；SHALL NOT 向
  `di_contract_allowlist.txt` 新增放行条目。
  **已完成**：`57 → 47（A）→ 8（B）→ 0（C）`，全程只删不加；
  门禁 `allowlisted=0 violations=0 stale=0`。
- [x] 2.8 实施完成后按 `移植文档沉淀规则.md` 第 4 节在归档说明注明
  「无 C++ 语义变更，不同步对应服务器知识库」。
  **已完成**：见 `design.md` 文档沉淀声明与本次 commit 说明；本 change 全程
  为门禁判据、契约声明与 CI 配置治理，不产生 C++ 语义移植结论。

## 验证步骤（评估阶段，只读）

```bash
# 复现实测数据（本轮使用的临时脚本已删除，结论见 design.md）
python scripts/ci/check_di_contract_coverage.py --report
python scripts/ci/check_all.py
openspec validate --changes
```

## 约束

- 评估阶段 SHALL NOT 修改任何 Java 生产代码 / 测试代码 / CI 脚本 / allowlist；
  实施阶段允许改门禁脚本、给 DI 构造对象补契约声明、allowlist STALE 销项，
  但 SHALL NOT 通过新增 allowlist 条目放行新增违规构造点。
- 后续实施 SHALL 分多个子批，每批独立验证、单独本地 commit（不 push），
  SHALL NOT 一次性全库重写。
- SHALL NOT 通过新增 allowlist 条目放行新增违规构造点（见
  `禁止手写进程级单例.md` §6）。
- C++ 与 Unity 目录只读，SHALL NOT 写入；无 C++ 语义变更。

## 实施验证证据（2026-11-28，基线 commit `b57fea5e` + 子批 A `14548751`）

| 命令 | 退出码 | 结果 |
|---|---|---|
| `python scripts/ci/check_di_contract_coverage.py --self-test` | 0 | **8 CASE** 全 OK |
| `python scripts/ci/check_di_contract_coverage.py` | 0 | `points=153 compliant=135 exempt=18 allowlisted=0 violations=0 stale=0` |
| `python scripts/ci/check_all.py` | 0 | **10 步 ALL CHECKS PASSED**（第 4 步 `allowlisted=0`） |
| `mvn clean test -fae` | 0 | 全库 BUILD SUCCESS |
| `openspec validate --changes` | 0 | 3 passed / 0 failed |
| `openspec validate --specs` | 0 | 135 passed / 0 failed |
| `git diff --check` | 0 | 无空白错误 |

真红实证（`.di_red.py`，临时脚本收尾删除）：5 个破坏点各自 `exit=1`
——关掉手写 new 判据 → `NEW_CAPTURED` FAIL、`scope` 回退 `/battle/` 子串 →
`SCOPE_NOT_MISJUDGED` FAIL、去掉继承豁免 → `INHERITED_EXEMPT` FAIL、
去掉 facade 豁免 → `BATTLE_FACADE_EXEMPT` FAIL、注入不存在的 allowlist
条目 → `STALE` exit 1；字节级恢复后自测 + 全量门禁 GREEN，
`DI_RED_SUMMARY cases=6 failed=0`。

边界实证：

- `di_contract_allowlist.txt` **57 → 0**，全程只删不加，未新增任何放行条目。
- 102 个 violating 全数收敛：绝大多数按职责补契约声明；6 个
  `*GlobalActorRuntime` 因继承 `ProcessGlobalActorRuntime` 判
  `inherited-layer-contract` 豁免，`BattleSession` 按 facade 职责白名单豁免
  并恢复源码未改。
- `check_hotswap_shape.py` 全量 1244 文件 0 违规；第 6 步结构 diff 默认
  report 模式，新增 `implements` 属停服更新范畴。
- 归档 `openspec/changes/archive/` 0 改动；C++ / Unity 目录全程只读。
- 上述 `.di_*.py` 与 `.di_*.log` 为一次性临时脚本 / 日志，验证后删除，
  不进仓库；证据以本段记录与 `git status` 文件清单为准。

# Proposal

## Why

被跨契约族注入的进程级只读对象（如 `GridNavMap`）只给字段加 `final` 并不足以构成"发布后只读"——字段仍是裸数组，构造期传入的数组引用可被别名改写；而现有 13 步 CI 门禁没有任何一条比较"字段 / 构造参数类型的契约族作用域"与"持有者自身契约族作用域"，因此这类跨作用域依赖既没有被判定合法、也没有被判定违规。实测全库有 142 处跨族 DI 引用、44 个目标类型，却没有清单可供分批收口。本 change 把"跨作用域共享即须发布后只读，否则走 command 通道"变成可判定门禁，并给出存量清单与收口基线。

## What Changes

- 把进程级只读快照类型的裸数组字段替换为 JDK 不可变集合，并在构造期做防御性拷贝，使"发布后只读"在结构上成立而非仅靠 `final` 修饰。
- 新增全量静态门禁：扫描三套四层契约族之间的字段与构造参数跨族引用，检出被引用目标是否仍持有裸数组或非不可变集合，接入 `check_all.py`，并提供 `--report` 全量清单与 `--self-test` 真红自测。
- 新增只减不增基线：按目标类型登记 142 处存量跨族依赖，`REFS_INCREASE` / `STALE` / 只读化销项强制逐批收缩到 0；规范条款同步落到规则文档、`openspec/config.yaml`、评审工作流与 agent 检查表。
- 产出当前仓库跨作用域依赖注入调用的完整统计与分类清单，标明哪些属于"进程级只读快照"（本轮收口）、哪些属于"battle owner 线程独占的可写运行态"（不适用不可变化，须在清单中显式区分）。
- **BREAKING**（仅对补丁发布）：`GridNavMap` 的字段类型与构造器签名发生变化，属 P1 结构变更，须走停服更新而非 JVM 热更 patch；日常开发不受限。

## Capabilities

### New Capabilities

- `cross-scope-di-immutability`: 跨契约族 DI 依赖的可判定契约——被跨族引用的目标类型 SHALL 为发布后只读或经 command 通道访问；门禁 SHALL 全量检出裸数组 / 非不可变集合目标，存量 SHALL 由只减不增基线登记并逐批销项，且 SHALL 有强制执行点与真红自测。

### Modified Capabilities

（无。现有 `thread-ownership-no-lock` / `layer-hygiene` / `di-contract-coverage` / `cross-thread-dispatch-only` 的 requirement 文本均不改动：本 change 新增的是独立的跨族依赖判据，不改变既有判据的可观察行为。）

## Impact

- 触及 A1（线程边界与职责边界不得下沉）、A10（一文件一主体与热更友好源码形态）与 `线程归属与零额外加锁规则` 规则 2「跨线程只投递不可变命令或快照」：把"快照"从口头约定变成结构性判据。
- 触及 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2 / 4.2 的三套契约族互斥与四层单向依赖：新增判据只做交叉校验，不放宽任何既有 J1~J9 判据。
- 改动面：`scene-server` 的 `move/astar` 包、`MapFileNavMapLoader` / `GridNavMapFactory`、相关定向测试；`scripts/ci/` 新增脚本与基线、`check_all.py` 步骤编号；规则文档与评审执行点配置。
- 不触及 `BattleSession`、不改协议与线格式、不新增 Spring 容器注解、不扩任何既有 allowlist 的用途。
- 与 `thread_ownership_contract_scope_allowlist.txt` 的 27 条契约作用域错位存量不冲突：本 change 只新增判据与基线，不顺手销项其它基线的条目。

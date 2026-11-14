## Context

改动对象是 `openspec/config.yaml` 自身，属于工作流配置的元改动。落点评估过三种：`context`（会注入所有产物与 apply）、`.codebuddy/rules/` 新建文档、以及 `rules.tasks`（注入 tasks.md 生成）。

## Decisions

### D1：落在 `rules.tasks`，不新建 skill、不改 test-backfiller

三条约束的作用对象都是 **tasks.md 的内容**：场景映射、测试任务的验红说明、验证项的记录字段。`rules` 是 artifact-specific，由 `openspec instructions <artifact>` 注入对应产物生成；`openspec-apply-change` 阶段会读取 contextFiles（含 tasks.md），因此约束可经 tasks.md 传导到实现。放 `context` 会污染所有产物的 prompt；新建文档则没有执行点（项目已有「文档类约束必须有强制执行点」的教训）。

本次按用户指定「落地到 config.yaml」收窄范围，未同步修改 `test-backfiller.md`；B 通过要求 tasks.md 写明验红方式间接约束测试回填阶段。

### D2：C 采用改写而非新增

原第 3 条已要求「Include verification steps (targeted mvn -pl <module> -Dtest=XxxTest) and note that JDK 21 must be exported first」。C 的信息是同一主题的升级，新增一条会形成两条相近约束、生成时互相打架。因此改写成一条，保留原有要点（定向命令、JDK 21 前置）并追加证据字段与留白要求。

### D3：不引入 TDD 时序，只保留 TDD 里最值钱的部分

项目是 C++→Java 移植，正确性判据是只读 C++ 原件；强制 RED-first 会把对 C++ 的错误理解固化成绿色测试。但「改坏代码验红」这一手段项目已自发使用（`fix-objguid-sign-bit-overflow/tasks.md:20` 的 4.3），所以 B 把它从个案提升为规则，而不改变 test-after 的总体时序。

### D4：B 引用具体先例

规则文本直接点名 `fix-objguid-sign-bit-overflow task 4.3`，让生成 tasks.md 的 AI 有可照抄的样例，而不是抽象要求「证明测试有效」。

## Verification

- `openspec instructions tasks --change fix-objguid-sign-bit-overflow --json` 返回 6 条 rules，三条新增/改写全部命中（输出含 `Every #### Scenario:` / `genuinely red` / `exit code`）。
- `git diff --check` 通过；`python` 实测 CR 0 / LF 98、末尾单换行；`git diff --stat` 仅 1 文件 16+/2-。
- 未跑 mvn：只改配置文件，不涉及 Java 代码。

## Risks / Boundaries

- 存量活动 change 的 tasks.md 不会自动补齐，下次动到时才生效；本 change 不批量回填。
- `rules.tasks` 不直接注入 apply 的 prompt，依赖 tasks.md 作为传导载体；若未来 apply 不再读取 tasks.md，需重新评估执行点。
- 纯工作流配置改动，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节**不适用** `SceneServerAnalysis` 回写。

## 1. 定稿与落地（已于 8c86c066 完成）

- [x] 1.1 实测评估结论：SDD+TDD 结合方案中值得参考的是需求↔测试追踪链、反向验红、证据锚点；不引入 Superpowers / 双清单 / 全盘 RED-first
- [x] 1.2 在 `openspec/config.yaml` 的 `rules.tasks` 新增 A（追踪链）、B（反向验红）两条
- [x] 1.3 改写原 verification 条目为 C（证据锚点），保留定向命令与 JDK 21 前置要求
- [x] 1.4 本地 commit `8c86c066`（未 push，由用户推送）

## 2. 追踪链验收（Requirement 1）

- [x] 2.1 对应「生成 tasks 时注入追踪链规则」：`openspec instructions tasks --change fix-objguid-sign-bit-overflow --json` 输出 6 条 rules，命中 `Every #### Scenario:`
- [x] 2.2 对应「场景与测试可双向追溯」：本 change 的 7 个 Scenario 在 §2 / §3 / §4 均有具名验收项，按需求标题分组

## 3. 验红验收（Requirement 2）

- [x] 3.1 对应「生成 tasks 时注入验红规则」：CLI 输出命中 `genuinely red`，规则文本含先例 `fix-objguid-sign-bit-overflow task 4.3`
- [x] 3.2 对应「假绿测试不被接受」：B 规则明写「在旧/损坏行为上同样通过则不算有效」；项目既往复盘 `align-cpp-recreate-match-on-orphan`（tasks 2.1 已勾选但生产入口未改、单测全绿）作为反面例证登记在 proposal

## 4. 证据锚点验收（Requirement 3）

- [x] 4.1 对应「生成 tasks 时注入证据锚点规则」：CLI 输出命中 `exit code`，规则文本含 command / exit code / test case count / commit hash
- [x] 4.2 对应「验证基于同一次提交」：C 规则明写全量 `mvn test` 与定向测试须基于同一次提交
- [x] 4.3 对应「不可测项留白」：C 规则明写不可测项保持未勾选并注明原因；本 change 未跑 mvn，在 §5 注明原因

## 5. 验证记录（证据锚点）

- 命令：`openspec instructions tasks --change fix-objguid-sign-bit-overflow --json`（纯配置改动，未跑 mvn，故无 JDK 21 前置步骤）
- 退出码：0；注入 rules：6 条；命中新增/改写规则：3 条
- `git diff --check`：通过（无输出）；`git diff --stat`：`openspec/config.yaml | 18 ++++++++++++++++--`，1 file changed, 16 insertions(+), 2 deletions(-)
- 行尾实测：`python -c` 统计 CR 0 / LF 98，末尾单换行，无行尾空白
- 被测代码树 commit：`8c86c066`
- 未覆盖及原因：无 mvn 构建/测试（本次仅改配置文件，不涉及 Java 代码）；Unity 客户端实测不适用
- 归档说明：纯工作流配置改动，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节**不适用** `SceneServerAnalysis` 回写

## 6. 归档与提交

- [x] 6.1 `openspec validate --strict` 通过（输出 `Change 'add-task-artifact-verification-rules' is valid`；`status` 4/4 artifacts complete）
- [x] 6.2 `openspec archive -y` 完成：`Task status: 12/14 tasks`（归档时 6.2/6.3 尚未回填，属预期）、`Specs to update: task-artifact-verification-rules: create`、+3 added / ~0 / -0；归档为 `2026-11-14-add-task-artifact-verification-rules`；已修正主 spec 的 TBD Purpose
- [x] 6.3 本地 commit（不 push，由用户推送）；本条提交即补档记录的本地 commit，hash 见 `git log`

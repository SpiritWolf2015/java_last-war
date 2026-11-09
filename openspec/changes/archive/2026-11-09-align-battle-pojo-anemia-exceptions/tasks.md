## 1. 定稿（本轮）

- [x] 1.1 实测两份清单：19 项 / 3 类 + 24 项 / 7 类 = 43 项 / 10 类，按形态归为纯值计算 / 状态刷新等 / 对象复制三类
- [x] 1.2 实测 design D1 / D13 已逐项论证例外，主 spec req1 未同步；契约测试两条防腐化断言零失效零冗余
- [x] 1.3 核实 `fix-battle-spec-purpose-sections` 先例（不建 MODIFIED delta）、`config.yaml` 不编码类名规则、目标主 spec 纯 LF
- [x] 1.4 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（本轮）

- [x] 2.1 由 tasks 直接改 `openspec/specs/battle-pojo-anemia/spec.md` req1 正文：单行末尾补「按类显式登记原语视为访问器等价形态」例外句；其余正文原样保留
- [x] 2.2 在 req1 的 scenario 列表末尾追加 1 个 scenario，写明「已登记 vs 未登记」边界；其余 requirement / scenario 文本与数量原样保留
- [x] 2.3 复核主 spec 行尾仍纯 LF、UTF-8 无 BOM

## 3. 验证（本轮，纯 spec 文档按先例不跑 mvn）

- [x] 3.1 `openspec validate --strict` / `--changes` / `--specs` 全通过
- [x] 3.2 复核 req1 scenario 数 3→4、另两条 requirement 与其 scenario 数量 / 文本不变、无重编号
- [x] 3.3 `git diff --check` 干净、主 spec 纯 LF、无临时文件残留
- [x] 3.4 全库确认 Java 代码 / 两份清单 / 契约测试断言零改动

## 4. 归档与提交（本轮）

- [x] 4.1 tasks 全勾选 + 验证记录回填
- [x] 4.2 `openspec archive` 同步 `battle-pojo-primitive-exceptions` 主 spec，修正归档生成的 TBD Purpose
- [x] 4.3 `openspec validate` 复核、本地 commit（不 push）；归档说明注明「纯 spec 文档对齐、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」

（实施后回填：各命令结果、diff 统计、requirement / scenario 复核数、commit hash）

### 验证记录（2026-11-09）

- 前置实测（1.x）：两份清单合计 **43 项 / 10 类**（`D1_ALLOWED_METHODS` 19 项 / 3 类、

  `VALUE_OBJECT_PRIMITIVES` 24 项 / 7 类），按形态归为纯值计算约 24 项、状态刷新 /

  容器增删 / 事件通知约 17 项、对象复制 2 项；契约测试两条防腐化断言零失效零冗余；

  `2026-11-07-battle-pojo-anemia/design.md` D1/D13 已逐项论证例外、`:741` 明写

  「登记名单不得放宽」，但主 spec req1 未承认，形成 design 已定稿 vs spec 未同步的张力。

- 实施（2.x）：`openspec/specs/battle-pojo-anemia/spec.md` **1 文件 / 7 增 1 删**，纯 LF

  （CR=0 / LF=73）；req1 正文保持**单行**，末尾补「按类显式登记且由契约静态断言守卫的

  状态刷新 / 事件通知 / 容器增删 / 值对象原语 / 对象复制 SHALL 视为访问器等价形态」例外句；

  req1 scenario 列表末尾追加 1 个 scenario，写明「已登记 vs 未登记」边界（未登记方法仍按

  既有「简单状态变更也计入业务逻辑」判为业务方法、必须迁出），与既有 scenario 不冲突。

  零语义变更按 `fix-battle-spec-purpose-sections` 先例**不建 MODIFIED delta**，由 tasks 直接改文件。

- 验证（3.x，纯 spec 文档按先例不跑 mvn）：

  `openspec validate align-battle-pojo-anemia-exceptions --strict` → valid；

  `--changes` **14 / 0**、`--specs` **88 / 0**；

  主 spec Requirement **3 个不变**（标题逐一复核）、Scenario **9 → 10**、req1 正文单行、

  其余 requirement / scenario 文本原样保留、无重编号；`git diff --check` 干净、行尾纯 LF；

  `git status` 确认 Java 代码 / 两份清单 / 契约测试断言**零改动**、无临时文件残留。

- 归档与提交（4.x）：同步 `battle-pojo-primitive-exceptions` 主 spec、修 TBD Purpose、

  归档；见最终本地 commit（不 push，由用户推送）。

  **归档说明**：纯 spec 文档对齐、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`

  第 4 节**不适用** `SceneServerAnalysis` 回写。


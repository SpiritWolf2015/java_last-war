# Java 源文件规模规范（长期执行）

> 说明：本文件位于项目 `.codebuddy/rules/`，随项目 Git 分发。
> 用于约束本项目手写业务 Java 代码的类 / 方法规模，超过阈值必须拆分重构。

## 1. 目标与适用范围

- **目标**：给出可判定的规模红线，防止上帝类与超长方法回潮。`BattleSession` 曾在 C++
  移植过程中膨胀到 3793 行，拆分重构后又因「对外 facade 签名不变」而只增不减回到
  3047 行；靠 review 口头约定挡不住这种渐进膨胀。
- **适用范围**：`common / scene-server / gate-server / login-server / central-server /
  balance-server / robot-client / all-in-one` 八个模块 `src/main/java` 下**本项目手写**的
  `.java` 文件。
- **不适用**：`src/test`（单元测试）、`target/` 与 `generated-sources/`（protobuf /
  Dagger 等自动生成代码）、只读外部源码 `cpp_lastwar` / `unity_lastwar`、第三方库源码。

## 2. 规则（强制）

**规则 1**：单个类 SHALL NOT 超过 **2000 有效行**，单个方法 SHALL NOT 超过 **200 有效行**。
超过即由门禁报违规，SHALL 拆分重构；SHALL NOT 以加注释、加空行、调整排版或把文件塞进
基线的方式规避。

**规则 2（有效行口径）**：仅剔除**注释**（`//` 行注释、`/* */` 块注释与 Javadoc）与**空行**，
其余按代码计入。字符串 / 字符字面量 / Java 文本块内容属于代码，SHALL 计入；
`import` / `package` 行 SHALL 计入类行数。类行数按整个 `.java` 文件的有效行数统计
（A10 一文件一主体，文件即类）；方法行数按方法签名所在行到配对右括号所在行之间的有效
行数统计，含签名行与方法体右括号行。方法识别覆盖 `public` / `protected` / `private`、
包级私有与构造器，SHALL NOT 把控制语句或字段初始化误判为方法。

**规则 3（阈值边界）**：阈值是**严格大于**——2000 / 200 有效行本身合规，
2001 / 201 起报违规。

**规则 4（范围）**：门禁 SHALL 只扫 `src/main/java`；SHALL NOT 把单元测试代码、protobuf /
Dagger 等生成代码或第三方库计入。`target/` 只按「源码树之外的构建产物目录」排除，
业务包恰好命名为 `target`（如 `sceneserver/battle/target` 仇恨目标选择）是手写业务源码，
SHALL NOT 被误排除。

**规则 5（存量基线）**：存量违规 SHALL 登记在 `scripts/ci/java_size_allowlist.txt`，
条目 SHALL 只减不增——违规拆分完成或文件删除后由门禁报 `STALE` 强制销项。
SHALL NOT 通过把新违规文件加入基线来放行；新写 / 新改代码即须合规。

## 3. Why

1. **规模是上帝类的可判定信号**：326 个方法、69 个字段的类，无论单个方法多薄，都已失去
   可维护性；行数比「职责是否单一」更容易自动化判定，也更容易在 CI 里回归。
2. **口径必须可复现**：只排除注释与空行、其余全算，才能让脚本、本地与 CI 得到同一个数；
   把 import 排除或把字符串抹掉都会让阈值失去意义。
3. **规范必须有强制执行点**：本仓库多次出现「文档写了但没人执行」。因此本规范强制配套
   CI 脚本、源码语义锁、openspec 产物注入与评审维度，而不是只留一份文档。
4. **增量 ratchet 保护存量**：全量硬门禁 + 只减不增的基线，让存量违规被登记并逐批销项，
   同时保证任何新写 / 新改的代码立刻合规，不会一边清理一边新增。

## 4. How to apply

- 新写代码：保持在 2000 / 200 有效行以内；一个类承担过多能力时先按职责拆到独立类，
  一个方法过长时把分支与阶段拆成具名方法，不靠压缩排版蒙混。
- 修改存量：改动过的文件若本已超标，SHALL 顺手拆分或至少不再增加有效行数；
  SHALL NOT 把新违规追加进 `java_size_allowlist.txt`。
- 存量清理按模块 / 按文件分批，每批跑 `mvn -pl <模块> -Dtest=XxxTest test`，
  最后跑全套 `python scripts/ci/check_all.py`；基线条目随收口逐批删除，最终清零。
- 本地复现：`python scripts/ci/check_java_size.py --all`（含 10 组口径真红自测），
  或跑 `python scripts/ci/check_all.py` 第 12 步。
- 评审（MR/PR）检查项：
  1. 新增 / 修改的手写业务 Java 文件无类或方法超阈值
  2. 未把新违规加入基线，未删除基线中的有效条目
  3. 改动未把 `src/test` 或生成代码算进范围，也未把业务包 `target` 误排除

## 5. 执行点（五处，全部随仓库分发）

| 执行点 | 位置 | 作用 |
|---|---|---|
| CI 静态门禁 | `scripts/ci/check_java_size.py`（`check_all.py` 第 12 步） | 全量硬门禁 + 增量 ratchet + 口径真红自测 |
| 存量基线 | `scripts/ci/java_size_allowlist.txt` | 登记存量违规，`STALE` 强制销项 |
| 源码语义锁 | `common/src/test/java/com/gzc/just/play/last/war/common/size/JavaSizeContractTest.java` | 锁定接线、阈值、判据与 `--all` |
| 产物注入 | `openspec/config.yaml` 的 context 与 design / tasks rules | propose / apply 生成产物时自动带入约束 |
| 评审 | `.codebuddy/workflows/change-review.js` 的 java-size 维度、4 个 agent 检查表、`openspec/architecture-principles.md` 检查项 20 | 提交前 / change-review 阶段复核 |

## 6. 与现有文档关系

- `Java代码格式规范.md` 管排版与命名；本规则管规模，两者同时适用于同一文件。
- `JVM热更友好编码规范.md` 管字节码结构；本规则管行数，两者互不替代。
- `BattleSession拆分开发规则.md` 管 `BattleSession` 的职责边界（facade 化）；
  本规则给出可判定的规模红线，是它的量化补充。
- 存量登记与门禁实现由 `scripts/ci/check_java_size.py` 承载；本轮规范接入由
  `openspec/changes/2026-11-29-decouple-battle-context-implementations/` 同期落地。

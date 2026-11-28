# Design：禁止 switch 语法与存量逐批收口

## 定位

把 H3 从「按枚举常量集合推断 switch-on-enum」改为「无条件禁止一切 switch 语法」，用临时基线 + STALE 销项把 38 文件 / 59 switch 逐批收口到全库零 switch。

## 实证结论（2026-11-28，全库只读）

| 项 | 实测 |
|---|---|
| `src/main/java` 含 switch 文件 | 38 |
| switch 语句总数 | 59（箭头语法 25 / 冒号语法 34 / 疑似 switch 表达式 20） |
| case 标签 / default | 358 / 57 |
| 模块分布 | scene-server 29 文件 48 switch；central-server 6/7；common 2/3；login-server 1/1 |
| 现有 H3 报出 | **0**（判定逻辑整体失效） |
| `src/test/java` | 2 文件 / 3 switch（保持豁免） |
| `hotswap_shape_allowlist.txt` | 有效条目 0（存量已清零） |
| `check_all.py:141` | 第 5 步 `--all` 全量硬门禁 |

漏报根因：`ENUM_CASE`（`:54`）只认全大写 case 标签；`ENUM_DECL`/`ENUM_CONST`（`:59-60`）收集枚举常量残缺；判据 `all(...)`（`:191`）只要一个标签不在集合就 `continue`。规范 §3.3「真 enum-switch 不会漏报」的隐含前提（常量全大写且能被完整收集）不成立。

## 设计决策

### D1 门禁直接禁所有 switch（用户裁定）

删除 `ENUM_CASE` / `ENUM_DECL` / `ENUM_CONST` / `ENUM_CONSTANTS` / `collect_enum_constants()`；`scan()` 对 `SWITCH.finditer(cleaned)` 的每个命中无条件报 H3。不再区分 enum / int / String、不再区分箭头 / 冒号、不再区分语句 / 表达式。理由：int/String 常量 switch 编译为 `tableswitch`/`lookupswitch`，本来热更安全，但「精确区分」正是这次漏报的根源，统一禁最简单彻底，且用户明确裁定。H2 的箭头 switch 标签跳过逻辑（`switch_label_arrows`）保留，避免 `case X ->` 被重复判成 lambda。

### D2 临时基线 + 只豁免 H3 + STALE 销项

`hotswap_shape_allowlist.txt` 临时登记 38 个存量文件让门禁保持绿。改造脚本：allowlist 条目**只过滤 H3**，H1/H2 违规仍照常报（避免基线变成形态后门）；文件已无 H3 即报 `STALE` 强制销项。逐批收口后条目只减不增，最终清空为 0。

### D3 `src/test` 保持豁免

`src/test` 不进线上 JVM；`--include-test` 会把测试代码里大量 lambda / 匿名类存量一并扫出，门禁会爆。故第 5 步不带 `--include-test`，规则文档写明该豁免与理由。

### D4 分批收口（4 批，本轮全部销项到 0）

| 批次 | 范围 | 文件 / switch |
|---|---|---|
| 1 | central-server + common + login-server（小模块，先跑通流程） | 9 / 11 |
| 2 | scene-server 冒号语法配置 / 工具类 | 约 10 / 约 18 |
| 3 | scene-server 箭头 switch 表达式 / 条件动作类 | 约 10 / 约 15 |
| 4 | scene-server 战斗核心（AIController / Skill / DamageUtils / BattleService / ReportGCMsgHandler 等） | 约 9 / 约 15 |

每批只改本批文件、只销项本批基线、独立跑定向测试 + `check_hotswap_shape.py --all`、独立本地 commit。

### D5 switch 改写契约

- 冒号语法 + `break` → `if / else if / else`；`return` / `throw` 分支保持原返回；`default` → 末尾 `else`。
- fall-through（多个 `case` 共享一段）→ 合并为 `||` 条件，SHALL NOT 复制整段逻辑。
- 箭头 switch 表达式（`return switch(...)` / `int x = switch(...)`）→ 先声明结果变量，再用 `if / else if / else` 逐分支赋值，最后返回；`default ->` 落到末尾 `else`。
- `case` 块内的局部变量声明 SHALL 保持在对应分支作用域内，不引入重名冲突。
- 消息 ID 分发类长 switch（如 `ReportGCMsgHandler` 22 case）保持 `(msgId)` 唯一归属顺序，不新建第二认领者（A5）。
- SHALL NOT 顺手重构其它逻辑、SHALL NOT 改 `.proto`、SHALL NOT 改业务语义。

### D6 强制执行点同步

规范文档 H3 改写、§3.3 例外段删除、执行点表编号订正为第 5 步；4 个 agent 检查表、`change-review.js` 两个 hotswap 维度文案、`architecture-principles.md` A10 与检查项 17/18、`config.yaml` 三处 context/rules、`check_all.py` 第 5 步标题、2 条既有主 spec 的 `enum-switch` 文字，全部改为「switch 语法」。生产代码注释里「SHALL NOT 用 enum-switch」属更弱约束、不矛盾，按不扩范围保留。

### D7 真红与语义锁

- 脚本 `--self-test`：冒号 enum-switch、int 常量 switch、箭头 switch 表达式、无 switch 绿、字符串字面量不误报、lambda 仍被 H2 拦六类；`--all` 门禁先跑自测。
- 新增 `common/src/test/.../HotswapShapeContractTest.java`：锁定「H3 判据无条件报 switch、不含 ENUM_CASE/ENUM_CONSTANTS」「规则文档与 4 类注入点已同步」「全库 src/main 零 switch」「基线有效条目为 0」「自测存在」。
- 逐点真红：① 把 H3 改回枚举推断 → 自测 / 语义锁 FAIL；② 在生产源码插一个 `switch` → 门禁 FAIL；③ 从基线删一条但未收口 → 门禁 FAIL；④ 删 `--self-test` 接入 → 语义锁 FAIL；⑤ 删 config.yaml 注入 → 语义锁 FAIL；⑥ 删 check_all 第 5 步 → 语义锁 FAIL。每点字节级恢复后 GREEN。

### D8 不静默扩范围

只改 38 个含 switch 的文件与规则/注入点，SHALL NOT 顺手改其它业务代码；`openspec/changes/archive/` 历史文字冻结；`src/test` 保持豁免。

## Architecture Principles Compliance（检查表 1-18）

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及。脚本只做形态扫描；改写只动 switch 分支，不动周边业务。 |
| 2 | OCP | 触及。门禁按「词法命中即报」声明式扩展，SHALL NOT 为新形态改判定逻辑。 |
| 3 | LSP | 不涉及。无继承改写。 |
| 4 | DIP | 不涉及。无新依赖注入。 |
| 5 | ISP | 不涉及。无新接口。 |
| 6 | LoD | 满足。if-else 分支只调用原有逻辑，不新增穿透。 |
| 7 | CARP | 满足。用组合式条件分支，不引入继承。 |
| 8 | A1 BattleSession 边界 | 不涉及（本轮只改方法体内的分支形态）。 |
| 9 | A2 编译期 DI / 无 Spring | 满足。SHALL NOT 引入容器注解 / 反查。 |
| 10 | A3 VirtualExecutors | 不涉及。 |
| 11 | A4 Nacos 无兜底 | 满足。非法值分支 SHALL 显式失败，不静默降级。 |
| 12 | A5 路由唯一归属 | 触及。消息 ID 分发 if-else 链保持唯一入口与顺序，SHALL NOT 新建第二认领者。 |
| 13 | A6 完整复刻 / 无死代码 | 满足。改写保持 C++ 对齐语义，SHALL NOT 删分支或改返回值。 |
| 14 | A7 实体 GUID | 不涉及。 |
| 15 | A8 线格式冻结 | 满足。`.proto` 零改动。 |
| 16 | A9 外部源码只读 | 满足。C++ / Unity 只读。 |
| 17 | A10 一文件一主体 / 禁语法糖 | **重点**。禁所有 switch；改写 SHALL NOT 引入 lambda / 方法引用 / 匿名类 / 嵌套类型。 |
| 18 | A10 结构变更 / patch | 触及。改写方法体、新增分支属 P1，按**停服更新**发布，SHALL NOT 走热更 patch。 |

## 发布口径

停服更新。放行条件：`mvn clean test`、`check_all.py` 10 步、`openspec validate --changes/--specs`、`git diff --check`、编码 / 行尾、六点真红、全库 `src/main/java` 零 `switch`、`hotswap_shape_allowlist.txt` 有效条目 0。

## 【待确认】

- 无。本轮把 38 文件 / 59 switch 全部销项到 0，不留跨 change 遗留项；若收口中发现某个 switch 改写会改变业务语义，SHALL 当场登记并单独确认，不静默放过。

## 文档沉淀声明

本 change 是 Java 热更形态规则与 CI 门禁整改，**不涉及 C++ 语义移植**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不适用；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

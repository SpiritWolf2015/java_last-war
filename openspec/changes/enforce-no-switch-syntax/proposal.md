# Proposal：禁止 switch 语法（JVM 热更友好形态门禁整改）

## Why

`check_hotswap_shape.py` 的 H3 本意是禁止 `switch-on-enum`（`$SwitchMap$` 的 `<clinit>` 只在类加载时执行一次，patch 后新增 case 永远匹配不到）。但判据建立在两个不成立的前提上：枚举常量都是 UPPER_SNAKE_CASE、且能被完整收集。全库实测（2026-11-28）发现：

- `central-server/.../match/mgr/MatchMgr.java:255` 的 `switch (matchType)` 用的是移植自 C++ 的驼峰枚举 `EBattleMatchType`（`None/VsAI/Nomal/Tianti/Total`，`EBattleMatchType.java:10-17` 注释明确要求与 C++ 原件及客户端 `MapLoadConfig.cs` 对齐、不能改名），`case VsAI:` / `case Nomal:` 直接不入 `ENUM_CASE` 的匹配集合。
- 枚举常量收集器 `ENUM_DECL` 要求 enum body 无花括号、且 `enum 名` 后直接跟 `{`，带构造器 / 方法 / `implements` 的 enum 全部匹配失败；`ENUM_CONST` 只收全大写常量名。实证 `ENUM_CONSTANTS` size=223，但 `VsAI/Nomal/Tianti/MAGICAL/PREPARING/MATCH/SELECTING_HERO` 全部不在集合。
- 判据是 `all(label in ENUM_CONSTANTS for label in labels)`，只要一个 case 标签没被收集到，整个 switch 就 `continue` 放行，连全大写标签的真 enum-switch（`AIController.java:385`、`Skill.java:170`、`DamageUtils.java:80`）也漏。

结果：`src/main/java` **38 文件 / 59 个 switch / 358 个 case 标签，H3 报出 0 个**，门禁整体失效；2026-11-21「存量形态清零」是按有盲区的判据清零的。用户裁定：不再做枚举类型推断 / 例外集合，直接禁所有 `switch` 语法，最简单彻底。

## What Changes

- `check_hotswap_shape.py` 的 H3 改为「SHALL NOT 使用任何 `switch` 语法」（不论 enum / int / String、不论箭头 / 冒号、不论语句 / 表达式），删除 `ENUM_CASE` / `ENUM_CONSTANTS` / `collect_enum_constants` 精密判定。
- 新增 `--self-test` 真红（冒号 / 箭头 / int 常量 / 无 switch / 字符串不误报 / lambda 回归），并让 `--all` 门禁先跑自测。
- 基线 `hotswap_shape_allowlist.txt` 临时登记 38 个存量文件，且**只豁免 H3**（H1/H2 仍拦）；按模块分 4 批改成 if-else / 等值比较并逐批 STALE 销项，最终基线清空、全库 0 switch。
- 同步规则文档与强制执行点：`.codebuddy/rules/JVM热更友好编码规范.md`、4 个 agent、`.codebuddy/workflows/change-review.js`、`openspec/architecture-principles.md` 检查项 17/18、`openspec/config.yaml`、`scripts/ci/check_all.py` 第 5 步标题、2 条既有主 spec 的 `enum-switch` 文字口径。
- 新增 `HotswapShapeContractTest` 源码语义锁。
- `src/test` 保持豁免（不进线上 JVM；直接加 `--include-test` 会牵连测试代码大量 lambda / 匿名类存量，故不开），并在规则文档写明。

## Capabilities

- `hotswap-no-switch`（新）：CI 形态门禁 SHALL 禁止全部 `switch` 语法、SHALL 有临时基线 + STALE 逐批销项、SHALL 有真红与强制执行点。

## Impact

- 8 模块 `src/main/java` 共 38 文件 / 59 switch 改写为 if-else / 等值比较 / 策略分支；按**停服更新**发布（改写方法体、新增分支属 P1 结构变更，SHALL NOT 走热更 patch）。
- `.proto` 零改动；C++ / Unity 只读；无新增 Spring 注解 / `getInstance()` / 第二发号器。
- 无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`，归档说明注明理由。

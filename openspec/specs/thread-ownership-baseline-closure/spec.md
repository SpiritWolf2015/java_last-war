# thread-ownership-baseline-closure Specification

## Purpose

把「32 条线程归属基线全部按规则 3 第 1 类框架合法边界登记、不再以可销项 reason 登记、门禁判据与计数保持等价」固化为可判定的行为契约，并锁定收口结论有强制执行点。

## Requirements

### Requirement: 32 条线程归属基线 SHALL 全部按框架合法边界登记

`thread_ownership_allowlist.txt` 的 32 条条目 SHALL 全部以「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」为 `reason`，SHALL NOT 再出现「存量业务态并发保护」或「进程级注册表 / 全局单例」等待销项 reason；条数、`rel_key` / `scope` / `allowed_apis` 与门禁判据 SHALL 保持不变。

#### Scenario: S1 分类口径 SHALL 由语义锁锁定且回退为真红

- **WHEN** 逐行扫描基线的 4 个字段、复核规则 3 第 1 类框架边界定义与 §7 现状小节
- **THEN** 32 条 SHALL 全部为框架合法边界 reason，两种旧可销项 reason SHALL 零命中，条数 SHALL 为 32，`git diff` SHALL 只显示第 4 字段变化
- **AND THEN** 恢复任一条目为旧可销项 reason SHALL 令 `ThreadOwnershipBaselineClosureContractTest#s1_allBaselineEntriesShallBeFrameworkBoundaries` FAIL，字节级恢复后 GREEN

### Requirement: 规则文档口径 SHALL 与基线现状一致

`.codebuddy/rules/线程归属与零额外加锁规则.md` 规则 5 正文 SHALL 记载 87 条已收口至 32 条且剩余全为框架合法边界，SHALL 逐字保留「SHALL NOT 写成『全库已零锁』」；§7 SHALL 追加现状小节登记销项历程、reason 订正与框架收敛改写另开 change 的 follow-up。

#### Scenario: S2 文档与执行点 SHALL 同步生效

- **WHEN** 复核规则 5 正文、§7 现状小节与 `openspec/config.yaml` / `change-review.js` / 四个 agent 检查表 / `check_all.py` 第 3 步的执行点清单
- **THEN** 文档口径 SHALL 与 32 条框架边界现状一致，收口结论 SHALL 至少挂到新增语义锁与 `check_all.py` 两处可执行注入点，SHALL NOT 只留在文档里
- **AND THEN** 删掉新增语义锁的框架边界断言 SHALL 令 S1 场景失去执行点，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态

本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 改动 `src/main` 任何 Java 文件，SHALL NOT 增删基线条目、SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数；其余基线文件、5 个 `.proto` 与既有语义锁断言 SHALL 保持不变。

#### Scenario: S3 门禁与计数 SHALL 逐项复核为零变化

- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步与全库测试，复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 9 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 32 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `ThreadOwnershipBaselineClosureContractTest#s2_gatesAndCountsShallStayIntact` FAIL，字节级恢复后 GREEN

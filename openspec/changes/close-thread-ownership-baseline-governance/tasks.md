# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证基线 32 条 = 16 条框架合法边界 + 11 条「存量业务态并发保护」+ 5 条「进程级注册表」；16 条待订正 reason 的 `rel_key` / `scope` / `allowed_apis` 逐一记录。
- [x] 0.2 实证 common 9 / robot-client 7 全为框架层真实跨线程边界（Netty 连接虚拟线程、Nacos 订阅回调、心跳/重连调度线程；源文件注释逐条写明「属跨线程发布，保留 volatile」；`RobotGlobalActorRuntime` 注释明确三类执行器收敛改写留后续子批）。
- [x] 0.3 实证 `check_thread_ownership_no_lock.py` 的 `evaluate` 不读 `reason` 区分条目类型；4 处既有语义锁断言框架 reason 与 32 条计数，订正后仍 GREEN；`openspec/specs/thread-ownership-no-lock/spec.md` 无 87 条存量描述。
- [x] 0.4 基线门禁值来自批 O 最终回归：第 3 步 32 条、第 4 步 DI 283 点、第 13 步投递 8 条、第 14 步 `refs=155`；既有语义锁计数断言共 16 文件 / 28 处为 32。

## 1. 基线分类口径订正（S1 / S2）

- [x] 1.1 把 16 条的 `reason` 改为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，前三字段逐字保留，条数保持 32；`git diff` 逐行复核只有第 4 字段变化。
- [x] 1.2 `.codebuddy/rules/线程归属与零额外加锁规则.md` 规则 5 正文订正为「87 条已逐批收口至 32 条，剩余 32 条全部为规则 3 第 1 类框架合法边界」，保留「SHALL NOT 写成『全库已零锁』」；§7 末尾追加现状小节（销项历程、16 条 reason 订正、框架收敛改写另开 change、SHALL NOT 再以可销项 reason 登记）。

## 2. 执行点与门禁验证（S3）

- [x] 2.1 新增 `ThreadOwnershipBaselineClosureContractTest`（仅 `src/test`）：`#s1_allBaselineEntriesShallBeFrameworkBoundaries` 断言 32 条 reason 全为框架合法边界、两种旧 reason 零命中、条数 32；`#s2_gatesAndCountsShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 覆盖门禁判据与跨作用域门禁判据；真红验证「恢复任一旧 reason」→ S1 真红，字节级恢复后 GREEN。
- [x] 2.2 跑 `python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 32 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）与全库测试；`openspec validate close-thread-ownership-baseline-governance --strict` exit=0。

## 3. 最终回归、同步主 spec 与归档（S1 / S2 / S3）

- [x] 3.1 `git status --short` 确认未触碰 `src/main` 任何 Java 文件、其它基线文件、5 个 `.proto` 与任何门禁脚本判据；本地 commit（未 push）并记录 hash。
- [ ] 3.2 按 `openspec-sync-specs` 把 `thread-ownership-baseline-closure` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 3.3 归档说明注明「纯分类口径与规范文档收口，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「`src/main` 零改动，不触发 P1 结构变更」；change 目录移至 `openspec/changes/archive/<date>-close-thread-ownership-baseline-governance/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- common 9 条（Netty 连接 / 订阅回调 / 心跳调度线程）与 robot-client 7 条（定时调度器 / 重连 / 每机器人 5s 心跳循环）的框架线程模型收敛改写 SHALL 另开 change 论证，按规则 4 走 command 通道收口后再销项，SHALL NOT 用降级容器压住真实越界写入。
- 32 条框架合法边界按规则 3 第 1 类长期登记；`STALE` 强制销项判据继续生效，SHALL NOT 写成「全库已零锁」。

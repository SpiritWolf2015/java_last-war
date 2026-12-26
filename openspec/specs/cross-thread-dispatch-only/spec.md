# cross-thread-dispatch-only Specification

## Purpose

把「命令 / 消息投递只负责跨线程边界」固化为可判定的行为契约，并由全库 CI 门禁强制，使同一 owner 线程内的调用 SHALL 直接调用业务方法、SHALL NOT 再经命令通道绕行；新增同线程投递调用点 SHALL 在提交前被拦截。

## Requirements

### Requirement: 命令与消息投递 SHALL 只发生在跨线程边界，同线程调用 SHALL NOT 经命令通道
同一 owner 线程内的调用 SHALL 直接调用业务方法；只有发起方不在 owner 线程时 SHALL 经并发队列投递不可变命令或快照，由 owner 线程消费后写状态。SHALL NOT 出现「已在 owner 线程仍构造命令对象并投递、由投递 API 内联执行」的形态，SHALL NOT 以 `userId` 反查本场战斗根对象作为同线程调用的参数获取手段。

#### Scenario: S1 未登记的同线程投递调用点 SHALL 被门禁拦截
- **WHEN** 运行 `check_cross_thread_dispatch.py` 扫描 8 个模块 `src/main/java` 的 `submitCommand` / `offerCommand` / `executeInBattle` 调用点，并在未登记的 `battle/` 战斗级组件内新增一处投递调用
- **THEN** SHALL 报 `VIOLATION` 并以非零码退出；`check_all.py` 第 13 步 SHALL 调用该脚本，删除该步骤或把违规判据改为空实现 SHALL 令语义锁测试 FAIL，恢复后 GREEN

### Requirement: 合法跨线程入口 SHALL 由只减不增基线登记且带线程归属理由
`cross_thread_dispatch_allowlist.txt` SHALL 按「方向枚举 + 文件」逐条登记投递调用点，方向 SHALL 取自定义的作用域对集合，SHALL NOT 再用自然语言描述线程归属；只有确属进程级入口、网络线程入口或框架命令通道基础设施的投递调用点 SHALL 登记。基线条目 SHALL 只减不增：已无投递调用点的条目 SHALL 报 `STALE` 并失败，SHALL NOT 通过新增条目或抬高字段数放行新增违规；声明方向与实际作用域不符或方向重复 SHALL 报违规并失败。

#### Scenario: S2 STALE 销项与新增违规 SHALL 被强制
- **WHEN** 制造一条已无投递调用点的基线条目、把新增的同线程投递调用点追加进基线，或把某条登记的方向改成与作用域不符的取值
- **THEN** 前者 SHALL 报 `STALE` 并失败；中者 SHALL 仍报 `VIOLATION`（新增违规不接受基线豁免）；后者 SHALL 报方向不一致违规；`--self-test` 的具名真红 SHALL 覆盖这三类判据

### Requirement: 同线程投递的对外 API SHALL NOT 提供内联执行能力
命令通道的对外 API SHALL 只表达「跨线程入队」，SHALL NOT 同时提供「owner 线程内内联执行」分支，SHALL NOT 提供以本场战斗根对象为参数的转发壳供业务 service 调用；同线程语义 SHALL 由调用方直接调用业务方法表达。

#### Scenario: S3 内联分支与转发壳 SHALL 退场且行为可回归
- **WHEN** 检查命令通道对外 API 的形态，并把任一 owner 线程内的调用改回经命令通道投递
- **THEN** 对外 API SHALL 只剩纯入队语义、无内联执行分支；改回投递 SHALL 被静态门禁与语义锁测试拦截，恢复后 GREEN

### Requirement: 规则 SHALL 有强制执行点而非只留在文档
本契约 SHALL 至少挂到 `check_all.py`、`openspec/config.yaml` 的 context / rules、`.codebuddy/workflows/change-review.js` 评审维度与只读评审 agent 检查表，SHALL NOT 只留在规范文档里。

#### Scenario: S4 注入点缺失 SHALL 被检出
- **WHEN** 移除 `config.yaml` 的规则注入、删掉 `check_all.py` 第 13 步或删掉语义锁测试
- **THEN** SHALL 分别报注入点缺失 / 步骤缺失 / 语义锁失败并 FAIL；`openspec validate --changes` 与 `openspec validate --specs` SHALL 通过

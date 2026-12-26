# Spec Delta

## MODIFIED Requirements

### Requirement: 合法跨线程入口 SHALL 由只减不增基线登记且带线程归属理由

`cross_thread_dispatch_allowlist.txt` SHALL 按「方向枚举 + 文件」逐条登记投递调用点，方向 SHALL 取自定义的作用域对集合，SHALL NOT 再用自然语言描述线程归属；只有确属进程级入口、网络线程入口或框架命令通道基础设施的投递调用点 SHALL 登记。基线条目 SHALL 只减不增：已无投递调用点的条目 SHALL 报 `STALE` 并失败，SHALL NOT 通过新增条目或抬高字段数放行新增违规；声明方向与实际作用域不符或方向重复 SHALL 报违规并失败。

#### Scenario: S2 STALE 销项与新增违规 SHALL 被强制

- **WHEN** 制造一条已无投递调用点的基线条目、把新增的同线程投递调用点追加进基线，或把某条登记的方向改成与作用域不符的取值
- **THEN** 前者 SHALL 报 `STALE` 并失败；中者 SHALL 仍报 `VIOLATION`（新增违规不接受基线豁免）；后者 SHALL 报方向不一致违规；`--self-test` 的具名真红 SHALL 覆盖这三类判据

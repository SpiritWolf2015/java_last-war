# milestone-j10-cross-scope-closure（里程碑）

把第 14 步 `cross_scope_dependency_allowlist.txt` 的 45 条跨族 DI 依赖存量
按 J10 三条合规路径逐批收口：目标只读化、契约作用域对齐、command 通道收口。
本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档。

> 收官（2027-01-02）：J10-1 ~ J10-22 共 22 个子批全部归档；第 14 步基线 45 → 1，
> 仅保留 `GameUnit|11|4|owner-thread-writable` 合法登记，主 spec `cross-scope-di-immutability`
> 已同步 S14 ~ S31，全 19 步门禁与全库测试绿。

# Design

## Context

沿用 `check_process_layer_access.py` / `check_tcpsession_layer_access.py` 的词法口径：
`strip_comments` → `IMPL_RE` + `CLASS_RE` 建 `by_file` / `by_name` →
`declared_vars` 给变量名映射类型简单名 → `CALL_RE` 判定调用点。
`fam()` 把 12 个契约归为 InBattle / TcpSession / Process 三族。

| 判据 | 规则 |
|---|---|
| X1 | `*Dao` 方法声明的返回类型命中任一族 pojo ⇒ 违规（所有权外泄） |
| X2 | `*Controller` / `*Service` 声明 pojo 类型字段/局部变量、`new` 本族 pojo、对本族 pojo 接收者调用 `STATE_MUTATORS` ⇒ 违规 |
| X3 | `*Controller` / `*Service` 对**异族** pojo 接收者调用任何方法、`new` 异族 pojo ⇒ 违规 |

同族只读 getter 合法（里程碑 design D1 / 前轮 Process* D2 数据流裁定）；
dao 内部构造 / 持有 / 更新 pojo 合法（`SessionTable` 范例）；
跨族字段 / 构造参数引用仍由第 14 步与规则 7 管，本判据 SHALL NOT 重复判定。

实测存量：X1 28 处 / 17 文件、X2 152 处 / 38 文件、X3 841 处 / 22 文件，
按 `<rel_key>|<judge>|<calls>|<reason>` 登记基线。

## Goals / Non-Goals

**Goals**：门禁可判定、基线只减不增、全 17 步与全库测试保持绿。
**Non-Goals**：不改业务代码；不改三族契约声明与包路径；不把同族只读 getter 判为违规。

## Decisions

- D1 判据脚本独立成文件，SHALL NOT 改动既有第 15/16 步脚本，避免回归面扩散。
- D2 基线按「文件 + judge」计数，销项时按文件逐批下调 calls，STALE 强制销项。
- D3 `--self-test` 具名真红覆盖 X1/X2/X3 各真红与绿色对照、基线一致性五类。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足；检查项一至二十三走查不适用；
执行点六处满足「规范必须有强制执行点」。

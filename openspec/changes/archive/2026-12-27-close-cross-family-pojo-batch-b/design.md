# Design

## Context

M1-4 已建立 14 个 `ProcessXxxQueryDao`、`BattlePojoQueryDao` 与
`BattleValueFactoryDao` 工厂入口，X3 判据精确化为「pojo 及继承链上真实方法」。
本批仅按同一形态替换后 4 个大文件，SHALL NOT 改判据或 dao 目录约定。

## Decisions

### D1 复用 M1-4 承载者

调用点 `<var>.<method>(` → `<Dao>.<method>(<var>, ...)`，
`new <Pojo>(` → `BattleValueFactoryDao.<factory>(...)`；
返回异族 pojo 的方法由 `BattlePojoQueryDao`（同族 InBattleDao）承载。
新出现的 dao 方法按 javap 签名补齐，SHALL NOT 新增判据例外。

### D2 语义锁同步

被替换源码的语义锁断言 SHALL 同步为 dao 具名入口形态，保留真红能力。

## Architecture Principles Compliance

A2 / A4 / A6 / A10 满足；检查项按 `openspec/architecture-principles.md` 走查。

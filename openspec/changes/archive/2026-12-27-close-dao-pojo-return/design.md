# Design

## Context

M1-1 实测 X1 = 28 处 / 17 文件。逐条复核后分类：14 处 private 内部辅助、
12 处同族 public 数据源、2 处异族 public 外泄。
`GridNavMap`（ProcessDao）与 `UserNetRegistry`（ProcessDao）位于 `scene-server/process/`，
`scope_of()` 判 process；SHALL NOT 靠改契约声明为 InBattleDao 或移包绕过
（规则 7 SHALL NOT 新增契约作用域错位条目，里程碑 A design 已裁定）。

## Decisions

### D1 X1 判据精确化（与里程碑 A D1「跨族」定位对齐）

`X1` = dao 的 `public` / `protected` 方法返回**异族** pojo 类型。
`private` 方法与同族返回合法；dao 内部构造 / 持有 / 更新 pojo 合法（`SessionTable` 范例）。
X2 / X3 口径不变。

### D2 两处外泄收口形态

- `GridNavMap.getStaticTriBlockDir(int,int)`：全库零调用点（内部 `staticTriBlocks`
  直接读取），按 A9 删除；`TriBlockDir` 仍由 `GridNavMap` 字段持有，属第 14 步
  跨族字段引用既有基线，本轮不动。
- `UserNetRegistry.getUserNetInfo(long)`：改为按主键的具名查询入口，
  返回基本类型（`int` / `boolean`），SHALL NOT 返回 pojo 或自造值对象（A6）；
  `EnhancedBattleSessionManager` 的转发方法同步改为具名入口，
  `BattleMessageOutbound` 与相关测试按主键取 int 值。

### D3 基线

判据订正后重生成 `cross_family_pojo_access_allowlist.txt`：
X1 条目 2 文件（收口后销零），X2 / X3 条目按实测保持不变；
只减不增、STALE 强制销项的形态不变。

## Architecture Principles Compliance

A2 / A4 / A6 / A9 / A10 满足；检查项一至二十五走查不适用；
执行点沿用 M1-1 六处，判据口径由语义锁真红锁定。

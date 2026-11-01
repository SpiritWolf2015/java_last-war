## Context

本 change 记录了「技能全部放不出来」的根因诊断：CS 编码与 SS 解码两侧都不符合 C++
`SSNewSkillCfg` 的字节布局（`BOOLEAN` 1 字节 + 4 字节对齐，`sizeof = 1224`），
导致 `releaseDist` 被读成 `skillLastTime` 的位模式、`targetCate` 读成 NONE，
所有施法在距离校验与目标类型校验处静默失败。

**该根因已被后续 change 消除**：`switch-cs-ss-config-to-msgpack`（2026-10-29 归档）把
CS→SS 配置下发改为「1 字节格式版本 + msgpack map 字节串」，两侧共用下沉到 `common` 的
`S*Cfg` POJO。现状核实：

- `CsSkillCfgCodecs` **已不存在**（全库检索零命中）；
- `SkillConfigManager` 注释明确「SSNewSkillCfg → SkillConfig（**字段名即契约，不再依赖 struct 字节 offset**）」；
- `NEW_SKILL_CFG_SIZE` 常量已随之消失。

因此本 change 不再需要实施，归档为 superseded，并把「不得再回到手工 offset」固化为需求。

## Goals / Non-Goals

**Goals:**

- 关闭本 change（根因已被消除）。
- 把「配置下发按字段名、不得依赖 struct 字节 offset」写入 spec，防止回退。

**Non-Goals:**

- 不再改动 `SSNewSkillCfg` 的偏移实现（已随 msgpack 化移除）。
- 不追 `bIsConsumeSkill` / `eUseWay` / `n32TriggerRate` / `bIfCheckTarState` 的解析补齐
  ——msgpack 化后字段名即契约，这些字段若需要应作为独立需求提出。

## Decisions

**决策 1：归档而非删除。**
诊断过程（日志实证 + C++ 偏移表）具备复用价值；删除会让后来者重新踩一遍。

**决策 2：把「不得回到手工 offset」写成 spec。**
手工 offset 是这个缺陷的根源，且它 silent-fail（无日志、难排查）。用需求固化判据比注释更可靠。

## Risks / Trade-offs

- **[风险] spec 与 `cs-ss-config-sync` 已有内容重复**：
  → 缓解：本 delta 只补「字段名即契约 + 不得回到手工 offset」这一条约束，不重复 msgpack 版本与编解码细节。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 关闭一个已被消除的缺陷诊断 |
| 2 | 扩展而非修改（OCP） | 触及 | 以 ADDED 补充配置下发的判据 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 不触及 | — |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | — |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 无 C++ 语义变更（仅固化工程判据），按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明不同步 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 触及 | 维持 msgpack 0.9.8 契约，不改版本与线格式 |
| 16 | 只读外部源码（A9） | 不触及 | — |

## Migration Plan

1. 补 delta spec（ADDED：字段名即契约 + 不得回到手工 offset）。
2. 归档。
3. 回滚：无需（无代码改动）。

## Open Questions

- `bIsInstant` 在 C++ 结构体里无独立字段，Java 暂用 `bIfImpact` 判瞬发——该等价性仍需联调实测
  （msgpack 化后字段名可见，但语义等价性不变）。

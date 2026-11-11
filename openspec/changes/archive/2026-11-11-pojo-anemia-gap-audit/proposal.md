## Why

上一轮收尾报告宣称四层架构重构「闭环」，用户指出 `GameUnit#getRecentAttackerObjGuidsForAssist` 等游戏业务逻辑仍在 POJO 类里。实证确认质疑成立：该「闭环」只是我自己梳理出的候选清单（P0-1/P0-2/P1-3/P1-4/P1-5/P2-6 及后续方向）做完，是自我设限；原始目标 `battle-pojo-anemia`（POJO 真正贫血）**从未按「方法体是否含业务逻辑」验收过**。更严重的是 P1-5 的 `align-battle-pojo-anemia-exceptions` 把现状写进 spec 当「例外」承认，等于把漏的门禁制度化，而非修复它。

根因是门禁 `BattleLayerContractTest.isAccessorOrValueQuery`（:540）只按 `get`/`set`/`is`/`has`/`can` **名字前缀**判定，完全不看方法体。于是 `getRecentAttackerObjGuidsForAssist`（`GameUnit:960`，含 `synchronized`、时间窗过滤、循环、`Set` 聚合的助攻结算领域逻辑）因叫 `getXxx` 直接放行，且它**不在** `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` 任何登记里——连「例外」都算不上，是漏网。

## What Changes

- 本轮**只产全库贫血化差距盘点定稿**：按方法体特征（时间/随机源、getter 副作用、同步块、跨对象协作、重控制流、C++ 对齐分支）扫全部 45 个 `InBattlePojo` 类，剔除枚举查表 / 语言结构 / 多字段 setter / 纯字段分发等误报，产出 **28 个确定性违反 `battle-pojo-anemia` req1 的方法**清单，附全库生产/测试调用点与方法体证据。
- 定稿分批方案与验收准则（验收 SHALL 按方法体特征而非名字前缀），并如实登记之前 P1-5 口径的错误。
- 新增 capability `battle-pojo-anemia-gap-closure` 固化验收准则。**不改任何 Java 代码 / spec requirement 文本 / 门禁实现**，change 保持活动，后续实施批次继续在此推进。

## Impact

- 仅 openspec change 目录（4 个 artifacts）；production 与测试代码零改动。
- 归档后新增主 spec `battle-pojo-anemia-gap-closure`；本轮不归档。
- 纯盘点定稿、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写。

## 已完成实施批次（随每批同步）

本 change 定稿后保持活动，按 D2 分批实施，每批独立回归与本地 commit（不 push）：

批 0 门禁改造 → 1a 护盾组 / 1b summon 组 → 1c AttributeModifier 组 → 1d 控制状态组
（2.2c-0 定稿 + 2.2c-1a/1b/1c）→ 批 2 助攻/伤害记录组 → 批 3a 碰撞/Impact 组 →
批 3b 阵营组 → 批 4 掉落/随机组（口径改为删除死代码，见 design D7）→
批 5a GameObject 组（时间源去除，见 design D8）→
批 5b NPC 组（纠正盘点误报，见 design D9）→
批 5c-2 Fury 组（去冗余时间源，见 design D10）→
批 5c-1 道具槽组（静态 service 全迁 + 补门禁，见 design D11）→
批 6 仇恨策略类（重新判层为 service，见 design D12）→
**批 7 收尾归档（本批，见 design D13）**。

批 5（5a / 5b / 5c）至此全部完成。全部实施批次完成，change 归档。
各批实施细节与验证记录见 `tasks.md` 与 `design.md`；全部批次完成后才同步主 spec 并归档。

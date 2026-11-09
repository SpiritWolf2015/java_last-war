## 1. 定稿（本轮）

- [x] 1.1 承认并纠正「四层架构闭环」结论：只是自我梳理的候选清单做完，POJO 贫血化从未按方法体验收
- [x] 1.2 实证门禁根因：`isAccessorOrValueQuery`（:540）只按 `get/set/is/has/can` 前缀判定，不看方法体
- [x] 1.3 实证用户点名方法：`GameUnit.getRecentAttackerObjGuidsForAssist`（:960）含 synchronized / 时间窗 / Set 聚合，不在任何登记清单，有生产调用点 `BattleUnitEventBridgeService:317`
- [x] 1.4 实证代码内自认：`getShieldValueRaw` Javadoc 明写避开 `getShieldValue` 的系统时间副作用
- [x] 1.5 全库盘点：45 个 `InBattlePojo` 类；`GameUnit` 1923 行 / 236 方法 / 223 靠前缀过关；粗筛 62 → 确定性违反 req1 **28 个**
- [x] 1.6 逐方法附全库生产/测试调用点，剔除枚举查表 / 语言结构 / 多字段 setter / 纯字段分发误报
- [x] 1.7 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（留后续轮次，本轮不勾选、不实施）

- [ ] 2.1 批 0：落地 D1 门禁改造（按方法体特征而非前缀），让门禁报出 28 个漏网；不改生产代码
- [ ] 2.2 批 1：时间源 / 状态副作用组（isStunned 系列、getShieldValue、summon 生命期、AttributeModifier 过期）
- [ ] 2.3 批 2：伤害记录 / 助攻组（getRecentAttacker* / sumDamageTaken* / classifyHurtSourceType）
- [ ] 2.4 批 3：碰撞 / 阵营 / Impact 组（含 C++ SSNPC::GetDefalutImpactGruopID 对齐）
- [ ] 2.5 批 4：掉落 / 随机组（NPC.getDropGold/getDropExp）
- [ ] 2.6 批 5：状态机 / 槽位组（Hero / NPC / GameObject 三小组）
- [ ] 2.7 批 6：策略类 DefaultHatePolicy.getHateLevel 重新判层 / 迁移
- [ ] 2.8 批 7：门禁验收、放行清单与 `battle-pojo-anemia` 主 spec 例外口径复核、全库残留归零、全量回归、同步主 spec、归档
- [ ] 2.9 每批独立定向 / 模块全量 / 全模块回归 + 单独本地 commit（不 push）

## 3. 验证与归档（留后续）

- [ ] 3.1 全部批次完成后：全量回归、`spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate`
- [ ] 3.2 同步 `battle-pojo-anemia-gap-closure` 主 spec 并归档 change
- [ ] 3.3 归档说明注明：纯 Java 贫血化重构；若涉及 C++ 语义核对，按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`

（定稿批验证：`openspec validate --strict` valid、`--changes` / `--specs` 通过、tasks 勾选复核、行尾与 git status 复核；纯盘点定稿按 `fix-battle-spec-purpose-sections` 先例不跑 mvn。后续批次各自追加验证记录）

# Design

## Context

动机见 `proposal.md`。成对预检数据（临时改动逐字回退）：

| 组合 | 第 17 步 | 第 14 步 |
|---|---|---|
| AM+AV | 4 处（HA X3 20 / AMS X3 2 / AVS X3 5 / 工厂 X1 1） | `AttributeValue refs=1` |
| AM+AV+HA | 3 处 | `AttributeModifierService` / `AttributeValueService` 各 refs=2 |
| AM+AV+HA+V3 | 4 处 | 上述 2 个 + `Vector3 refs=3` |
| AV+HA | — | 2 个 service 目标 |

`Vector3` 会额外引入 `UnitMovementState` / `GameUnit` 的跨族字段与
`GameUnitQueryDao` X1，故本轮不纳入。

## Goals / Non-Goals

**Goals**：销项 3 条错位；第 14/17 步零违规且计数回落；全 20 步与全库测试保持绿；
沉淀「预收口 + 整簇同族化」的可复制模式。

**Non-Goals**：不销项 `Vector3` 与其余 5 条；不改 `scope_of()` 口径；
不改首参形态；不改消息 ID / 线格式 / 5 个 `.proto`；不触碰只读外部源码。

## Decisions

### D1 先预收口，后改契约

X3 判据只检「controller/service 对异族 pojo 接收者调用方法」。把 28 处
`<pojoVar>.getXxx()` 改成 `<daoVar>.queryXxx(<pojoVar>)`，接收者变成 dao，
第 17 步 X3 连锁归零；dao 具名入口内部委托 pojo 访问器是合法形态。
具名入口放在 `AttributeValueWriteDao` / `AttributeModifierWriteDao`（dao 层），
service 层只做同名转发，SHALL NOT 在 service 方法体内直接碰 pojo。

### D2 整簇同族化 + 移包

只改 3 个 pojo/service 的契约会让 `HeroAttribute` 持有 InBattle 族 service 字段，
产生 2 个无法登记的 J10 目标。把 `AttributeValueService` / `AttributeModifierService`
与两个 WriteDao 一并改 Process 族并移包到 `sceneserver/attribute/`（process 作用域），
整簇引用边同族化，J10 连锁归零且 `refs` 由 133 降到 128。

### D3 X1 的工厂迁移

`BattleValueFactoryDao implements InBattleDao`，其 `attributeValue(...)` 返回
迁移后的 `ProcessPojo` 属异族返回（X1）。唯一调用点在 `HeroAttribute`，
改由 `AttributeValueWriteDao.create`（ProcessDao 返回同族 pojo，合法）+
`AttributeValueService.createAttributeValue` 转发承接；接口与实现中的
`attributeValue` 声明删除，SHALL NOT 保留两套入口。

### D4 剩余 5 条

`Vector3` 与 `Position` / `NPC` / `Hero` / `GameUnit` 仍需「预收口 → 同族化」，
成本排序见 `align-goods-contract-scope/design.md` D2；`GameUnit`（39 处 X3）
SHALL 单独里程碑。

## Risks / Trade-offs

- [4 个类移包改变 FQN] → 全局替换 import，`mvn test-compile` 与全库测试兜底。
- [契约 / 包变化属 P6 结构变更] → 发布走停服更新、不作 hotfix patch。
- [spotless format-full 会重排变更文件] → 每批后跑 checkstyle 与
  `check_java_size.py --all`，SHALL NOT 靠排版调整规避规模门禁。

## Migration Plan

预检 → 预收口 → 整簇同族化 + 工厂迁移 → 销项基线 + 语义锁同步 →
全 20 步 + 全库测试 + `openspec validate` → 归档。
回滚按本地 commit 单独 revert（不 push）。

## Architecture Principles Compliance

1. SRP / 2. OCP / 4. DIP / 5. ISP / 6. LoD：dao 独占 pojo 访问、service 只转发，满足。
3. LSP / 7. CARP：不新增继承，不适用。
8. A1 / 10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
9. A2：实例仍由编译期 DI 图构造注入，无 Spring 注解 / `getInstance()`，满足。
11. A4 / 13. A6 / 16. A9：无静态兜底、无 C++ 语义改动、只读源码零改动，满足。
17. A10：一文件一主体形态不变，满足。
18. A10：契约 / 包变化已在 Impact 标注，停服更新，满足。
19. A10 / 4.1.2：不改常量、后缀层次、`transient`、J6~J9，满足。

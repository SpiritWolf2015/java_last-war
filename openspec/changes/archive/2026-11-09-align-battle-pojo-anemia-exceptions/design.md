## Context

四层架构拆分系列与 P1-3 已闭环。本 change 只解决 P1-5「放行清单与主 spec 口径不一致」：不动 Java 代码、不动两份登记清单、不动契约测试断言、不迁出任何方法。

### 实测：43 项登记的三类形态

| 类别 | 约数 | 代表形态 | 与 req1 现文字面的关系 |
|---|---|---|---|
| 纯值计算 / 只读值查询 | 24 | `dot` / `distance` / `normalizePermille` / `clampPermille` / `classifyHurtSourceType` | 已符合「基于自身字段的只读值查询」 |
| 状态刷新 / 容器增删 / 事件通知 | 17 | `updateShieldState` / `addQuantity` / `addListener` / 7 个 `notifyXxx` / `addBattleUser` / 原地 `normalize` | 字面触犯「会修改状态、跨对象协作」 |
| 对象复制 | 2 | `clone` | 返回新对象，不修改自身 |

- 两份清单：`D1_ALLOWED_METHODS` 19 项 / 3 类、`VALUE_OBJECT_PRIMITIVES` 24 项 / 7 类。
- 契约测试已有 `d1AllowedMethodsAreDeclaredAndNonRedundant` / `valueObjectPrimitivesAreDeclaredAndNonRedundant` 两条防腐化断言（登记项确有声明、不与访问器前缀白名单冗余），定向 16/0/0 通过 → 零失效、零冗余。
- `2026-11-07-battle-pojo-anemia/design.md` 的 D1 / D13 已逐项论证例外，`:741` 明写「登记名单不得放宽：只登记原语 / 只读值查询 / 纯值计算」。**主 spec 未同步**，这才是待修缺口。

## Decisions

### D1 · 用 tasks 直接改主 spec，不建 MODIFIED delta

按 `fix-battle-spec-purpose-sections` 先例：`## MODIFIED Requirements` 必须复制完整 requirement 块，归档同步时会覆盖主 spec、引入丢细节风险。本轮是「把 design 已定稿的例外补进 spec 叙述」，不新增 / 删除 / 改变任何对实现的行为要求，故由 tasks 直接改 `openspec/specs/battle-pojo-anemia/spec.md`，delta spec 只承载新增的可校验约束。

### D2 · 例外措辞与既有 scenario 的边界

既有 `#### Scenario: 简单状态变更也计入业务逻辑` 规定「计数器自增之类 SHALL 一并迁出，SHALL NOT 以逻辑简单为由保留」。新增例外 SHALL NOT 与之冲突，边界是**「是否已按类显式登记」**：

- 已登记 → 视为访问器等价形态，由契约静态断言按清单放行；
- 未登记 → 仍按既有 scenario 判为业务方法、必须迁出。

因此 req1 正文补的例外句必须带「按类显式登记、由契约静态断言守卫」限定，新增 scenario 也必须写清这个 WHEN 条件。

### D3 · req1 正文保持单行

`openspec` CLI 只取 requirement 首行做校验、正文按单行解析（见 `reference_openspec_spec_authoring` 口径）。补例外时把句子接在现有正文末尾（分号后追加），SHALL NOT 把正文拆成多行；新增 scenario 追加到 req1 的 scenario 列表末尾，其余 requirement / scenario 文本原样保留、不重编号。

### D4 · delta spec 用新 capability 且不编码类名

`config.yaml` 的 specs 规则要求「不编码类名或框架选择，除非类名本身就是 requirement」。故 ADDED requirement 写通用表述（「按类显式登记的清单」「契约静态断言」），SHALL NOT 写具体清单常量名、类名或方法名。新 capability `battle-pojo-primitive-exceptions` 归档后生成独立主 spec，与既有 `battle-pojo-anemia` 并存。

### D5 · 行尾与编码

目标主 spec 实测纯 LF（CR=0 / LF=67），追加内容按 LF 构造；新建 change artifacts 纯 LF / UTF-8 无 BOM。改完 `git diff --check` 与 `openspec validate` 兜底。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP / OCP | 例外登记机制不变，只补叙述与新增可校验约束 |
| A1-A9 | 不引入全局结构、不改层次契约、不放宽既有断言、不迁出方法、不新增依赖 |
| 文档约束执行点 | 新增 ADDED requirement 对应契约测试已有的两条防腐化断言，spec 与执行点配套 |

## Risks / Trade-offs

- 主 spec 补例外后，43 项登记仍是人工判断集合；D2 的「已登记 vs 未登记」边界与防腐化断言共同防止名单被滥用。
- 不建 MODIFIED delta 意味着主 spec 的改动不经归档同步，tasks 明列文件与验收口径，逐项可核查（先例已论证该风险小于重述 requirement）。

## Non-Goals

不改 `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` 内容、不改契约测试断言、不改任何 Java 代码、不迁出任何方法到 service、不做 P2-6 / 清单收敛试点等其它候选。

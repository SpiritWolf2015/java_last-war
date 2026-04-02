## 背景与范围

这篇文档专门解释 **C++ SceneServer 机器人行为树里，`SSBTreeNode::AddChild`、`SSBTreeSelector::Travel(...)`、`SSBTreeSequence::Travel(...)` 三者是如何共同组成“guard → 选择 action → 再执行 action”私有模型的**，以及 Java 本轮是怎样把这一层语义补齐的。

本文重点覆盖：

- `AddChild(...)` 为什么不是普通 append，而是执行顺序编码器
- `Selector` 为什么不是“第一个成功子节点立即执行”
- `Sequence` 为什么不是“全部成功即 success”
- Java `BehaviorNode/SelectorNode/SequenceNode` 怎样改成与 C++ 一致的遍历-产出动作模型
- Java hardcoded fallback tree 为什么必须改成“合法分支结构”

本文不展开：

- 每个 `800xx/900xx` 条件/动作节点的业务细节
- `CSSAI_HeroRobot` 的路径移动、购买、吸附、技能候选过滤具体实现
- NPC 通用 `AIController` 的 Soldier/Wild/Building 状态机

---

## 结论摘要

- **C++ 机器人行为树不是标准教材版 BT，而是“遍历子树后产出一个 action 节点，再由外层执行”的私有模型。**
- **`AddChild(...)` 的排序规则本身就是语义的一部分。** 它把 `Condition` 尽量前置、把 `Action` 尽量后置，为后续 `Travel(...)` 的 guard/候选动作模型服务。
- **`Selector::Travel(...)` 更像“guard + fallback action + 复合判断”。** 某个 guard 条件失败会直接收敛失败，不会像标准 selector 那样继续尝试后续兄弟分支。
- **`Sequence::Travel(...)` 不只要求子节点全通过，还要求最终产出 action，且必须至少包含一个非 action 子节点。** 纯动作序列在 C++ 里会被判为失败。
- **Java 本轮真正补齐的不是某个 `modelId`，而是行为树底层执行模型。** `BehaviorNode` 现在先遍历选动作，`ActionNode` 在遍历阶段只产出自身，不会提前执行副作用。
- **同一 `Selector` 下并排多个 direct action 会自然退化成“最后一个 action 是 fallback”。** 这不是 bug，而是 C++ `pTempActionNode` 覆盖式缓存的直接结果；因此 Java hardcoded tree 不能继续把多个动作平铺在一个 selector 下。
- **Java 当前的 hardcoded fallback tree 已改成合法分支结构。** `UseSkill / InRange / MoveToTarget / AcquireTarget / Idle` 都通过 sequence/selector 的组合显式表达，不再依赖旧的标准 BT 语义。

---

## 关键类与职责

### 1. `SSBTreeNode`

- **文件**：`SceneServer/SSBattleMgr/SSBTreeNode.h`
- 职责：
  - 保存节点 `id/type`
  - 维护 `m_children`
  - 通过 `AddChild(...)` 编码遍历顺序
- 关键点：
  - `Action` 永远 push 到后面
  - `Condition` 尽量插到前面
  - `Selector/Sequence` 等复合节点会插到 action 前

它不是一个普通容器，而是：

- **把“条件先判、动作后产出”的执行秩序直接编码在树结构里。**

### 2. `SSBTreeSelector`

- **文件**：`SceneServer/SSBattleMgr/SSBTreeSelector.h`
- 职责：
  - 扫描当前 selector 的 children
  - 处理 guard condition
  - 缓存本层 fallback action
  - 决定本帧是否命中，以及最终向外层交出哪个 action

### 3. `SSBTreeSequence`

- **文件**：`SceneServer/SSBattleMgr/SSBTreeSequence.h`
- 职责：
  - 要求所有子节点都通过
  - 统计是否存在非 action 子节点
  - 统一收敛为一个最终 action

### 4. `BehaviorNode`

- **文件**：`java_last-war/scene-server/.../ai/BehaviorNode.java`
- Java 本轮新增职责：
  - 提供 `TraversalResult`，显式承载“是否命中 + 选中的 action”
  - 提供 `traverse(...)` / `executeTraversal(...)` 两段式协议

这意味着 Java 行为树不再把“扫描子树”和“执行动作”混在一次 `tick()` 里。

### 5. `ActionNode` / `ConditionNode`

- **文件**：`ai/ActionNode.java`、`ai/ConditionNode.java`
- Java 本轮的关键改动：
  - `ActionNode` 在遍历阶段只返回 `TraversalResult.success(this)`
  - `ConditionNode` 在遍历阶段只做 guard 判定，不执行其它副作用

### 6. `SelectorNode` / `SequenceNode`

- **文件**：`ai/SelectorNode.java`、`ai/SequenceNode.java`
- Java 本轮的关键改动：
  - `SelectorNode` 改成 C++ 风格 guard + fallback action + nested subtree 选择模型
  - `SequenceNode` 改成“必须有非 action 前置 + 必须产出最终 action”的模型

### 7. `RobotHeroBehaviorTreeFactory`

- **文件**：`ai/robot/RobotHeroBehaviorTreeFactory.java`
- Java 本轮的关键改动：
  - hardcoded tree 不再在同一 selector 下平铺多个 direct action
  - `MoveToTarget` / `AcquireTarget` 被改造成合法 sequence 分支
  - 新增 `RobotHasLockedTargetCondition` 与 `RobotAlwaysCondition` 作为 Java fallback tree 的辅助 guard

---

## 核心函数与调用链

### 1. `AddChild(...)` 如何决定后续遍历秩序

C++：

`CreateTreeNode(...)`
→ `parent->AddChild(child)`
→ `Condition` 尽量前插
→ `Selector/Sequence` 插到第一个 `Action` 前
→ `Action` 留在末尾

所以配置里“节点挂在哪个父节点下”只是第一层语义，
真正的遍历顺序还会被 `AddChild(...)` 二次改写。

### 2. `Selector::Travel(...)` 的真实模型

C++ 主链：

`for child in children`
→ `Condition`：失败则整个 selector 立即 `FALSE`
→ `Action`：缓存到 `pTempActionNode`
→ `Composite`：若成功，则返回 `pTempActionNode` 或子树产出的 `pActionNode`
→ 若前面都没命中，但有 `pTempActionNode`，则把它作为 fallback action 返回成功

因此它更准确的抽象是：

- **先过 guard**
- **再看复合判断是否命中**
- **最后决定是否使用本层 fallback action**

### 3. `Sequence::Travel(...)` 的真实模型

C++ 主链：

`for child in children`
→ 所有 child 都必须成功
→ 遇到 direct action 先缓存
→ 统计 `nodeNum`（非 action 子节点个数）
→ 循环结束后：
  - 若没有 action，失败
  - 若 `nodeNum == 0`，失败
  - 否则成功并返回最终 action

这里最关键的不是“顺序执行所有孩子”，而是：

- **前置条件链全部通过之后，能否产出一个真正可执行动作。**

### 4. Java 本轮的执行主链

Java 现在的主链是：

`BehaviorTree.tick(...)`
→ `rootNode.tick(...)`
→ `SelectorNode/SequenceNode.traverse(...)`
→ 复合节点返回 `TraversalResult`
→ `executeTraversal(...)` 只执行一次最终选中的 `ActionNode.tick(...)`

这和旧 Java 的最大区别是：

- **旧模型会在扫描复合节点时直接执行 child action**
- **新模型会先选动作，再执行动作**

---

## 算法语义 / 技术细节

### 1. `AddChild(...)` 的排序规则不是“可有可无的美化”

它直接决定：

- 哪些节点先被当作 guard
- 哪些 action 会被当作 fallback candidate
- 哪些复合子树会在 action 之前参与判断

所以迁移时如果只保留配置顺序、不保留插入规则，行为树会静默跑偏。

### 2. `Selector` 里的 condition 失败会直接终止整个 selector

这和标准 selector 最大的直觉差异在于：

- **它不是“当前子节点失败了，就看下一个兄弟节点”**
- **而是“本层 guard 失败，整个 selector 就失败”**

因此 Java 本轮回归里专门加了：

- `selectorShouldAbortWhenGuardFails`

### 3. `Selector` 的 fallback action 是覆盖式缓存

C++ 里 `pTempActionNode` 不是队列，而是一个指针变量：

- 本层遇到多少个 direct action，最后留下的就是最后一个

这也是为什么：

- **同一 selector 下并排多个 direct action，本质上会退化成“最后一个 action 是 fallback”。**

### 4. `Sequence` 的 direct action 优先级高于子树 action

如果一个 sequence 同时包含：

- 一个能从子树里选出 action 的 composite child
- 一个本层 direct action

那么最终外抛给上层的，仍然是：

- **本层 direct action**

Java 本轮回归里也专门锁了：

- `sequenceShouldPreferDirectActionOverNestedAction`

### 5. 纯 action sequence 在 C++ 里不合法

因为 `nodeNum == 0` 会直接失败。

这点很容易被 Java/标准 BT 习惯误导：

- 标准写法里“顺序执行多个 action”很常见
- 但 C++ 这里 sequence 的定位不是“动作流水线”，而是“前置条件链 + 最终动作产出器”

### 6. Java fallback tree 为什么要新增 `RobotAlwaysCondition`

Java hardcoded tree 里有一些分支天然就是“只想执行一个动作”：

- `AcquireTarget`
- `Idle`

但在新的 C++ 风格 sequence 里：

- 纯 action sequence 会失败

所以 Java 需要一个极薄的内部 helper：

- `RobotAlwaysCondition`

它不是 C++ 映射节点，只是为了让 fallback tree 也能落在“有非 action 前置 + 最终动作”的合法形态里。

---

## 为什么这样设计

### 1. 设计目标一：让配置树只负责“挑动作”，而不是边遍历边执行

一旦 action 在扫描过程中立即执行，就会出现两个问题：

- 中间 action 可能提前产生副作用
- 后续条件/复合分支再改变结果时，很难撤销已经发出去的操作

所以 C++ 采用的是：

- **遍历先做决策，执行放到最后一步。**

### 2. 设计目标二：把 guard、判断和最终动作明确分层

`Condition`、`Composite`、`Action` 各自职责清晰：

- `Condition`：能不能继续
- `Composite`：当前帧命中哪条逻辑
- `Action`：真正执行什么

### 3. 设计目标三：压缩配置复杂度

如果把很多“guard + fallback action”的策略都写成独立节点类型，配置会更臃肿。

当前这套 `AddChild + Travel(...)` 组合模型，等于是用较少的节点类型承载了更多控制语义。

---

## 优点 / 局限 / 坑点

### 优点

- **动作副作用只发生一次**：不会在子树扫描时提前发消息。
- **组合节点表达力高**：少量节点类型就能表达 guard / fallback / 选择动作。
- **更适合配置化机器人树**：模型稳定、可扩节点库。

### 局限

- **和标准 BT 直觉不一致**：新接手的人非常容易按教材理解错。
- **action-only selector / sequence 容易误用**：如果不知道 fallback / `nodeNum` 规则，配置会悄悄失真。
- **`AddChild(...)` 与 `Travel(...)` 是耦合设计**：只看其一很难完整理解。

### 迁移时最容易踩的坑

- 把 `Selector` 写成“第一个成功 child 立即返回并执行”
- 把 `Sequence` 写成“所有 child 成功就 success”，却允许纯 action sequence
- 在同一 selector 下继续平铺多个 direct action，结果只剩最后一个 fallback 生效
- 没有把 hardcoded tree 改造成合法 guard+action 分支，导致 fallback 树行为大面积跑偏

---

## Java 迁移提示

1. **优先对齐执行模型，而不是先扩 `modelId`**
   - 如果组合节点还是标准 BT，`800xx/900xx` 再全也会跑偏。

2. **把 action 当作“当前帧最终输出”看待**
   - 不要在 composite 扫描子节点时直接执行 action。

3. **保住 `AddChild(...)` 的排序语义**
   - 条件前置、复合节点插在 action 前、action 留在末尾。

4. **Sequence 分支要显式保留前置 guard**
   - 纯动作序列在 C++ 里不是合法语义。

5. **hardcoded fallback tree 也必须遵守同一套规则**
   - Java 这轮新增的 `RobotAlwaysCondition` / `RobotHasLockedTargetCondition` 就是为了让 fallback tree 不再依赖旧标准 BT 语义。

6. **回归要专门锁组合节点，而不只锁业务动作节点**
   - 本轮新增 `RobotBehaviorTreeCompositeSemanticTest`，就是为了防止后续再把底层执行模型改回“标准 BT”。

---

## 源码定位

### C++ 机器人组合节点主干

- `SceneServer/SSBattleMgr/SSBTreeNode.h`
  - `AddChild(...)`
- `SceneServer/SSBattleMgr/SSBTreeSelector.h`
  - `Travel(...)`
- `SceneServer/SSBattleMgr/SSBTreeSequence.h`
  - `Travel(...)`

### Java 本轮对齐承载点

- `java_last-war/scene-server/src/main/java/.../ai/BehaviorNode.java`
  - `TraversalResult`
  - `traverse(...)`
  - `executeTraversal(...)`
- `java_last-war/scene-server/src/main/java/.../ai/ActionNode.java`
  - 遍历阶段只返回自身
- `java_last-war/scene-server/src/main/java/.../ai/ConditionNode.java`
  - 遍历阶段只做 guard 判定
- `java_last-war/scene-server/src/main/java/.../ai/SelectorNode.java`
  - C++ 风格 selector 选择语义
- `java_last-war/scene-server/src/main/java/.../ai/SequenceNode.java`
  - C++ 风格 sequence 选择语义
- `java_last-war/scene-server/src/main/java/.../ai/robot/RobotHeroBehaviorTreeFactory.java`
  - fallback tree 合法分支重构
- `java_last-war/scene-server/src/main/java/.../ai/robot/RobotAlwaysCondition.java`
- `java_last-war/scene-server/src/main/java/.../ai/robot/RobotHasLockedTargetCondition.java`

### 本轮回归测试

- `java_last-war/scene-server/src/test/java/.../ai/robot/RobotBehaviorTreeCompositeSemanticTest.java`
  - `AddChild` 排序
  - `Selector` guard / fallback action
  - `Sequence` direct action 覆盖子树 action
  - 纯 action sequence 失败
- `java_last-war/scene-server/src/test/java/.../ai/robot/RobotConfigDrivenBehaviorTreeTest.java`
- `java_last-war/scene-server/src/test/java/.../ai/robot/RobotSkillSelectionTest.java`
- `java_last-war/scene-server/src/test/java/.../ai/robot/RobotBuyItemAbsorbPrepareSkillTest.java`

---

## 一句话记忆法

> **这套机器人行为树的核心不是“哪个子节点先成功”，而是“当前帧先过 guard、再选出一个 action，最后只执行这一个 action”。**

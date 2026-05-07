# Java 视野模块按 `ISSightLight` / `ISSightObject` 回归接口式组织的完整分析与重构计划

> 目标：回答一个非常具体的问题——**既然当前 Java 视野模块没有按 C++ `ISSightLight` / `ISSightObject` 两个接口来组织，且已经暴露出“语义入口分散、对象不自描述、总控类过厚”的结构问题，那么 Java 场景服务器应该如何重构，才能既恢复对象契约，又不推翻当前已跑通的 `CssSightMgr` 算法骨架。**

---

## 1. 结论先说

当前 Java 视野模块的核心问题，**不是单纯少了两个接口类**，而是：

- 视野对象的语义没有收敛到对象本身
- `SightSystem` 同时承担了注册、分类、查询、补发、协议拼装、child 绑定等过多职责
- 新增一种视野对象时，需要同时修改多处 Map、分支和发送逻辑，容易改漏
- 对新人而言，很难从“对象契约”入手理解系统，只能先读一个很厚的 `SightSystem`

因此，推荐的重构方向不是“把 Java 完全改回 C++ 写法”，而是：

1. **保留 `CssSightMgr` 作为 AOI diff / child / 多 sight 的算法管理器**
2. **把 `ISSightLight` / `ISSightObject` 这层显式对象契约补回来**
3. **把 `Range/Link/Virtual/GameUnit` 这些对象的视野语义下沉为独立实现类或适配器**
4. **把协议发送沉到独立 `SightNotifyService`，避免重新把网络逻辑耦合回对象本身**
5. **把 `SightSystem` 从“总控脚本类”削薄为 battle 装配门面**

一句话概括：

> **保留当前 Java 的管理器式 AOI 内核，但恢复 C++ 风格的接口化对象边界。**

---

## 2. 当前 Java 视野模块的现状与主要问题

## 2.1 当前真实结构

当前 Java 主链大致是：

- `BattleSession`
- `SightSystem`
- `CssSightMgr`

其中：

- `CssSightMgr` 负责：
  - watcher 可见集合 diff
  - object -> watchers 反向索引
  - `childSet` 对齐语义
  - 多 sight（DEFAULT / CAMP / OB / SPECIAL）
  - sensitive / insensitive 的节拍差异
- `SightSystem` 负责：
  - 生成 `WatcherSource` / `ObjectSource` / `EventSink`
  - 维护 `RangeSightModel / LinkSightModel / VirtualSightModel` 的注册表
  - 处理 Range 额外 light
  - 处理 `sendAppear / sendDisappear`
  - 处理 `bindChildSightObject / unbindChildSightObject`
  - 处理重连与 watcher 清理

## 2.2 当前最严重的结构问题

### 问题 1：对象不自描述

当前没有一个统一接口明确表达：

- 我是不是一个视野对象
- 我是不是一个视野光源
- 我的位置从哪里取
- 我是否对某 watcher 不可见
- 我进入视野时该发送什么
- 我离开视野时该发送什么

结果是这些语义被散落在：

- `ObjectSource#getX/getZ/isVisible/isInvisible/isSensitive/isInSightContainer/isAlwaysVisibleToWatcher`
- `WatcherSource#getSightRange`
- `SightSystem#sendAppear/sendDisappear`
- `seedRangeToCurrentWatchers/seedLinkToCurrentWatchers/seedVirtualVisibility`

### 问题 2：`SightSystem` 过厚

当前 `SightSystem` 实际上兼任了：

- 注册中心
- 规则路由器
- AOI 外挂补发器
- child 同步协调器
- 消息分发器
- 对象类型分派器

这类类在迁移早期常常“能跑”，但长期一定会出现：

- 修改范围难以评估
- 新人难以下手
- 新对象接入成本高
- 分支越来越多

### 问题 3：新增对象时易改漏

现在新增一个视野对象，往往不只是“加一个类”，而是至少要同步考虑：

- 是否要进 `objSnapshot`
- `getX/getZ` 怎么取
- `isVisible` 怎么判
- `isInvisible` 是否有 watcher 维度差异
- 是否要作为 light
- `getLightRange` 怎么取
- `sendAppear` 里怎么发
- `sendDisappear` 里怎么撤
- 是否支持 child 跟随
- 是否要走即时 seed，而不是等下一次 tick

这说明系统当前依赖的是**中心化约定**，而不是**接口化契约**。

### 问题 4：语义入口分散，新人不直观

C++ 代码虽然老，但有一个明显好处：

- 想看“谁提供视野”——找 `ISSightLight`
- 想看“谁被看见、怎样 appear/disappear”——找 `ISSightObject`

而当前 Java 需要同时理解：

- `WatcherSource`
- `ObjectSource`
- `EventSink`
- `sendAppear/sendDisappear`
- `Range/Link/Virtual` 注册表
- `child` 绑定逻辑

这对新人和后续维护者都不友好。

---

## 3. 为什么建议回归 `ISSightLight` / `ISSightObject` 这层组织

这里说的“回归”，不是要求 Java 完全照抄 C++，而是恢复两类最重要的抽象边界：

- **视野光源（Light）是谁**
- **被观察对象（Object）是谁**

只要这两个边界恢复，下面这些问题都会明显改善：

- 新对象接入时有固定接口清单，不容易漏
- 视野语义会回到对象身上，而不是散在 `SightSystem` 大分支里
- `CssSightMgr` 可以只关心 diff，而不是继续依赖巨型匿名 source
- 文档与源码能建立更稳定的一一映射关系
- 后续继续对齐 C++ 时，更容易做“类/方法级”核对

---

## 4. 重构总原则

这次重构建议遵守下面 6 条原则：

### 4.1 不推翻 `CssSightMgr` 的算法骨架

`CssSightMgr` 当前已经承载了：

- 多 sight
- child 绑定
- watcher 可见集 diff
- object -> watchers 索引
- sensitive / insensitive 节拍

这些部分已经接近“算法内核”，不是当前最值得推倒重写的部分。

### 4.2 恢复对象契约，但不要把网络发送直接塞回领域模型

C++ 的 `OnAppearInSight/OnDisappearInSight` 是对象方法；Java 也应恢复这一层语义。  
但 Java 不适合把 protobuf 拼装和 session 发送直接散在所有对象类里。

正确做法是：

- 对象实现 `onAppearInSight/onDisappearInSight`
- 对象内部再委托 `SightNotifyService`

### 4.3 优先使用“适配器/包装对象”，不要一开始直接污染 `GameUnit`

`GameUnit` 是基础领域类。若直接让它硬实现所有视野接口，容易把 battle、notify、AOI 语义反向耦合进去。

更稳妥的做法是：

- `GameUnitSightAdapter implements ISSightObject, ISSightLight`

### 4.4 保留 Java 已经比 C++ 更合理的部分

例如：

- `isInvisible(watcherGuid, objGuid)` 的 watcher 维度
- `SightKey` / `SightType` 的 container 语义
- `OB / CAMP / SPECIAL` 的清晰分组

这些不应该为了“长得像 C++”而退回去。

### 4.5 child 语义必须一起纳入，不可只重构独立对象

如果只改独立 `ISSightObject` / `ISSightLight`，但 `Buff/Passive/Link` 仍散在 `SightSystem`，问题只是换了个位置继续存在。

### 4.6 分阶段落地，先收口建模，再清理旧入口

必须避免一口气同时改：

- 对象建模
- 算法内核
- 发送链路
- battle 入口

建议先建立新骨架，再逐步迁移对象类型。

---

## 5. 目标架构

建议把 Java 视野模块收敛成下面这套结构：

### 5.1 核心分层

- **`CssSightMgr`**
  - 只负责 AOI diff / sight 容器 / child / watcher 索引
- **`ISSightLight`**
  - 定义“谁提供视野”
- **`ISSightObject`**
  - 定义“谁被看见、如何 appear/disappear”
- **`SightContext`**
  - 为接口对象提供 battle / registry / session / 配置访问能力
- **`SightNotifyService`**
  - 统一负责 Range、Link、GameUnit、Buff、Passive、Virtual 等协议拼装与发送
- **`SightObjectRegistry` / `SightLightRegistry`**
  - 提供 guid -> 接口对象 的查询
- **`SightSystem`**
  - 只负责组装、注册、生命周期驱动

### 5.2 目标关系图（抽象）

```text
BattleSession
  -> SightSystem
      -> CssSightMgr
      -> SightObjectRegistry
      -> SightLightRegistry
      -> SightNotifyService

CssSightMgr
  -> 读取 ISSightObject / ISSightLight
  -> 产生 diff
  -> 回调 ISSightObject.onAppearInSight / onDisappearInSight

ISSightObject
  -> 通过 SightNotifyService 发具体协议
```

---

## 6. 推荐接口设计（Java 化版本）

## 6.1 `ISSightLight`

```java
public interface ISSightLight {
    long getSightGuid();

    double getSightX(SightContext ctx);

    double getSightZ(SightContext ctx);

    double getLightDistance(SightContext ctx);

    default boolean isLightActive(SightContext ctx) {
        return true;
    }
}
```

### 设计说明

- 保留 C++ 的核心职责：位置 + 半径
- 用 `SightContext` 替代直接把 session / registry 塞进对象字段
- `Y` 改为 `Z`，符合当前 Java 场景平面
- 增加 `isLightActive(...)`，统一处理“死了/隐藏了/失效了不再提供视野”的情况

## 6.2 `ISSightObject`

```java
public interface ISSightObject {
    long getSightGuid();

    double getSightPosX(SightContext ctx);

    double getSightPosZ(SightContext ctx);

    SightObjectType getSightObjectType();

    boolean isObjectActive(SightContext ctx);

    boolean isInvisibleTo(long watcherGuid, SightContext ctx);

    default boolean isInSightContainer(SightKey sightKey, SightContext ctx) {
        return false;
    }

    default boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        return false;
    }

    void onAppearInSight(List<Long> watcherGuids, SightContext ctx);

    void onDisappearInSight(List<Long> watcherGuids, SightContext ctx);
}
```

### 设计说明

- `isObjectActive(...)` 对齐当前 Java `isVisible(objGuid)`
- `isInvisibleTo(...)` 保留 watcher 维度，不退回 C++ 纯对象布尔值
- `isInSightContainer(...)` / `isAlwaysVisibleTo(...)` 保留 Java 已有 owner/container 改写后的语义
- `onAppearInSight/onDisappearInSight` 恢复对象出口，但实现上应委托 `SightNotifyService`

## 6.3 `SightObjectType`

建议保留与 C++ 一致的双态主语义：

```java
public enum SightObjectType {
    SENSITIVE,
    INSENSITIVE
}
```

不要继续把它埋成匿名 source 里的 `boolean isSensitive(...)`，否则调度语义还是不显式。

## 6.4 `SightContext`

建议把所有接口实现共用的外部依赖集中到一个上下文对象：

- `BattleSession`
- `UnitRegistry`
- `PlayerRegistry`
- `SightNotifyService`
- `SkillConfigManager`
- `NowMillisProvider`
- `Watcher -> Hero` 映射访问

这样做的目的，是避免：

- 每个对象自己持有一大堆外部引用
- 或者再次把所有逻辑退回 `SightSystem` 查询分支

---

## 7. 当前对象到目标接口实现的映射

| 当前 Java 对象/数据 | 目标重构后的建议承载类 | `ISSightObject` | `ISSightLight` | 说明 |
| --- | --- | --- | --- | --- |
| `GameUnit` | `GameUnitSightAdapter` | 是 | 是 | 对齐 C++ `Hero/NPC`：既是 object，又通常是 light |
| `RangeSightModel` | `RangeSightObject` | 是 | 是 | 对齐 C++ `CSSSkillEffect_Range` |
| `LinkSightModel` | `LinkSightObject` | 是 | 否 | 对齐 `CSSSkillEffect_Link`，挂在 target 可见链路上 |
| `VirtualSightModel(TRAP)` | `TrapSightObject` 或 `VirtualSightObject` | 是 | 否 | owner-only / owner-always-visible |
| `VirtualSightModel(PRIVATE_EFFECT)` | `PrivateEffectSightObject` 或 `VirtualSightObject` | 是 | 否 | 自身特效提示类对象 |
| `VirtualSightModel(LEVEL_OBJECT)` | `LevelObjectSightObject` 或 `VirtualSightObject` | 是 | 否 | 全局或 special-scope 物件 |
| Buff/Passive child | `BuffSightObject` / `PassiveSightObject` | 是 | 否 | 通过 `bindChild(parent, child)` 进入父附属链 |

### 关于 `GameUnit`

不建议直接让 `GameUnit` 实现接口，推荐使用 adapter：

- 让 `GameUnit` 继续保持领域模型纯度
- 让 adapter 专门表达“从视野系统看，这个单位是什么”

### 关于 `Range/Link/Virtual`

当前这三类是 `SightSystem` 的私有内部类。  
这是最需要优先拆出去的部分，因为它们本来就是典型视野对象，却被藏在总控类内部。

---

## 8. 各模块重构职责调整

## 8.1 `CssSightMgr` 的重构方向

### 保留内容

- `tick(...)` 的 diff 主循环
- 多 sight 结构
- `object -> watchers` 反向索引
- `childToParent` / `parentToChildren`
- `MAX_SIGHTS_PER_OBJECT`
- watcher 清理 / orphan child 清理

### 应收缩的内容

当前 `WatcherSource` / `ObjectSource` / `EventSink` 只是过渡形态。  
建议逐步收敛为：

- `SightWatcherRegistry`
- `SightObjectRegistry`
- `SightLightRegistry`
- `SightContext`

最终让 `CssSightMgr` 以接口对象为中心，而不是以匿名 source 为中心。

### 推荐演化方式

第一阶段不要直接删除 `WatcherSource/ObjectSource/EventSink`。  
应先做一层桥接，让 source 内部转调 registry + interface object，保证 diff 主逻辑不动。

## 8.2 `SightSystem` 的重构方向

重构后 `SightSystem` 应只保留：

- battle 生命周期接线
- watcher 清理 / 重连重建
- 统一注册门面
- child bind/unbind 门面
- `CssSightMgr.tick(...)` 驱动

它不应继续负责：

- Range/Link/Virtual 的私有数据结构定义
- 大量 `if (range) else if (link) else if (virtual)` 的分发逻辑
- 具体协议发送细节
- 各类对象的即时 seed 分支

## 8.3 `SightNotifyService` 的职责

建议新增一个专门服务，承载：

- `sendGameUnitAppear(...)`
- `sendGameUnitDisappear(...)`
- `sendRangeAppear(...)`
- `sendRangeDisappear(...)`
- `sendLinkAppear(...)`
- `sendLinkDisappear(...)`
- `sendBuffSnapshot(...)`
- `sendPassiveSkillLoad/Unload(...)`
- `sendVirtualAppear/Disappear(...)`

这样做的好处是：

- 对象出口恢复了，但消息发送仍集中
- 不会把 protobuf 代码扩散到每个对象类
- 协议顺序能继续统一维护

---

## 9. child 语义如何纳入接口化重构

这是整个方案里最容易漏、但也最不能漏的一部分。

## 9.1 不建议单独再造第三个大接口

child 语义本质上不是另一种 object 类型，而是：

- **某个 `ISSightObject` 以“父附属”方式存在**
- 它不独立参加主 AOI 判定
- 它依赖父对象的可见性做 appear/disappear

因此，建议继续使用 `CssSightMgr.bindChild(parent, child)` 维护结构，而不是为 child 另造一套并行对象体系。

## 9.2 目标语义

- child 仍实现 `ISSightObject`
- 但 child 默认不进入主独立判定分支
- parent appear 时，manager 扩展出 child appear
- parent disappear 时，manager 扩展出 child disappear
- child 单独挂载/解绑时，仍支持当前的“立刻补给现有 watcher / 立刻从现有 watcher 撤销”语义

## 9.3 典型对象归类

- 独立 AOI 对象：`GameUnitSightAdapter`、`RangeSightObject`、`Virtual(LevelObject)`
- 父附属 child 对象：`BuffSightObject`、`PassiveSightObject`、部分 Link/特殊附属表现

---

## 10. 分阶段重构计划

## 阶段一：补接口与上下文骨架，不改业务语义

### 目标

先把新世界立起来，但不动现有可运行链路。

### 要做的事

- 新增：
  - `ISSightLight`
  - `ISSightObject`
  - `SightObjectType`
  - `SightContext`
  - `SightNotifyService`
  - `SightObjectRegistry`
  - `SightLightRegistry`
- 给 `CssSightMgr` 增加 bridge 访问层
- 让当前 `ObjectSource/WatcherSource/EventSink` 先只做转调

### 成果标准

- 新接口已存在
- 旧逻辑仍能编译、仍能跑
- 尚未要求所有对象都迁移完成

### 阶段一当前落地状态（2026-04-29）

当前仓库已经按“先立骨架、后迁对象”的思路，完成了第一阶段的最小代码落地：

- 已新增：
  - `sight/api/ISSightLight`
  - `sight/api/ISSightObject`
  - `sight/api/SightContext`
  - `sight/registry/SightObjectRegistry`
  - `sight/registry/SightLightRegistry`
  - `sight/registry/DefaultSightRegistryCenter`
  - `sight/bridge/CssSightSourceAdapter`
- `battle/system/SightSystem` 已新增 `sightRegistryCenter + sightContext` 两个第一阶段骨架字段
- `SightSystem.tick(...)` 已不再直接把匿名 `watcherSource/objectSource/eventSink` 原样传给 `CssSightMgr`，而是先包一层 `CssSightSourceAdapter` 再进入 `cssSightMgr.tick(...)`
- 当前桥接策略已经明确为：
  - **已注册接口对象优先走新契约**
  - **未迁移对象继续回落旧 `ObjectSource/EventSink`**
  - **`CssSightMgr` diff / child / 多 sight 算法骨架保持不改**
- 已新增定向测试：
  - `DefaultSightRegistryCenterTest`
  - `CssSightSourceAdapterTest`

这一阶段也有意保留了几个“下一步再落”的点：

- `SightNotifyService` 仍停留在方案层，尚未抽出独立实现
- `SightObjectType` 尚未正式引入代码
- `GameUnitSightAdapter / RangeSightObject / LinkSightObject / VirtualSightObject` 尚未开始替换当前 `SightSystem` 内部分支

因此，当前更准确的判断是：**第一阶段接口化骨架已立住，`CssSightMgr` 前已经有 bridge，但具体对象语义还没有大规模迁入接口实现。**

## 阶段二：抽离 `Range/Link/Virtual` 为独立视野对象类


### 目标

消灭 `SightSystem` 私有内部对象模型，把最明显的“对象建模缺位”先纠正。

### 要做的事

- 抽出：
  - `RangeSightObject`
  - `LinkSightObject`
  - `VirtualSightObject`（必要时再拆 `Trap/PrivateEffect/LevelObject`）
- 这些类实现 `ISSightObject`，其中 `RangeSightObject` 同时实现 `ISSightLight`
- 原 `RangeSightModel/LinkSightModel/VirtualSightModel` 逐步删除或转成纯数据字段容器

### 成果标准

- `SightSystem` 不再声明这几个私有内部类
- 相关注册逻辑改为“注册对象实例”，而不是“注册零散字段 + if/else”

### 阶段二当前落地状态（2026-04-29）

当前仓库已经完成第二阶段的**首轮对象化接线**，但还没有进入“旧入口全面删除”的收尾阶段：

- 已新增：
  - `sight/object/RangeSightObject`
  - `sight/object/LinkSightObject`
  - `sight/object/VirtualSightObject`
- `SightSystem` 中 `registerOrUpdateRangeModelInternal(...)` 已开始直接构造 `RangeSightObject`，并同步注册到：
  - `sightRegistryCenter.registerObject(...)`
  - `sightRegistryCenter.registerLight(...)`
- `SightSystem` 中 `registerOrUpdateLinkModel(...)` 已开始直接构造 `LinkSightObject` 并注册到 `sightRegistryCenter.registerObject(...)`
- `registerOrUpdateVirtualModel(...)` 已完成 `VirtualSightObject` 的 object registry 接线；`unregisterRangeModelInternal(...)`、`unregisterLinkModel(...)`、`unregisterVirtualModel(...)` 以及 `onUnitRemoved(...)` 内的 Link 回收路径，也已补齐对应的 registry 清理
- 由于 `CssSightSourceAdapter` 已采用“已注册接口对象优先、legacy source/sink 兜底”的策略，当前 `Range/Link/Virtual` 在 `CssSightMgr.tick(...)` 的位置、可见性、appear/disappear 回调上，已经可以优先走新对象实现
- 已通过定向回归：
  - `DefaultSightRegistryCenterTest`
  - `CssSightSourceAdapterTest`
  - `SightRangeEffectVisibilityTest`
  - `LinkSightCouplingTest`
  - `SightVirtualObjectNewWatcherTest`

这一轮之后，第二阶段的真实状态更准确地说是：**对象类已建好并已真正接入 registry + bridge，但 `RangeSightModel/LinkSightModel/VirtualSightModel` 仍暂时保留为运行时数据容器，`sendAppear/sendDisappear` 与 `GameUnit` 相关旧分支也还没有进入回收阶段。**

## 阶段三：为 `GameUnit` 引入 `GameUnitSightAdapter`

### 目标

把最核心的一类对象也纳入统一接口契约。

### 要做的事

- 新增 `GameUnitSightAdapter implements ISSightObject, ISSightLight`
- 让 Hero/NPC 不再通过匿名 `ObjectSource` 分支暴露坐标、可见性、半径
- 隐身、owner、camp container、always visible 逻辑统一收口到 adapter

### 成果标准

- `GameUnit` 相关视野语义不再散落在 `SightSystem.objectSource` 大分支里

### 阶段三当前落地状态（2026-04-29）

当前仓库已经开始推进第三阶段的**最小接线版**，目标是先把 `GameUnit` 纳入统一契约，再继续回收旧发送分支：

- 已新增 `sight/object/GameUnitSightAdapter implements ISSightObject, ISSightLight`
- `BattleWorldLifecycleService.registerUnit(...)` 已接入 `sightSystem.onUnitRegistered(unit)`，因此单位注册后会同步进入：
  - `SightObjectRegistry`
  - `SightLightRegistry`
- `SightSystem.onUnitRemoved(...)` 已同步回收单位对应的 object/light registry
- `GameUnitSightAdapter` 当前已承接以下原本散在 `SightSystem.objectSource` 中的主语义：
  - 单位位置读取
  - 单位可见性
  - 隐身 / 反隐判定
  - CAMP sight container 归属
  - owner always-visible 兜底
  - sensitive 判定
  - light 半径与激活态
- 当前 `GameUnitSightAdapter.onAppearInSight/onDisappearInSight` 已不再反向调用 `SightSystem.sendUnitAppearToWatcher/sendUnitDisappearToWatcher`，而是直接委托 `SightNotifyService` 发送单位进入/离开视野所需的 `GOAppear/Disappear + Buff/Passive/HeroInfo/State` 快照链
- 已新增回归：`SightGameUnitAdapterTest`

因此，第三阶段当前更准确的判断是：**`GameUnit` 已开始进入 `ISSightObject/ISSightLight` 契约，单位生命周期已接上 registry，通知细节也已开始进入 `SightNotifyService` 收口阶段；但 child/Buff/Passive 仍是“由通知服务统一补发”的状态，尚未彻底对象化。**


## 阶段四：把 `onAppearInSight/onDisappearInSight` 回收到对象出口

### 目标

恢复对象级别的视野出口，摆脱 `sendAppear/sendDisappear` 的大一统分类分支。

### 要做的事

- `CssSightMgr` diff 出来后，不只是调用 `sink.onAppear/onDisappear`
- 逐步转为：根据 objGuid 找 `ISSightObject`，调用其 `onAppearInSight/onDisappearInSight`
- 对象内部通过 `SightNotifyService` 发协议

### 成果标准

- `sendAppear/sendDisappear` 中的大型 `range/link/unit` 分类逻辑明显缩小
- 每类对象都能在自己的实现类里看到“进入视野该发什么”

## 阶段五：child 对象接口化收口

### 目标

把目前散在 `sendBuffSnapshotForUnit`、`sendPassiveSkillUnloadToWatcher` 以及父对象协议发送前后的 child 逻辑收敛到 child 对象或 child emitter。

### 要做的事

- 为 Buff / Passive 引入明确的 sight object 表达
- 继续保留 `bindChild(...)`，但补齐 child 的对象实现
- 明确 child appear/disappear 顺序与协议责任

### 成果标准

- child 逻辑不再只是父对象发送过程中的隐式副作用
- child 成为可建模、可测试、可索引的对象层能力

### 阶段五当前落地状态（2026-05-07）

当前仓库已经完成第五阶段的**首轮 child 对象化收口**，核心变化如下：

- 已新增 `sight/object/BuffSightObject`、`sight/object/PassiveSightObject`
- `BuffManager.addBuff/removeBuff` 与刷新路径，已不再直接把 `BuffEffect` 当成“目标进入/离开视野时的隐式补发副作用”，而是通过 `SightSystem.registerBuffSightObject/refreshBuffSightObject/unregisterBuffSightObject` 把 Buff 注册为显式 child sight object
- `PassiveSkillInstance.onAdd/onRemove` 在 `hasStartEffect=true` 时，已改为通过 `SightSystem.registerPassiveSightObject/unregisterPassiveSightObject` 进入 parent-child 视野链，而不是继续直接调用 `notifyPassitiveSkillLoad/UnLoad`
- `SightSystem` 已新增 Buff/Passive child object 的 guid 分段、registry、watcher 分发与 parent 移除时的递归清理；`bindChild/unbindChild` 也已补上 `tracked watcher + owner fallback` 的即时发送收口
- `SightNotifyService.sendUnitsAppear/sendUnitsDisappear` 已改为通过 `notifyBoundChildAppearForWatcher/notifyBoundChildDisappearForWatcher` 触发显式 child object 事件，不再内联遍历单位 Buff/Passive 快照链
- 定向回归已覆盖：
  - `SightBuffSyncTest`
  - `PassiveSkillChildSightTest`
  - `PassiveSkillSightSnapshotTest`
  - `DefaultSightRegistryCenterTest`
  - `CssSightSourceAdapterTest`
  - `SightRangeEffectVisibilityTest`
  - `LinkSightCouplingTest`
  - `SightVirtualObjectNewWatcherTest`
  - `SightGameUnitAdapterTest`

这一轮之后，第五阶段更准确的状态应描述为：**Buff / Passive 已进入显式 `ISSightObject` + `bindChild(...)` 模型，child 的 appear/disappear 与 registry 生命周期已经可建模、可索引、可回归；随后第六阶段也已继续把 `BattleNotifyService/BattleSession` 中的旧 child 兼容入口与 `sendAppear/sendDisappear` 的最后一层 legacy 分派清退掉。**


## 阶段六：清理旧入口与大分支


### 目标

让旧的中心化写法真正退场，而不是新旧并存。

### 要做的事

- 删除旧的私有 model 定义
- 删除已无必要的 `ObjectSource` 分支代码
- 删除 `sendAppear/sendDisappear` 内按类型大分派的旧逻辑
- 收缩 `SightSystem` 为薄门面

### 成果标准

- 新增一种对象时，主要工作变成：
  - 新增 `ISSightObject/ISSightLight` 实现类
  - 注册进 registry
  - 必要时绑定 child / light / sight container

### 阶段六当前落地状态（2026-05-07）

当前仓库已经完成第六阶段的**首轮 legacy 物理清退**，核心变化如下：

- `BattleNotifyService/BattleSession` 中残留的 `notifyBuffEffect`、`notifyPassitiveSkillLoad/UnLoad`、`sendPassiveSkillSnapshotToWatcher/UnloadToWatcher` 已物理删除，不再暴露旧 child 兼容 facade
- `BattleWorldLifecycleService.unregisterUnit(...)` 与 `SightSystem.onUnitRemoved(...)` 已调整为“先做对象化 Disappear，再回收 unit/object registry”，确保单位退场也能走统一 `ISSightObject` 发送链
- `SightSystem.sendAppear/sendDisappear(...)` 已收口为“registry object 优先 + `GameUnit` 批量发送”，不再保留 `Range/Link` 类型大分派与通用 `DisappearInfo` legacy fallback
- child、Range、Link、Unit 现在都通过统一的 registry/notify 组合完成视野进出协议分发；`sendDisappearInfo(...)` 只作为 `GameUnit` 进入 `SightNotifyService.sendUnitsDisappear(...)` 时的协议构包细节保留

这一轮之后，第六阶段更准确的状态应描述为：**Battle 层旧 child 兼容入口已经退场，`sendAppear/sendDisappear` 的最后一层 legacy 分派也已收口；当前尚未继续清退的，主要是 `RangeSightModel/LinkSightModel/VirtualSightModel` 这些仍留在 `SightSystem` 内部的运行时数据容器。**

---


## 11. 包结构建议

建议在 `scene-server` 内做如下收敛：

```text
sight/
  contract/
    ISSightLight.java
    ISSightObject.java
    SightObjectType.java
    SightContext.java
  registry/
    SightObjectRegistry.java
    SightLightRegistry.java
  notify/
    SightNotifyService.java
  object/
    GameUnitSightAdapter.java
    RangeSightObject.java
    LinkSightObject.java
    VirtualSightObject.java
    BuffSightObject.java
    PassiveSightObject.java
  cssight/
    CssSightMgr.java
    SightKey.java
    SightType.java
```

`SightSystem` 可以继续放在 `battle/system/`，但它应依赖上述模块，而不是自己再定义对象实现。

---

## 12. 风险与注意事项

## 12.1 最大风险：新旧链路并存过久

如果只新增接口，却不逐步移走旧分支，那么系统会进入“双轨长期并存”状态：

- 新对象走接口
- 旧对象走 `SightSystem` 分支

这会让复杂度进一步上升。  
因此必须在计划中明确“旧入口退场节点”。

## 12.2 最大技术风险：appear/disappear 顺序被破坏

尤其要小心：

- Range 与 Link 的先后关系
- child 在 parent 之前 disappear
- 重连时先主体、后附属状态的 catch-up 顺序

重构时必须把“协议顺序不变”列为硬验收项。

## 12.3 不要错误地让 child 重新进入主独立 diff

child 一旦重新以独立对象身份参加主距离判定，就会产生：

- 重复 appear
- 错误的可见性计算
- 父不可见、子仍可见的孤儿状态

这点必须严控。

## 12.4 不要为了长得像 C++ 而回退 Java 已有改进

以下语义应保留：

- `X/Z` 场景平面
- `watcherGuid` 参与的隐身判定
- `SightKey` 的 CAMP / OB / SPECIAL 容器分层

---

## 13. 验收标准

重构完成后，至少应满足以下标准：

### 13.1 可维护性标准

- 新增一种视野对象时，不需要修改 `SightSystem` 多处大分支
- 新人从接口即可快速找到：
  - 谁是 light
  - 谁是 object
  - 谁负责发送 appear/disappear

### 13.2 结构标准

- `SightSystem` 不再声明 `Range/Link/Virtual` 私有内部对象模型
- `SightSystem` 主要职责是装配、注册、生命周期驱动
- `CssSightMgr` 主要职责是 diff、child、watcher 索引、多 sight

### 13.3 行为标准

以下行为必须与现网语义保持一致：

- Hero/NPC 进入离开视野
- Range 创建/结束
- Link 创建/结束
- Virtual 对象 owner-only / level-wide / special-scope 可见性
- child 挂载当拍即时补发
- parent disappear 前 child 先 disappear
- watcher 断线 / 重连重建 AOI
- CAMP 多 light 并集
- OB 全图可见

---

## 14. 推荐实施顺序

若要实际开工，建议严格按下面顺序做：

1. **先立接口与 registry 骨架**
2. **先抽 `RangeSightObject`，因为它最接近 C++“既是 object 又是 light”**
3. **再抽 `LinkSightObject` 与 `VirtualSightObject`**
4. **再做 `GameUnitSightAdapter`**
5. **再回收 `onAppear/onDisappear` 到对象出口**
6. **最后处理 Buff / Passive child 对象化**
7. **最后删除旧分支与旧内部类**

不要一开始就先改 `GameUnit`，也不要一开始就先大改 `CssSightMgr.tick(...)`。

---

## 15. 最终建议

如果只用一句话给这次重构定调，我建议是：

> **把当前 Java 视野模块从“集中脚本式编排”重构为“接口契约清晰、对象语义自描述、管理器只做 AOI diff”的结构。**

更具体一点：

- 学 C++ 的地方：
  - `ISSightLight / ISSightObject` 两层契约
  - child 跟随父对象的语义
  - 对象级 appear/disappear 概念
- 不必照抄 C++ 的地方：
  - 裸 owner 指针
  - 纯对象布尔式 invisibility
  - 对象里直接写所有网络发送代码

最理想的最终状态不是“代码长得像 C++”，而是：

- **源码结构能一眼看出视野对象边界**
- **新增对象不再改漏**
- **`SightSystem` 明显变薄**
- **`CssSightMgr` 成为真正稳定的 AOI 内核**

---

## 16. 这份文档对应的后续动作建议

如果后续要继续落实，建议按下面两个动作推进：

### 动作 A：先出“最小类图 + 接口清单”

把：

- 新增类名
- 包路径
- 接口签名
- Registry 结构
- NotifyService 责任边界

再整理成一张更工程化的设计图。

### 动作 B：从 `RangeSightObject` 开始做第一轮真实重构

因为它最典型：

- 既是 `ISSightObject`
- 又是 `ISSightLight`
- 还涉及 camp extra light
- 还能覆盖 appear/disappear 与即时 seed

它最适合做重构试点，能最快检验新骨架是否靠谱。

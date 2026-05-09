# Java 视野接口化重构的最小类图、包结构与接口清单

> 文档定位：作为《`07-视野系统-Java按ISSightLight与ISSightObject回归接口式重构方案.md`》的配套落地稿。上一份文档回答"为什么要重构、目标架构是什么"；这份文档只回答三个更工程化的问题：**第一阶段最小该落哪些类、这些类放在哪些包、接口签名最小长什么样。**

---

## 1. 最小落地版的边界

这份"最小版"不是最终形态，而是**第一阶段可安全落地**的设计稿，边界如下：

- **不重写 `CssSightMgr` 的 diff / child / 多 sight 算法骨架**
- **不把 protobuf 拼装重新散回每个领域对象**
- **不要求 `GameUnit` 直接实现所有视野接口**
- **优先把 `RangeSightModel / LinkSightModel / VirtualSightModel` 从 `SightSystem` 内部类抽出来**
- **第一阶段只覆盖 `GameUnit / Range / Link / Virtual` 四类对象**

因此，这份设计稿的核心目标不是"一步到位做成完美架构"，而是：

> **先让 Java 视野模块重新拥有清晰的对象契约和稳定的包边界，再逐步清理 `SightSystem` 的脚本化分支。**

---

## 2. 第一阶段最小类图

### 2.1 最小关系图

```text
BattleSightTickSystem
    |
    v
SightSystem
    |- CssSightMgr
    |- SightContext
    |- SightNotifyService
    |- CssSightSourceAdapter
    |- SightObjectRegistry
    \- SightLightRegistry

CssSightSourceAdapter
    |- implements CssSightMgr.WatcherSource
    |- implements CssSightMgr.ObjectSource
    \- implements CssSightMgr.EventSink

SightObjectRegistry
    \- Map<Long, ISSightObject>
          |- GameUnitSightAdapter
          |- RangeSightObject
          |- LinkSightObject
          \- VirtualSightObject

SightLightRegistry
    \- Map<Long, ISSightLight>
          |- GameUnitSightAdapter
          \- RangeSightObject

CssSightMgr
    \- 只通过 CssSightSourceAdapter 读取 watcher/object/light 语义

ISSightObject
    |- 使用 SightContext 读取 battle/runtime 数据
    \- 委托 SightNotifyService 发送 appear/disappear

ISSightLight
    \- 使用 SightContext 提供 light 坐标与半径
```

### 2.2 这张图表达的关键取舍

- **`CssSightMgr` 先不直接依赖 registry**
  - 第一阶段保留 `WatcherSource / ObjectSource / EventSink` 三个入口，新增一个 `CssSightSourceAdapter` 作为兼容桥。
  - 这样可以先恢复对象契约，不必同步重写 `CssSightMgr` 主流程。

- **`ISSightObject` 先走单 watcher 回调**
  - 当前 `CssSightMgr.EventSink` 是"按 watcher 批量给 object 列表"。
  - 第一阶段最稳的适配方式是：`CssSightSourceAdapter` 在 `onAppear/onDisappear` 时，把每个 `objGuid` 分发给对应 `ISSightObject`，对象侧先实现单 watcher 版本回调。
  - 后续若需要批量优化，再把对象接口扩成 `Collection<Long> watcherGuids` 版本。

- **`SightNotifyService` 仍独立存在**
  - 这样可以恢复 C++ 那种"对象定义自己的出现/消失语义"，同时避免把 protobuf 拼装散落到 `GameUnitSightAdapter`、`RangeSightObject` 等类里。

---

## 3. 推荐包结构（最小落地版）

### 3.1 推荐目录树

```text
com/gzc/just/play/last/war/sceneserver/
├─ battle/system/
│  ├─ SightSystem.java                     // 保留：battle 视野装配门面
│  ├─ BattleSightTickSystem.java           // 保留：tick 阶段驱动
│  └─ SightNotifyService.java              // 新增：视野对象 appear/disappear 发送服务
│
└─ sight/
   ├─ api/
   │  ├─ ISSightLight.java                 // 新增：视野光源契约
   │  ├─ ISSightObject.java                // 新增：被观察对象契约
   │  ├─ SightContext.java                 // 新增：对象读取 battle/runtime 的统一上下文
   │  └─ SightObjectType.java              // 新增：对象类别枚举
   │
   ├─ bridge/
   │  └─ CssSightSourceAdapter.java        // 新增：新接口模型 -> 旧 Source 模式兼容桥
   │
   ├─ object/
   │  ├─ GameUnitSightAdapter.java         // 新增：GameUnit 的视野适配器（Object + Light）
   │  ├─ RangeSightObject.java             // 新增：Range 视野对象（Object + Light）
   │  ├─ LinkSightObject.java              // 新增：Link 视野对象（Object）
   │  └─ VirtualSightObject.java           // 新增：Virtual/Trap/PrivateEffect 视野对象（Object）
   │
   ├─ registry/
   │  ├─ SightObjectRegistry.java          // 新增：Object registry 接口
   │  ├─ SightLightRegistry.java           // 新增：Light registry 接口
   │  └─ DefaultSightRegistryCenter.java   // 新增：最小实现，同时承载 Object/Light 注册
   │
   └─ cssight/
      ├─ CssSightMgr.java                  // 现有：AOI diff / child / 多 sight
      ├─ SightKey.java                     // 现有：sight 容器 key
      └─ SightType.java                    // 现有：DEFAULT / CAMP / OB / SPECIAL
```

### 3.2 为什么这样拆包

- **`battle/system` 保留 `SightSystem` / `BattleSightTickSystem`**
  - 这符合当前工程已有的系统分层，不会因为视野重构把 battle 主流程类全部挪包。

- **`sight/api` 只放契约，不放实现**
  - 新人进入视野模块时，先看 `ISSightLight / ISSightObject / SightContext` 就能知道系统的对象边界。

- **`sight/object` 只放"谁在充当视野对象/光源"**
  - 这里不混入 diff 算法、registry、协议发送，防止职责再次发散。

- **`sight/bridge` 单独存在**
  - 这是最小版里非常关键的一层：它明确告诉后续维护者，当前阶段还处在"新对象契约接旧算法入口"的兼容期。

- **`sight/registry` 独立成层**
  - 这样新增对象时，工程动作会收敛成"新增实现类 + 注册"，而不是再回到 `SightSystem` 大量 `if/else`。

---

## 4. 最小类职责清单

| 类 / 接口 | 类型 | 第一阶段是否必需 | 职责 |
| --- | --- | --- | --- |
| `ISSightLight` | 接口 | 是 | 定义"谁提供视野、light 在哪里、light 半径多少" |
| `ISSightObject` | 接口 | 是 | 定义"谁被看见、坐标在哪、是否隐身、如何 appear/disappear" |
| `SightContext` | 上下文对象 | 是 | 给视野对象提供 battle/session/registry/runtime 访问能力 |
| `SightObjectType` | 枚举 | 是 | 收敛对象类型，替代 `SightSystem` 中散落的类型分支 |
| `SightObjectRegistry` | 接口 | 是 | 提供 `objGuid -> ISSightObject` 查询 |
| `SightLightRegistry` | 接口 | 是 | 提供 `objGuid -> ISSightLight` 查询 |
| `DefaultSightRegistryCenter` | 实现类 | 是 | 第一阶段最小实现；统一管理 object/light 注册表 |
| `CssSightSourceAdapter` | 兼容桥 | 是 | 把 registry/context 暴露成 `CssSightMgr` 需要的三个 Source/Sink 入口 |
| `SightNotifyService` | 服务类 | 是 | 承接 `GameUnit / Range / Link / Virtual` 的 appear/disappear 消息发送 |
| `GameUnitSightAdapter` | 适配器 | 是 | 让 `GameUnit` 以不污染领域模型的方式实现 Object + Light 语义 |
| `RangeSightObject` | 领域对象 | 是 | 承接当前 `RangeSightModel` 的注册、light、appear/disappear 语义 |
| `LinkSightObject` | 领域对象 | 是 | 承接当前 `LinkSightModel` 的位置、可见性与 child 关系 |
| `VirtualSightObject` | 领域对象 | 是 | 承接 trap/private effect/level object 一类的虚拟对象语义 |
| `CssSightMgr` | 算法管理器 | 保留 | 继续负责 diff / child / object->watchers 索引，不承担对象分类职责 |
| `SightSystem` | 门面类 | 保留 | 只做组装、注册、tick 驱动、battle 生命周期桥接 |

---

## 5. 当前对象到目标类的最小映射

| 当前承载点 | 目标类 | 是否同时实现 `ISSightLight` | 备注 |
| --- | --- | --- | --- |
| `GameUnit` + `SightSystem` 分支 | `GameUnitSightAdapter` | 是 | 玩家英雄 / NPC 通常既是 object 也是 light |
| `SightSystem.RangeSightModel` | `RangeSightObject` | 是 | 对齐 C++ RangeEffect 的"对象 + 额外 light"双重身份 |
| `SightSystem.LinkSightModel` | `LinkSightObject` | 否 | 主要承担对象展示与 child/依附语义 |
| `SightSystem.VirtualSightModel` | `VirtualSightObject` | 否 | 用于 trap/private effect/关卡对象等非传统单位 |

这张映射表的意义是：

- **先把 `SightSystem` 内部类抽成真正的对象类**
- **先把对象语义装进对象实现里，再清理 `SightSystem` 的类型分支**

---

## 6. 最小接口清单

### 6.1 `ISSightLight`

```java
package com.gzc.just.play.last.war.sceneserver.sight.api;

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

### 6.2 `ISSightObject`

> 注意：为了降低第一阶段改造面，这里先使用**单 watcher 回调**，由 `CssSightSourceAdapter` 负责把 `EventSink` 的批量结果拆分给对象。后续如果需要减少重复构包，再扩展批量 watcher 版本。

```java
package com.gzc.just.play.last.war.sceneserver.sight.api;

import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightKey;

public interface ISSightObject {
    long getSightGuid();

    SightObjectType getSightObjectType();

    double getSightX(SightContext ctx);

    double getSightZ(SightContext ctx);

    boolean isSightVisible(SightContext ctx);

    boolean isInvisibleTo(long watcherGuid, SightContext ctx);

    default boolean isInSightContainer(SightKey sightKey, SightContext ctx) {
        return false;
    }

    default boolean isAlwaysVisibleTo(long watcherGuid, SightContext ctx) {
        return false;
    }

    boolean isSensitive(SightContext ctx);

    void onAppearInSight(long watcherGuid, SightContext ctx);

    void onDisappearInSight(long watcherGuid, SightContext ctx);
}
```

### 6.3 `SightContext`

```java
package com.gzc.just.play.last.war.sceneserver.sight.api;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;

public final class SightContext {
    private final BattleSession session;
    private final UnitRegistry unitRegistry;
    private final BattlePlayerRuntimeService playerRuntimeService;
    private final SightNotifyService sightNotifyService;

    // 这里省略构造器与 getter
}
```

### 6.4 `SightObjectType`

```java
package com.gzc.just.play.last.war.sceneserver.sight.api;

public enum SightObjectType {
    UNIT,
    RANGE,
    LINK,
    VIRTUAL
}
```

### 6.5 `SightObjectRegistry`

```java
package com.gzc.just.play.last.war.sceneserver.sight.registry;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;

import java.util.Collection;

public interface SightObjectRegistry {
    void registerObject(ISSightObject sightObject);

    void unregisterObject(long objGuid);

    ISSightObject getObject(long objGuid);

    Collection<Long> snapshotObjectGuids();
}
```

### 6.6 `SightLightRegistry`

```java
package com.gzc.just.play.last.war.sceneserver.sight.registry;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;

public interface SightLightRegistry {
    void registerLight(ISSightLight sightLight);

    void unregisterLight(long objGuid);

    ISSightLight getLight(long objGuid);
}
```

### 6.7 `DefaultSightRegistryCenter`

```java
package com.gzc.just.play.last.war.sceneserver.sight.registry;

import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightLight;
import com.gzc.just.play.last.war.sceneserver.sight.api.ISSightObject;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DefaultSightRegistryCenter implements SightObjectRegistry, SightLightRegistry {
    private final Map<Long, ISSightObject> objects = new ConcurrentHashMap<>();
    private final Map<Long, ISSightLight> lights = new ConcurrentHashMap<>();

    @Override
    public void registerObject(ISSightObject sightObject) { }

    @Override
    public void unregisterObject(long objGuid) { }

    @Override
    public ISSightObject getObject(long objGuid) { return objects.get(objGuid); }

    @Override
    public Collection<Long> snapshotObjectGuids() { return Collections.unmodifiableSet(objects.keySet()); }

    @Override
    public void registerLight(ISSightLight sightLight) { }

    @Override
    public void unregisterLight(long objGuid) { }

    @Override
    public ISSightLight getLight(long objGuid) { return lights.get(objGuid); }
}
```

### 6.8 `CssSightSourceAdapter`

```java
package com.gzc.just.play.last.war.sceneserver.sight.bridge;

import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightLightRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.registry.SightObjectRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;

public final class CssSightSourceAdapter {
    private final SightContext ctx;
    private final SightObjectRegistry objectRegistry;
    private final SightLightRegistry lightRegistry;

    // 对外暴露 watcherSource/objectSource/eventSink 三个适配视图
}
```

这个类不应该承载业务规则，它只做三件事：

- 把 registry 里的对象/light 暴露给 `CssSightMgr`
- 把 watcher 运行态（hero、OB、visible set）转成 `WatcherSource`
- 把 `EventSink#onAppear/onDisappear` 分发给对应 `ISSightObject`

---

## 7. 最小实现类清单

### 7.1 `GameUnitSightAdapter`

职责：

- 包装 `GameUnit`
- 提供 `UNIT` 的 object 语义
- 提供英雄/NPC 作为 light 的坐标与半径
- appear/disappear 时委托 `SightNotifyService` 发送 GOAppear / GODisappear / Buff / Passive 等快照

### 7.2 `RangeSightObject`

职责：

- 替代 `SightSystem` 内部的 `RangeSightModel`
- 自己维护位置、owner/camp/sightKey、可见性、light 半径
- appear/disappear 时发送 `RangeEffect` 相关协议
- 如需要 child，对外仅暴露父 guid，由 `SightSystem` 负责调用 `CssSightMgr.bindChild(...)`

### 7.3 `LinkSightObject`

职责：

- 替代 `SightSystem` 内部的 `LinkSightModel`
- 坐标可取 target 的实时位置，target 丢失时回退 beginPos
- appear/disappear 时发送 link 开始/结束消息
- 作为 child 或独立 object 的归属关系由 `SightSystem` 注册时确定

### 7.4 `VirtualSightObject`

职责：

- 替代 `VirtualSightModel`
- 用于 trap/private effect/level object 等非 `GameUnit` 对象
- 允许实现 owner-only、camp-only、special-sight-only 等自定义可见规则

---

## 8. `SightSystem` 在最小版里还剩什么

完成第一阶段后，`SightSystem` 的职责应收敛为：

- **对象注册门面**
  - `registerGameUnitSight(...)`
  - `registerRangeSight(...)`
  - `registerLinkSight(...)`
  - `registerVirtualSight(...)`

- **light 注册门面**
  - 根据对象类型决定是否同步注册到 `SightLightRegistry`

- **child 关系维护**
  - 继续调用 `CssSightMgr.bindChild/unbindChild`

- **watcher 生命周期处理**
  - 玩家上线、离线、重连、退出 battle 时更新 watcher 运行态

- **tick 驱动**
  - 使用 `CssSightSourceAdapter` 组装好的 `WatcherSource/ObjectSource/EventSink` 调 `cssSightMgr.tick(...)`

也就是说，最小版之后的 `SightSystem` 不应该再保留：

- 大段 `getX/getZ/isVisible/isInvisible` 类型分支
- 大段 `sendAppear/sendDisappear` 中的对象分类发送分支
- `RangeSightModel / LinkSightModel / VirtualSightModel` 私有内部类

---

## 9. 最小落地顺序

### 9.1 先立骨架

新增：

- `ISSightLight`
- `ISSightObject`
- `SightContext`
- `SightObjectType`
- `SightObjectRegistry`
- `SightLightRegistry`
- `DefaultSightRegistryCenter`
- `CssSightSourceAdapter`
- `SightNotifyService`

### 9.2 再抽对象

把 `SightSystem` 中的：

- `RangeSightModel`
- `LinkSightModel`
- `VirtualSightModel`

抽成独立类，并接入 registry。

## 9.5 第一阶段实际落地状态（2026-04-29）

按这份清单往仓库落代码时，当前先完成的是**更小一刀的 phase-1 skeleton**，而不是一次把整张清单全部实现。

### 已落地

- `ISSightLight`
- `ISSightObject`
- `SightContext`
- `SightObjectRegistry`
- `SightLightRegistry`
- `DefaultSightRegistryCenter`
- `CssSightSourceAdapter`
- `SightSystem` 对 `sightRegistryCenter` / `sightContext` / `sourceAdapter` 的接线
- 定向测试：`DefaultSightRegistryCenterTest`、`CssSightSourceAdapterTest`

### 暂未落地

- `SightObjectType`

### 当前工程口径

因此，这份"最小类图"现在应理解成：

- **上半部分（接口、context、registry、bridge）已经进入代码库**
- **第二阶段的 `RangeSightObject / LinkSightObject / VirtualSightObject` 已经进入代码库，并已接到 `registry + CssSightSourceAdapter`**
- **第三阶段的 `GameUnitSightAdapter` 已开始接线：单位注册/注销已同步维护 object/light registry，单位 object/light 语义已开始从 `SightSystem.objectSource` 下沉到 adapter**
- **第四阶段的 `SightNotifyService` 也已进入代码库，并被 `GameUnitSightAdapter / RangeSightObject / LinkSightObject` 与 `SightSystem` 的 seed/unregister/dispatch 路径复用**
- **第五阶段的 `BuffSightObject / PassiveSightObject` 也已进入代码库，并通过 `SightSystem.registerBuffSightObject/registerPassiveSightObject + bindChild(...)` 接到 parent-child 视野链**
- **当前已完成的，还包括 `BattleNotifyService/BattleSession` 中旧 child 兼容入口的物理清退，以及 `sendAppear/sendDisappear` 末层 legacy 分派向 registry-first dispatch 的收口**





这也是当前更稳妥的切法：先把 `CssSightMgr` 前面的接口层和注册层立住，再逐步把 `GameUnit / Range / Link / Virtual` 从 `SightSystem` 大分支里迁出来。

### 第二阶段 / 第三阶段补充状态（2026-04-29）

- 已新增对象类：
  - `GameUnitSightAdapter`
  - `RangeSightObject`
  - `LinkSightObject`
  - `VirtualSightObject`
- `SightSystem` 已在：

  - `onUnitRegistered(...)`
  - `registerOrUpdateRangeModelInternal(...)`
  - `registerOrUpdateLinkModel(...)`
  - `registerOrUpdateVirtualModel(...)`
  内部构造对象实例并注册到 `sightRegistryCenter`

- 其中 `RangeSightObject` 已同时作为 `ISSightLight` 接入 `registerLight/unregisterLight`
- 注销清理也已补到：
  - `unregisterRangeModelInternal(...)`
  - `unregisterLinkModel(...)`
  - `unregisterVirtualModel(...)`
  - `onUnitRemoved(...)` 内的 Link 回收路径
- 当前尚未删除 `RangeSightModel/LinkSightModel/VirtualSightModel` 这些旧容器；它们暂时仍承担 seed/buildMsg/回收辅助的运行时数据职责
- 定向回归已覆盖：`DefaultSightRegistryCenterTest`、`CssSightSourceAdapterTest`、`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest`



### 9.3 然后接入 `GameUnit`

- 为英雄 / NPC 建立 `GameUnitSightAdapter`
- 原 `SightSystem` 中与单位相关的坐标、隐身、appear/disappear 分支逐步下沉到 adapter

### 9.4 最后削薄旧入口

- 删除旧的 `ObjectSource` 大分支实现
- 删除 `sendAppear/sendDisappear` 的对象分类拼装逻辑
- 把旧的 `objSnapshot` / 各类 model map 收敛到 registry + runtime 索引

---

## 10. 这份"最小版"解决了什么

如果这份设计按第一阶段落地，最直接的收益有四个：

- **新人终于可以先看接口，再看实现，而不是先钻 `SightSystem` 巨型分支**
- **新增一种视野对象时，动作收敛成"新增类 + 注册"，而不是搜全类补 if/else**
- **`CssSightMgr` 继续稳定承担 AOI 算法，不必在第一阶段承受大改风险**
- **后续若要继续向 C++ `ISSightLight / ISSightObject` 语义对齐，已经具备稳定的源码承载点**

这正是第一阶段最应该追求的结果：

> **不是一次做完所有重构，而是先把"对象契约"和"代码入口"这两个最糟糕的问题修正过来。**

---

## 11. 最终代码结构说明（2026-05-09 更新）

### 11.1 接口化重构完成状态

视野系统接口化重构已全部完成，包括以下六个阶段：

| 阶段 | 内容 | 状态 |
| --- | --- | --- |
| 第一阶段 | 接口骨架（`ISSightLight`/`ISSightObject`/`SightContext`/`SightObjectRegistry`/`SightLightRegistry`/`DefaultSightRegistryCenter`/`CssSightSourceAdapter`） | ✅ 已完成 |
| 第二阶段 | 对象类抽取（`RangeSightObject`/`LinkSightObject`/`VirtualSightObject`）并接入 registry | ✅ 已完成 |
| 第三阶段 | `GameUnitSightAdapter` 接入单位注册/注销，object/light 语义从 `SightSystem` 下沉到 adapter | ✅ 已完成 |
| 第四阶段 | `SightNotifyService` 统一承接 appear/disappear 发送，`sendAppear/sendDisappear` 改为 registry-first dispatch | ✅ 已完成 |
| 第五阶段 | `BuffSightObject`/`PassiveSightObject` 接入 parent-child 视野链 | ✅ 已完成 |
| 第六阶段 | 删除 `BattleNotifyService`/`BattleSession` 中旧 child 兼容入口，清退 legacy 分派逻辑 | ✅ 已完成 |

### 11.2 最终包结构与类清单

```
com/gzc/just/play/last/war/sceneserver/
├─ battle/system/
│  ├─ SightSystem.java                     // 保留：battle 视野装配门面
│  ├─ BattleSightTickSystem.java           // 保留：tick 阶段驱动
│  └─ SightNotifyService.java              // 新增：视野对象 appear/disappear 发送服务
│
└─ sight/
   ├─ api/
   │  ├─ ISSightLight.java                 // 新增：视野光源契约
   │  ├─ ISSightObject.java                // 新增：被观察对象契约
   │  ├─ SightContext.java                 // 新增：对象读取 battle/runtime 的统一上下文
   │  └─ SightObjectType.java              // 新增：对象类别枚举
   │
   ├─ bridge/
   │  └─ CssSightSourceAdapter.java        // 新增：新接口模型 -> 旧 Source 模式兼容桥
   │
   ├─ object/
   │  ├─ GameUnitSightAdapter.java         // 新增：GameUnit 的视野适配器（Object + Light）
   │  ├─ RangeSightObject.java             // 新增：Range 视野对象（Object + Light）
   │  ├─ LinkSightObject.java              // 新增：Link 视野对象（Object）
   │  ├─ VirtualSightObject.java           // 新增：Virtual/Trap/PrivateEffect 视野对象（Object）
   │  ├─ BuffSightObject.java              // 新增：Buff 视野对象（Object）
   │  └─ PassiveSightObject.java           // 新增：Passive 视野对象（Object）
   │
   ├─ registry/
   │  ├─ SightObjectRegistry.java          // 新增：Object registry 接口
   │  ├─ SightLightRegistry.java           // 新增：Light registry 接口
   │  └─ DefaultSightRegistryCenter.java   // 新增：最小实现，同时承载 Object/Light 注册
   │
   └─ cssight/
      ├─ CssSightMgr.java                  // 现有：AOI diff / child / 多 sight
      ├─ SightKey.java                     // 现有：sight 容器 key
      └─ SightType.java                    // 现有：DEFAULT / CAMP / OB / SPECIAL
```

### 11.3 关键设计决策与收益

1. **保留 `CssSightMgr` 算法骨架**：不重写 C++ 移植过来的 AOI diff 算法，通过 `CssSightSourceAdapter` 兼容桥接新接口层
2. **对象契约优先**：所有视野对象统一实现 `ISSightObject`/`ISSightLight`，appear/disappear 语义内聚在对象内部
3. **注册中心统一管控**：`DefaultSightRegistryCenter` 统一管理 object/light 注册表，`SightSystem` 不再维护分散的 Map
4. **发送服务独立**：`SightNotifyService` 统一承接协议拼装与下发，避免 protobuf 逻辑散落到领域对象
5. **legacy 兼容入口已清除**：`BattleNotifyService`/`BattleSession` 中的 `notifyBuffEffect`、`notifyPassitiveSkillLoad/UnLoad` 等旧入口已物理删除

### 11.4 迁移对照说明

| 原实现 | 新实现 | 说明 |
| --- | --- | --- |
| `SightSystem.RangeSightModel`（内部类） | `RangeSightObject` | 抽为独立类并接入 `ISSightObject`/`ISSightLight` |
| `SightSystem.LinkSightModel`（内部类） | `LinkSightObject` | 抽为独立类并接入 `ISSightObject` |
| `SightSystem.VirtualSightModel`（内部类） | `VirtualSightObject` | 抽为独立类并接入 `ISSightObject` |
| `SightSystem` 内联 appear/disappear 分支 | `SightNotifyService` | 统一发送服务，对象通过 `onAppearInSight`/`onDisappearInSight` 回调 |
| `SightSystem` 维护多个 Map | `DefaultSightRegistryCenter` | 统一注册中心，提供 `objectToSightRefs` 管控多 sight 容器（MAX_SIGHTS_PER_OBJECT=3） |
| `GameUnit` 直接参与视野逻辑 | `GameUnitSightAdapter` | 适配器模式，避免污染领域模型 |**

## 背景与范围

这篇文档专门回答一个更偏 **review / 理解源码** 的问题：

> **C++ `SceneServer` 的视野模块到底是怎么工作的？为什么它不是常见的格子 AOI，而是 `CSSight + CSSightMgr + ISSightObject/ISSightLight` 这套组织方式？**

本文重点解释：

- `CSSight`、`CSSightMgr`、`ISSightObject`、`ISSightLight` 的职责分层
- `childSet`、`sightArray[3]`、`owner==pSight` 这些最容易看懵的运行时语义
- watcher 新加入时的补发链、心跳中的增量 diff 链、对象进出视野系统时的时序
- 这套实现背后的设计动机、优点、局限，以及在 Java 迁移时最应该保住的语义

本文不重点展开：

- 每一种具体协议字段的业务含义
- Java 当前 `SightSystem` 的实现细节
- 隐身完整规则全集以外的其它技能/数值系统细节

---

## 结论摘要

- **C++ 视野模块不是“按格子维护 who-can-see-who 的完整网格表”，而是“按 sight 容器聚合可见范围，再按对象做历史 diff”。**
- **`CSSight` 表示一个视野容器。** 它里面既有 watcher，也有 sight light；某对象是否在该 sight 中，本质上是“这个 sight 的任一 light 是否能照到该对象”。
- **`CSSightMgr` 是全局调度器。** 它不负责组包协议，而是负责维护对象当前落在哪些 sight 中，以及何时触发 `OnAppearInSight / OnDisappearInSight`。
- **`AddWatcherAndCheck(...)` 不是普通 diff，而是 watcher 新加入时的 catch-up。** 它会拿“当前世界状态”给这个 watcher 补一遍快照。
- **`CheckObjectInSight(...)` 才是运行时 diff 主链。** 它拿“当前计算结果”对比 `sightArray[3]` 中缓存的历史结果，只在状态发生变化时触发 appear/disappear。
- **`childSet` 的语义不是对象树，而是“父对象可见性变化时要顺带同步的一组附属状态对象”。** 被动、Buff、Link 都在用这套机制。
- **`owner==pSight` 是一个很关键的旁路语义。** 某对象一旦被作为 sight light 挂进某个 sight，就会被视为“属于这个 sight”，从而不再依赖空间距离判断也能对该 sight watcher 可见。
- **系统在实时性上做了明显分层。** `Sensitive` 对象每帧检查，`Insensitive` 对象默认每 500ms 检查一次，说明它不是追求所有对象都高频精确，而是把预算优先给英雄等关键对象。

---

## 关键类与职责

### 1. `CSSBattle`

`CSSBattle` 是视野系统在战斗层的总入口，主要负责两件事：

- 管理 camp -> `CSSight` 的映射（`m_pSightMap`）
- 把单位/特效/玩家加入或移出 sight 系统

典型入口：

- `GetSightByCamp(...)`
- `AddISSUserToSight(...)`
- `RemoveISSUserToSight(...)`
- `AddSightObject(...)`
- `AddChildSightObject(...)`
- `AddSightLight(...)`
- `RemoveSightObject(...)`
- `RemoveSightLight(...)`

可以把 `CSSBattle` 理解成：

- **业务层调度入口**：什么时候把什么东西纳入 AOI
- **广播层桥接点**：拿可见集去发消息

#### `GetSightByCamp` 函数详解

**函数签名**：
```cpp
CSSight* CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild = FALSE, bool bIfOBSight = FALSE)
```

**参数含义**：
- `eCamp`：阵营枚举值（`eGOCamp_AllEnemy = -1`、`eGOCamp_AllPeace = 0`、`eGOCamp_1` 到 `eGOCamp_6`）
- `bIfAutoBuild`：如果为 `TRUE`，当阵营视野不存在时自动创建
- `bIfOBSight`：如果为 `TRUE`，设置返回的视野为 OB（观察者）类型

**返回值**：
- 成功：返回 `CSSight*`（阵营视野指针）
- 失败：返回 `NULL`（当 `bIfAutoBuild=FALSE` 且阵营视野不存在时）

**实现逻辑**（对应 `SSBattle.cpp` 第 934-961 行）：
1. 从 `m_pSightMap` 中查找指定阵营的 `CSSight*`
2. 如果找到：
   - 如果 `bIfOBSight=true`，设置 `iter->second->m_sightType = ESightType_OB`
   - 返回 `iter->second`
3. 如果没找到且 `bIfAutoBuild=true` 且 `eCamp != eGOCamp_AllEnemy`：
   - 创建新的 `CSSight*`：`CSSight* pSight = m_pSightMgr->CreateSight()`
   - 存入 `m_pSightMap[eCamp] = pSight`
   - 如果 `bIfOBSight=true`，设置 `pSight->m_sightType = ESightType_OB`
   - 返回 `pSight`
4. 否则（`bIfAutoBuild=false` 或 `eCamp == eGOCamp_AllEnemy`）：
   - 返回 `NULL`

**调用点分析**（完整调用流程逻辑链条）：
1. **`AddISSUserToSight`（第 975 行）**：添加用户到阵营视野
   - 调用：`GetSightByCamp(eCamp, TRUE, bIfOBSight)`
   - 如果返回非 `NULL`，则调用 `m_pSightMgr->AddWatcherAndCheck(pSight, pIUser)`
   - **Java 对应**：`SightSystem.addWatcher(...)` 方法
2. **`RemoveISSUserToSight`（第 985 行）**：从阵营视野移除用户
   - 调用：`GetSightByCamp(eCamp)`
   - 如果返回非 `NULL`，则调用 `pSight->RemoveWatcher(pWatcher)`
   - **Java 对应**：`SightSystem.removeWatcher(...)` 方法
3. **`AddSightLight`（第 1015 行）**：添加视野光源（如 Range 效果）
   - 调用：`GetSightByCamp(eCamp, true)`
   - 如果返回非 `NULL`，则调用 `pSight->AddSightLight(pLight, pAsSightObj)`
   - **Java 对应**：`SightSystem.registerRange(...)` 方法
4. **`RemoveSightLight`（第 1025 行）**：移除视野光源
   - 调用：`GetSightByCamp(eCamp)`
   - 如果返回非 `NULL`，则调用 `pSight->RemoveSightLight(pLight, pAsSightObj)`
   - **Java 对应**：`SightSystem.unregisterRange(...)` 方法

### 2. `CSSight`

`CSSight` 是单个视野容器。

它内部维护两类数据：

- `m_watcherVec`：谁在看这个 sight
- `m_sightLishtMap`：这个 sight 有哪些 light 在提供视野

它回答的核心问题是：

> **“对这个 sight 而言，某对象现在是否应该可见？”**

### 3. `CSSightMgr`

`CSSightMgr` 是整个视野模块的调度中心。

它维护：

- `m_SightVec`：全部 sight 容器
- `m_SightObjectMap`：全部受管理对象及其运行时信息
- `m_lastHeartBeatTime`：非敏感对象上次低频重算时间

它负责的不是“算几何细节”，而是：

- 记录对象历史上在哪些 sight 中出现过
- 让新增 watcher 能拿到当前世界快照
- 在心跳里做当前状态 vs 历史状态的 diff
- 在 diff 发生时触发对象自己的 `OnAppearInSight / OnDisappearInSight`

### 4. `SSightObjectInfo`

这是 `CSSightMgr` 内部最重要的运行时结构：

- `childSet`：父对象绑定的附属视野对象集合
- `sightArray[3]`：该对象当前处于哪些 sight 中的历史缓存

它不是“对象业务数据”，而是 **AOI 运行时 cache**。

### 5. `ISSightObject`

只要一个对象希望被视野系统管理，它就要实现 `ISSightObject`。

关键接口：

- `OnAppearInSight(...)`
- `OnDisappearInSight(...)`
- `GetSightPosX/Y()`
- `GetSightObjectType()`
- `IfInvisible()`

这里最重要的认知是：

- **视野系统不关心协议细节**
- **对象自己知道“我出现/消失时该发什么消息”**

### 6. `ISSightLight`

`ISSightLight` 代表“谁提供视野”。

核心接口只有三个：

- `GetSightX()`
- `GetSightY()`
- `GetLightDistance()`

再由默认实现的 `IsInSight(x, y)` 完成圆形半径判断。

### 6.1 `ISSightLight / ISSightObject -> Java` 承载点方法级对照表

#### 先说结论

Java 这版**没有**照着 C++ 再造两个一模一样的接口：

- 没有单独的 Java `ISSightLight`
- 也没有单独的 Java `ISSightObject`

它的做法是把职责拆进：

- `CssSightMgr.WatcherSource`
- `CssSightMgr.ObjectSource`
- `CssSightMgr.EventSink`
- `SightSystem.sendAppear/sendDisappear(...)`
- `GameUnit / RangeSightModel / LinkSightModel / VirtualSightModel`

所以迁移时最容易踩的坑不是“类名没对上”，而是误以为 Java 也应该保留“一对象实现两个接口”的原形结构。

#### `ISSightLight` 方法级对照

| C++ `ISSightLight` 方法 | C++ 语义 | Java 承载点 | 当前 Java 实际落点 | 迁移理解 |
| --- | --- | --- | --- | --- |
| `GetSightX()` | 返回 light 的 X 坐标 | `CssSightMgr.ObjectSource#getX(lightObjGuid)`，以及 `WatcherSource#getObserverObjGuid(...)` 后再取观察者坐标 | `SightSystem` 里的 `objectSource.getX(...)`；hero light 通过 `playerToHeroObjGuid -> GameUnit.getPosX()`，range light 通过 `RangeSightModel.pos.getX()` | Java 不把坐标直接绑在 light 接口上，而是统一改成“按 `objGuid` 查位置” |
| `GetSightY()` | 返回 light 的 Y 坐标 | `CssSightMgr.ObjectSource#getZ(lightObjGuid)` | `SightSystem` 里的 `objectSource.getZ(...)`；对应 `GameUnit.getPosZ()` / `RangeSightModel.pos.getZ()` | **注意 Java 场景平面是 `X/Z`，这里不是 `Y`，而是 `Z`。** |
| `GetLightDistance()` | 返回 light 半径 | `WatcherSource#getSightRange(watcherGuid)` + `ObjectSource#getLightRange(lightObjGuid)` | watcher 自身英雄 light 走 `SightSystem.getSightRange(observer)`；额外 light（如 `RangeEffect`）走 `objectSource.getLightRange(...)` | Java 把“观察者自身视野半径”和“额外 light 半径”拆成了两条入口 |
| `IsInSight(x, y)` | 用 light 坐标 + 半径判断目标是否在视野内 | 无单独默认方法；逻辑内联在 `CssSightMgr.doSightDiff(...)` | `doSightDiff(...)` 里对普通 watcher 做 `dx*dx + dz*dz <= r2`，对 CAMP sight 做多 light 并集遍历 | Java 没保留一个可复用接口默认实现，而是把判定直接收进 diff 主循环 |

#### `ISSightObject` 方法级对照

| C++ `ISSightObject` 方法 | C++ 语义 | Java 承载点 | 当前 Java 实际落点 | 迁移理解 |
| --- | --- | --- | --- | --- |
| `OnAppearInSight(users)` | 对新可见 watcher 发 appear 快照 | `CssSightMgr.EventSink#onAppear(...)` + `SightSystem.sendAppear(...)` | `CssSightMgr.tick(...)` 产出 appear diff，`sink.onAppear(...)` 转到 `SightSystem.sendAppear(...)`，再补 `GOAppear/Range/Link/Buff/Passive/HeroInfo/State` | Java 把“对象自己发 appear”改成了“管理器产出 diff，`SightSystem` 统一发快照” |
| `OnDisappearInSight(users)` | 对离开视野 watcher 发 disappear 快照 | `CssSightMgr.EventSink#onDisappear(...)` + `SightSystem.sendDisappear(...)` | `CssSightMgr.tick(...)` 产出 disappear diff，`sink.onDisappear(...)` 转到 `SightSystem.sendDisappear(...)` | Java 同样把对象回调改成了统一路由出口 |
| `GetSightPosX()` | 返回对象可见性判断所用 X | `CssSightMgr.ObjectSource#getX(objGuid)` | `SightSystem.objectSource.getX(...)`；具体对象可来自 `GameUnit`、`RangeSightModel`、`LinkSightModel`、`VirtualSightModel` | Java 把“对象自己给坐标”改成了“对象注册表按 `objGuid` 给坐标” |
| `GetSightPosY()` | 返回对象可见性判断所用 Y | `CssSightMgr.ObjectSource#getZ(objGuid)` | `SightSystem.objectSource.getZ(...)` | 同样发生了 **`Y -> Z`** 的平面坐标换轴 |
| `GetSightObjectType()` | 区分 `Sensitive/Insensitive`，控制刷新节拍 | `CssSightMgr.ObjectSource#isSensitive(objGuid)` | `SightSystem.objectSource.isSensitive(...)`；hero / moving / invisible-for-sight 单位倾向 `Sensitive` | Java 没保留 enum 方法，而是直接用布尔型 `isSensitive(...)` 承载调度意图 |
| `IfInvisible()` | 对视野层声明“当前不可见” | `CssSightMgr.ObjectSource#isInvisible(watcherGuid, objGuid)` | `SightSystem.objectSource.isInvisible(...)`；整合了隐身 buff、OB 特权、同阵营可见、反隐能力等 | Java 比 C++ 多了一层 **watcher 维度**，不再是纯对象自身布尔值 |
| `SetOwner(CSSight*) / GetOwner()` | 记录对象隶属哪个 sight 容器；命中 `owner==pSight` 时强制可见 | `CssSightMgr.ObjectSource#isInSightContainer(...)` + `isAlwaysVisibleToWatcher(...)` + `SightSystem.resolveWatcherSightKey(...)` | `SightSystem.objectSource.isInSightContainer(...)` 处理 CAMP/SPECIAL 容器归属；`isAlwaysVisibleToWatcher(...)` 处理 owner-only / caster-visible 一类强制可见 | Java 没保留对象上的 `mOwner` 指针，而是改成 **`sightKey/container` 归属语义** |

#### 一句话解释“为什么 Java 不再做两个接口”

因为 Java 这版把 C++ 的“对象自己带视野接口 + 对象自己带 appear/disappear 回调”重组为了：

1. `CssSightMgr` 负责 **diff 与容器算法**
2. `ObjectSource/WatcherSource` 负责 **提供位置、半径、隐身、container 归属等查询能力**
3. `EventSink + SightSystem.sendAppear/sendDisappear(...)` 负责 **把 diff 变成真实协议快照**

所以它更像是：

> **C++ 的接口式对象模型，被 Java 改写成“管理器 + 查询接口 + 统一事件出口”的数据驱动模型。**

#### 迁移时最值得死记的 4 个口径

- **不要硬找 Java 版 `ISSightLight` 类。** 它是被拆到 `WatcherSource/ObjectSource` 里的 light 语义。
- **不要硬找 Java 版 `ISSightObject` 类。** 它是被拆到 `ObjectSource + EventSink + sendAppear/sendDisappear` 里的 object 语义。
- **不要忽略 `Y -> Z`。** C++ 视野平面常写 `X/Y`，Java 当前承载平面是 `X/Z`。
- **不要把 `owner` 理解成 Java 对象字段。** 在 Java 里它已经重构成 `SightKey + isInSightContainer/isAlwaysVisibleToWatcher` 的容器归属规则。

### 7. 典型实现者

- `CSSGameUnit`：既是 `ISSightObject`，又通常是 `ISSightLight`
- `CSSHero`：覆盖 `GetSightObjectType()` 为 `Sensitive`，并在 `OnAppearInSight` 中补更多 Hero 私有快照
- `CSSPassiveSkill`：作为 child sight 对象挂到主人身上
- `CSSSkillEffect_Buf`：作为 child sight 对象挂到目标身上
- `CSSSkillEffect_Link`：作为 child sight 对象挂到 target 身上
- `CSSSkillEffect_Range`：既是独立 `ISSightObject`，又是 `ISSightLight`

---

## 核心数据结构到底是什么意思

### 1. `m_pSightMap`：camp -> sight 容器

在 `CSSBattle::GetSightByCamp(...)` 中，battle 维护了 `camp -> CSSight` 的映射。

这说明 C++ 的 sight 组织方式不是“每个 watcher 一个 sight”，而是：

- **同 camp 的 watcher 共用一个 sight 容器**
- 该 camp 下所有 light 的可见范围做并集
- watcher 只是这个 sight 的订阅者

所以它天然更像：

> **阵营视野 / 频道视野 / 特殊视角容器**

而不是“每人一套 AOI 网格”。

### 2. `m_sightLishtMap`：这个 sight 的视野光源集合

`CSSight::IsInSight(...)` 的关键逻辑是：

```text
没有 watcher -> false
如果是 OB sight -> true
如果对象不可见 -> false
否则只要任一 light 能看到对象坐标 -> true
```

所以它本质上做的是：

> **一个 sight 内所有视野光源覆盖区域的并集判定。**

这和常见“每个玩家单独算可见集”最大的不同是：

- 同 camp watcher 复用一套容器
- light 是贡献视野的人
- watcher 是消费可见集的人

### 3. `sightArray[3]`：历史可见性缓存，而不是配置表

`SSightObjectInfo.sightArray[3]` 是这套系统最值得特别解释的数据结构。

它的真实含义不是“对象所属阵营”，也不是“对象静态配置支持哪些 sight”，而是：

> **这个对象上一次 heartbeat / 插入时，已经确认自己当前处于哪些 sight 中。**

它有三个直接用途：

- 给 `CheckObjectInSight(...)` 做历史对比，决定是否需要发增量消息
- 给 `AddChildSightObject(...)` 做即时挂载时复用父对象当前已可见的 sight
- 给 `RemoveSightObject(...)` / `RemoveChildSightObject(...)` 找出当前该向哪些 watcher 发 disappear

#### 为什么是固定 3 槽？

从实现可以直接看到：

- `AddSight()` 只在数组里找空位写入
- `RemoveSight()` 直接清空命中的槽位
- 没有动态扩容，没有复杂容器操作

这说明设计目标是：

- **极轻量**
- **低分配**
- **快速判断**

结合 battle 当前的 sight 组织方式，可推断作者认为：

- 一个对象同时落入的 sight 数量非常有限
- 用小数组比 `set/vector` 更便宜
- 这更像一个性能导向的 runtime cache，而不是完全泛化的数据结构

#### 为什么可能正好是 3？

源码没有直接写注释说明“为什么是 3”，但从当前结构可推断它至少要覆盖：

- 本 camp sight
- 敌 camp sight / 其它 camp sight
- OB sight

因此 **3 更像是按现有业务模型估出来的上界，而不是抽象层面的无限泛化设计。**

### 4. `childSet`：附属可见性对象集合，不是对象树

`childSet` 最容易被误解成“父子对象树”。

但从它的使用方式看，它的真实语义是：

> **“父对象出现/消失时，应该顺带给同一批 watcher 做 appear/disappear 的附属状态对象集合。”**

典型成员：

- 被动技能 `CSSPassiveSkill`
- Buff `CSSSkillEffect_Buf`
- Link `CSSSkillEffect_Link`

这类对象的共同点是：

- 它们确实需要对客户端同步
- 但它们通常不需要自己独立做空间判定
- 它们应该跟着某个主体对象的可见性一起出现/消失

也就是说，`childSet` 更接近：

- **附属表现层对象列表**
- **挂件/状态/持续效果的可见性托管机制**

而不是一般意义上的 scene graph。

### 5. `owner==pSight`：直接属于某个 sight 的快速通道

这是 review 时最容易忽略、但实际上最关键的一条语义。

在 `CSSight::AddSightLight(...)` 里：

- `pAsSightObj->SetOwner(this)`
- 同时把 `pISightLight` 放入 `m_sightLishtMap`

之后在很多地方都会看到：

```text
if (pObject->GetOwner() == pSight || pSight->IsInSight(pObject))
```

它表示：

- **对象如果已经被标记为“属于这个 sight”**，那它就不需要再过普通空间判定
- 这给了某些对象“只要挂进该 sight，就强制对这个 sight 可见”的能力

最典型的就是 `RangeEffect`：

- 它既作为 `SightLight` 提供同 camp 视野
- 又作为 `SightObject` 需要自己出现在该 camp watcher 眼里
- 因此把自己挂到这个 sight 的 owner 上，能保证它**不依赖坐标判定**也被该 sight 看见

这个设计非常巧妙，因为它把两种语义合成到一条通路里：

- “我给这个 sight 提供 light”
- “我自己也属于这个 sight”

---

## 核心算法与调用链

## 1. 单位/对象进入战斗时：先加 light，再加 object

### 主链

```text
CSSBattle::EnterBattle(pcGO)
  -> 如果 GetLightDistance() > 0
       AddSightLight(pcGO, pcGO, camp)
         -> GetSightByCamp(camp, true)
         -> CSSight::AddSightLight(light=pcGO, asSightObj=pcGO)
            -> pAsSightObj->SetOwner(this)
            -> m_sightLishtMap.insert(light)
  -> AddSightObject(pcGO)
       -> CSSightMgr::AddSightObject(pcGO)
          -> 遍历全部 sight
          -> 若 owner==sight 或 sight.IsInSight(pcGO)
               info.AddSight(sight)
               若 sight 有 watcher
                   pcGO->OnAppearInSight(watchers)
          -> m_SightObjectMap.insert(pcGO, info)
```

### 这条链的设计含义

顺序非常重要：

1. **先把单位作为 light 挂进 camp sight**
2. **再把单位作为可见对象插入 sight 系统**

这样做的效果是：

- 单位一入场，就先把自己所处 camp 的视野并集更新掉
- 之后作为 object 插入时，它已经具备 `owner==pSight` 的“属于 camp sight”语义
- 若该 camp 已有 watcher，单位会立即触发 appear

这也解释了为什么 `EnterBattle(...)` 的注释顺序是：

- first, add light
- second, add can be see sight object

### 为什么不是反过来？

如果先插 object 再插 light，会出现两个问题：

- 插 object 时拿不到 `owner==pSight` 这条快速通道
- 新对象自身以及依赖该 light 的同 camp 可见性都可能少一拍

因此这个时序本身就是算法的一部分，不是代码书写习惯。

---

## 2. watcher 新加入时：`AddWatcherAndCheck(...)` 做世界状态补发

### 主链

```text
CSSBattle::AddISSUserToSight(user, camp, isOB)
  -> GetSightByCamp(camp, true, isOB)
  -> CSSightMgr::AddWatcherAndCheck(pSight, user)
      -> pSight->AddWatcher(user)
      -> 构造只包含该 user 的 pWatcherVec
      -> 遍历 m_SightObjectMap 的所有对象
         -> 若 owner==pSight 或 pSight->IsInSight(object)
              object->OnAppearInSight({user})
              对 childSet 中所有 child 也触发 OnAppearInSight({user})
```

### 这条算法到底在解决什么问题？

它解决的是：

> **“世界已经在运行了，现在新来了一个 watcher，他需要立刻知道当前世界里哪些东西已经对他可见。”**

也就是说，`AddWatcherAndCheck(...)` 不是普通 heartbeat diff，它是在做：

- **订阅时补快照**
- **对单个 watcher 做 catch-up**

### 为什么这条链特别重要？

因为如果没有它，就会出现典型问题：

- 某个 Buff 已经存在，但新进入战斗的 watcher 看不到它
- 某个被动特效已经挂在英雄身上，但新 watcher 直到状态变化前都收不到消息
- 某个 Range 已经在地上，但晚加入的 watcher 看不到当前场上的范围效果

### 为什么 child 也在这里补发？

因为 `childSet` 的意义就是：

- child 不独立做空间计算
- 它跟着父对象可见性走

所以父对象对新 watcher 已可见时，child 自然也要一起补发。

---

## 3. 运行时 heartbeat：`CheckObjectInSight(...)` 做增量 diff

### 主链

```text
CSSBattle::OnHeartBeat(...)
  -> m_pMoveMgr->OnHeartBeat(...)
  -> 所有 GameObject::OnHeartBeat(...)
  -> m_pEffectMgr->OnHeartBeat(...)
  -> m_pPassiveSkillMgr->OnHeartBeat(...)
  -> m_pSightMgr->OnHeartBeat(...)

CSSightMgr::OnHeartBeat(...)
  -> 如果距离上次全量重算 > 500ms
       updateAllSight = true
  -> 遍历每个 object × 每个 sight
       如果 updateAllSight 或 object.GetSightObjectType()==Sensitive
           CheckObjectInSight(sight, object, info)
```

### `CheckObjectInSight(...)` 的伪代码

```text
if !sight.HasWatcher():
    return

if object.owner == sight:
    return   // 直接属于该 sight 的对象，不走普通 diff

inSightNow = sight.IsInSight(object)
inSightBefore = info.IfHasSight(sight)

if inSightNow and !inSightBefore:
    info.AddSight(sight)
    object.OnAppearInSight(sight.watchers)
    for child in info.childSet:
        child.OnAppearInSight(sight.watchers)

else if !inSightNow and inSightBefore:
    info.RemoveSight(sight)
    object.OnDisappearInSight(sight.watchers)
    for child in info.childSet:
        child.OnDisappearInSight(sight.watchers)
```

### 这段算法的关键思想

它本质上是在做一个非常经典的状态机：

- **当前可见 && 历史不可见** → 触发 appear
- **当前不可见 && 历史可见** → 触发 disappear
- **当前与历史一致** → 什么都不发

所以 `sightArray[3]` 承担的其实就是“上一次状态”的职责。

### 为什么 `owner==pSight` 在这里直接 return？

因为 owner 语义代表：

- 该对象不是通过普通空间距离进入这个 sight 的
- 它是被业务层显式挂进这个 sight 的

因此它不应该在 heartbeat 里被普通空间裁剪逻辑再算一遍，否则会把“强制属于 camp sight 的对象”错误裁掉。

### 为什么要分 `Sensitive` 和 `Insensitive`？

从源码可以直接看到：

- `CSSHero::GetSightObjectType()` 返回 `Sensitive`
- `CSSGameUnit`、`Buff`、`Passive`、`Range`、`Link` 默认多是 `Insensitive`

这意味着作者的预算分配是：

- 英雄等关键对象的可见性变化要更及时
- 长尾对象允许低频一点再做重算

也就是说，这套系统不是盲目追求“全对象每帧全算”，而是在做很明确的性能分层。

---

## 4. child 机制：为什么 `Buff/Passive/Link` 不独立算 AOI？

### 主链一：挂载 child

```text
被动 OnAdd / Buff Begin / Link Begin
  -> battle.AddChildSightObject(father, child)
     -> CSSightMgr::AddChildSightObject(father, child)
        -> 找到 father 对应的 SSightObjectInfo
        -> childSet.insert(child)
        -> 遍历 father.sightArray[3]
           -> 对当前父对象已处于的每个 sight
                若 sight 有 watcher
                    child.OnAppearInSight(sight.watchers)
```

### 主链二：卸载 child

```text
被动 OnRemove / Buff End / Link End
  -> battle.RemoveChildSightObject(father, child)
     -> CSSightMgr::RemoveChildSightObject(father, child)
        -> 遍历 father.sightArray[3]
           -> child.OnDisappearInSight(sight.watchers)
        -> childSet.erase(child)
```

### 这里最值得理解的算法点

#### 点 1：child 不做空间计算

`AddChildSightObject(...)` 没有调用 `IsInSight(...)`，而是直接复用父对象当前已经缓存的 `sightArray`。

这说明设计意图非常明确：

- child 没有自己的一套空间判定成本
- child 的可见性完全附着在父对象上
- 只要父对象现在在某个 sight 中，child 也要立即对这个 sight 的 watcher 可见

#### 点 2：child 的即时 appear 依赖父对象历史缓存

这是一种很省成本的实现：

- 无需重新扫所有 sight
- 无需重新跑空间判断
- 直接利用父对象当前缓存好的可见 sight 集合

#### 点 3：这是一种“表现层附属对象同步机制”

它特别适合：

- 被动技能光环
- Buff 图标/状态效果
- Link 连线表现

因为这些东西从客户端认知上，本来就应该和主体对象绑定，而不是独立进出视野。

---

## 5. `Range` 为什么是独立 object + light，而不是 child？

`CSSSkillEffect_Range` 是理解整个模块设计的最好对照组。

### 它在 `Begin()` 里做了什么

```text
if (bIfHasEffect) {
    battle.AddSightLight(this, this, camp)
    battle.AddSightObject(this)
}
```

### 它在 `End()` 里做了什么

```text
battle.RemoveSightObject(this)
battle.RemoveSightLight(this, this, camp)
```

### 它为什么不走 child 模型？

因为 `Range` 的语义和 Buff/Passive/Link 完全不同：

- 它在空间上有自己独立的位置
- 它可能需要照亮一定范围
- 它自己也是需要同步给客户端的实体

所以它同时具备两重身份：

- `ISSightLight`：给 camp sight 提供光源
- `ISSightObject`：自己需要 appear/disappear

### 这和 child 模型的差别是什么？

- **child**：跟着父对象可见性，不自己算空间
- **range**：自己有空间位置，也会影响别人可见性

所以 range 必须走独立 object + light 双注册，而不是挂在某个父对象的 `childSet` 上。

---

## 6. `OnAppearInSight / OnDisappearInSight` 为什么放在对象内部？

视野系统本身不拼协议，它只负责在正确时机调用对象回调。

这带来一个很重要的分层：

- **视野层只负责“谁现在该看到谁”**
- **对象层自己负责“被看到时该发什么消息”**

### 典型例子 1：`CSSHero`

`CSSHero::OnAppearInSight(...)` 除了基础 appear 之外，还会补：

- HP/MP
- `NotifyHeroInfo`（level / exp / absorb 等）

这说明“英雄出现”在客户端不是一个协议，而是一组快照。

### 典型例子 2：`CSSPassiveSkill`

`CSSPassiveSkill::OnAppearInSight(...)` 发：

- `NotifyPassitiveSkillLoad`

`OnDisappearInSight(...)` 发：

- `NotifyPassitiveSkillUnLoad`

这正好和 child 模型对上：

- watcher 新加入时，如果主人已可见，child 会被补发一遍 load
- 父对象离场或 child 卸载时，会发 unload

### 典型例子 3：`CSSSkillEffect_Buf`

`Buff` 的 appear / disappear 分别构造：

- `BuffEffect` + `state=Start`
- `BuffEffect` + `state=End`

因此对客户端来说，Buff 不是“持续存在的对象快照”，而是“开始/结束事件”。

### 典型例子 4：`CSSSkillEffect_Link`

`Link` 的 appear / disappear 发：

- `NotifySkillModelStartLink`
- `NotifySkillModelStopLink`

再次说明 childSet 的用途是“附属表现对象同步”。

### 典型例子 5：`CSSSkillEffect_Range`

`Range` 的 appear / disappear 发：

- `RangeEffect`
- `RangeEffectEnd`

因为它是独立 object，所以由自己的 object 生命周期驱动，而不是借父对象 child 模型。

---

## 调用图解

## 1. 战斗单位入场图

```text
CSSBattle::EnterBattle(unit)
  ├─ AddSightLight(unit, unit, unit.camp)
  │   └─ CSSight::AddSightLight
  │       ├─ unit.SetOwner(sight)
  │       └─ sight.lightSet += unit
  └─ AddSightObject(unit)
      └─ CSSightMgr::AddSightObject
          ├─ 对所有 sight 判断 owner==sight 或 IsInSight
          ├─ 写入 sightArray
          └─ 对已有 watcher 触发 unit.OnAppearInSight
```

## 2. 新 watcher 加入图

```text
CSSBattle::AddISSUserToSight(user, camp)
  └─ CSSightMgr::AddWatcherAndCheck(sight, user)
      ├─ sight.AddWatcher(user)
      ├─ 遍历所有 object
      ├─ 若 object 对该 sight 已可见
      │   ├─ object.OnAppearInSight({user})
      │   └─ 对 childSet 中所有 child 也 OnAppearInSight({user})
      └─ 完成 watcher catch-up
```

## 3. 运行时 diff 图

```text
CSSBattle::OnHeartBeat
  └─ CSSightMgr::OnHeartBeat
      ├─ 判断是否到 500ms 全量重算点
      ├─ 遍历 object × sight
      └─ CheckObjectInSight
          ├─ 当前可见 && 历史不可见 -> Appear
          ├─ 当前不可见 && 历史可见 -> Disappear
          └─ 状态不变 -> 不发消息
```

## 4. child 挂载图

```text
Passive/Buff/Link Begin or OnAdd
  └─ AddChildSightObject(father, child)
      ├─ father.childSet += child
      ├─ 遍历 father.sightArray
      └─ 让 child 对这些 sight 的 watcher 立即 Appear
```

## 5. 离场图

```text
CSSBattle::LeaveBattle(unit)
  ├─ RemoveSightLight(unit, unit, camp)
  └─ RemoveSightObject(unit)
      └─ CSSightMgr::RemoveSightObject
          ├─ child 先 OnDisappearInSight
          ├─ father 再 OnDisappearInSight
          └─ 从 m_SightObjectMap 擦除
```

---

## 单条时序逐帧展开

下面这部分不再停留在“抽象职责”，而是把两条最容易 review 卡住的链路，按 **服务端事件 / 心跳推进顺序** 一拍一拍展开。

这里说的“帧”，指的是 battle 线程里的 **事件落点或 heartbeat 时序点**，不是客户端渲染帧。

### 1. 从 `RangeEffect::Begin()` 到 watcher 收到 `RangeEffect`

#### 一句话先说结论

这条链的核心不是“`RangeEffect` 自己主动广播给所有人”，而是：

1. `RangeEffect` 先把自己挂进某个 camp 的 `CSSight`
2. 拿到 `owner == pSight` 这条语义
3. 再作为独立 `ISSightObject` 插入 `CSSightMgr`
4. 由 `CSSightMgr` 决定 **哪些 sight 的 watcher 现在应该触发它的 `OnAppearInSight(...)`**
5. 最后才由 `RangeEffect` 自己构造 `GSToGC::RangeEffect` 协议

#### 参与者

- `CSSSkill`
- `CSSEffectMgr`
- `CSSSkillEffect_Range`
- `CSSBattle`
- `CSSight`
- `CSSightMgr`
- watcher（`CSSUser`）

#### 主图

```text
CSSSkill::MakeSkillEffect
  -> CSSEffectMgr::AddEffectsFromCfg
    -> CreateSkillEffect(Range)
    -> AddEffect
      -> CSSSkillEffect_Range::Begin
        -> CSSBattle::AddSightLight(this, this, camp)
        -> CSSBattle::AddSightObject(this)
          -> CSSightMgr::AddSightObject(this)
            -> CSSSkillEffect_Range::OnAppearInSight(watchers)
              -> CSSBattle::SendMsgToWatchers
                -> watcher 收到 GSToGC::RangeEffect
```

#### 逐帧展开

##### `T-2`：技能到达真正生效点

`CSSSkill::MakeSkillEffect(...)` 会把配置里的 `asSkillModelList` 交给 `CSSEffectMgr::AddEffectsFromCfg(...)`。

这一拍的含义是：

- 技能状态机已经确认“该出效果了”
- 接下来进入的是 **effect 工厂 + effect 生命周期**，不再是技能前摇/读条逻辑

##### `T-1`：`CSSEffectMgr` 创建出 `CSSSkillEffect_Range`

`AddEffectsFromCfg(...)` 会：

- 调 `CreateSkillEffect(...)`，根据 type 创建 `new CSSSkillEffect_Range`
- 把 `master/target/dir/pos/skill/battle/uniqueId` 等运行态塞进去
- 调 `AddEffect(...)`

如果这个 effect 没有 delay，那么 `AddEffect(...)` 会在这一拍直接调用 `Begin()`；如果有 delay，只是把 `Begin()` 推迟到 waiting map 到时那一拍，**后面的链路不变**。

##### `T0`：`RangeEffect::Begin()` 先确定“我是谁、我在哪、我属于哪个 camp”

`CSSSkillEffect_Range::Begin()` 一进来会先做几件事：

- 解析 `SSkillModelRangeCfg`
- 算当前表现坐标 `m_CurPos`
- 记录 `m_Camp = m_pcMasterGO->GetCampID()`
- 初始化 `m_tLauchUTCMilsec / m_tNextUTCMilsec / m_RangeTimes`

也就是说，到这一拍结束时，`RangeEffect` 已经具备了：

- 空间位置
- 阵营归属
- 后续 hit scan 所需的运行态

##### `T1`：先 `AddSightLight(this, this, camp)`，把自己挂进 camp sight

如果 `bIfHasEffect == true`，`Begin()` 第一件事不是发协议，而是：

```text
GetBattle()->AddSightLight(this, this, m_Camp)
```

这一步会进入：

- `CSSBattle::GetSightByCamp(camp, true)`
- `CSSight::AddSightLight(light=this, asSightObj=this)`

这里的真正语义是：

- 这个 `RangeEffect` 不只是“要被别人看见”
- 它还要给本 camp 的 sight 提供一盏 light

##### `T2`：`CSSight::AddSightLight(...)` 同时写入两层语义

`CSSight::AddSightLight(...)` 里有两个关键动作：

1. `pAsSightObj->SetOwner(this)`
2. `m_sightLishtMap.insert(pISightLight)`

这两个动作分别对应：

- **owner 语义**：这个对象现在“属于这个 sight”
- **light 语义**：这个对象也在给这个 sight 提供视野范围

这是 `RangeEffect` 最容易看漏的一点：

> **它不是先成为 object，再顺便提供 light；而是在 object 插入前，就已经先拿到了“我是这个 sight 的 owner object”这层身份。**

##### `T3`：再 `AddSightObject(this)`，把自己作为独立可见对象注册进 `CSSightMgr`

接着 `Begin()` 执行：

```text
GetBattle()->AddSightObject(this)
```

这一步进入 `CSSightMgr::AddSightObject(...)`，会遍历所有 sight。

对每个 sight，它都做同一条判断：

```text
if (pObject->GetOwner() == pSight || pSight->IsInSight(pObject))
```

这时会分成两类 sight：

- **本 camp sight**：因为刚才已经 `SetOwner(pSight)`，所以直接命中 `owner == pSight`
- **其它 sight**：只有当它们自己的 light 覆盖到了 `RangeEffect` 当前坐标，才会命中 `IsInSight(...)`

##### `T4`：`CSSightMgr` 把“当前已可见的 sight”写进 `sightArray[3]`

一旦某个 sight 满足上述条件，`AddSightObject(...)` 就会：

- `info.AddSight(pSight)`
- 把这个 sight 塞进 `SSightObjectInfo.sightArray[3]`

这一步的意义是：

- 后面 `GetWatcher(...)` 才知道该从哪些 sight 把 watcher 拼出来
- 后面 `RemoveSightObject(...)` 才知道该向哪些 watcher 发 `RangeEffectEnd`
- 如果 watcher 未来重连或新加入，`AddWatcherAndCheck(...)` 才能把现有 Range 重新补发给它

> **Java 迁移补充（2026-05-15）**：这一段 `owner/light -> sightArray` 的时序在 Java 里对应 `SightSystem.registerOrUpdateRangeModelInternal(...)`。本轮回归专门修正了一个很容易破坏该语义的实现缝：普通 Range 首次创建时必须先把 `RangeSightObject` 真正挂入 `campToSight.lightSet`，并带上正确的 `CssSight.camp` 元数据，否则 `CSSight::IsInSight` 等价链上的 extra light 并集就会丢失，表现为“Range 自己能即时 seed 给同 camp watcher，但下一拍 camp sight 却无法用该 light 揭示远处敌人”。同时，Java 的即时 seed fallback 也必须保持 `OB -> SPECIAL -> CAMP -> DEFAULT` 的容器优先级，才能与 C++ `owner==pSight / sightArray[3]` 的多容器语义一致，避免 SPECIAL watcher 被普通 Range 误计入第 4 个 sight 槽。


##### `T5`：如果 sight 当前已经有 watcher，就立刻触发 `OnAppearInSight(...)`

`AddSightObject(...)` 对每个命中的 sight 都会继续判断：

- 如果这个 sight 没 watcher，只记 `sightArray`，先不发协议
- 如果这个 sight 有 watcher，就立刻调：

```text
pObject->OnAppearInSight(pSight->GetWatchers())
```

对 `RangeEffect` 来说，这里会进入 `CSSSkillEffect_Range::OnAppearInSight(...)`。

##### `T6`：`RangeEffect` 自己组出 `GSToGC::RangeEffect`

`CSSSkillEffect_Range::OnAppearInSight(...)` 会构造：

- `guid = m_pcMasterGO->GetObjGUID()`
- `effectid = m_pCfg->un32SkillModelID`
- `uniqueid = m_un32UniqueID`
- `dir`
- `pos = m_CurPos`

然后调用：

```text
GetBattle()->SendMsgToWatchers(sMsg, sMsg.msgid(), cTempUserMap)
```

所以 **视野层只负责“现在该触发 appear 了”**，真正的协议字段仍然由 `RangeEffect` 本身决定。

##### `T7`：`SendMsgToWatchers(...)` 把消息发给当前在线 watcher

`CSSBattle::SendMsgToWatchers(...)` 会遍历传进来的 watcher 列表，只对 `IfConnect()==true` 的 watcher 调：

```text
CSSWorkThreadMgr::GetInstance().PostMsgToGCLIULU(...)
```

此时消息才真正出 battle 线程，进入网关/客户端通道。

##### `T8`：watcher 客户端收到 `RangeEffect`

客户端最终看到的不是“某个 sight 计算结果”，而是一条明确的表现协议：

- `GSToGC::RangeEffect`

也就是说，AOI 系统最终把“空间可见性”翻译成了一条“这个范围效果此刻开始对你可见”的消息。

##### `T9`：同一拍里，`Begin()` 还会立刻调用一次 `Update(now, 0)`

`CSSSkillEffect_Range::Begin()` 的结尾还会执行：

```text
Update(GetUTCMiliSecond(), 0)
```

这意味着：

- `RangeEffect` 的可见注册和第一次 hit scan 是同一拍完成的
- 先完成 sight 注册，再做首次伤害/命中扫描

所以客户端看到 Range 表现，与服务端开始跑这个 Range 的逻辑扫描，通常是在同一次 effect 启动里连续完成的。

#### 一个最容易误判的补充点

如果 watcher 是 **后来才加入** 这个 sight 的，那么不会重新跑 `RangeEffect::Begin()`。

它走的是另一条链：

```text
AddISSUserToSight(user, camp)
  -> AddWatcherAndCheck(sight, user)
     -> 遍历 m_SightObjectMap
        -> 命中这个 RangeEffect
           -> RangeEffect::OnAppearInSight({user})
```

也就是说，**Range 的创建链只负责“把自己放进世界里”；晚加入 watcher 能看到它，靠的是 `AddWatcherAndCheck(...)` 的补快照语义。**

---

### 2. 玩家重连时 watcher 视野如何重建

#### 一句话先说结论

C++ 的重连恢复不是“手写一份周围对象列表重新发一遍”，而是：

1. 先把这个玩家当成旧 watcher 退订掉
2. 先把自己的 hero 重新 appear 给自己
3. 再把自己重新挂回 camp 对应的 `CSSight`
4. 复用 `AddWatcherAndCheck(...)` 对当前世界做一次 **单 watcher 全量 catch-up**

所以它的本质是：

> **把重连玩家当作“刚刚重新订阅这个 sight 的 watcher”处理一次。**

#### 主图

```text
OnUserOffline
  -> RemoveISSUserToSight(camp, user)

OnUserOnline
  -> BattleBaseInfo(ifreconnect=true)

客户端 LoadBattleComplete
  -> CSSBattleMgr::OnMsgFromGC_LoadBattleComplete
    -> CSSBattle::UserReconnectToBattleSS(user)
      -> BattleStateChange / DelayTime / SpanTime
      -> RemoveISSUserToSight(camp, user)
      -> hero.OnAppearInSight({user})
      -> AddISSUserToSight(user, camp)
        -> CSSightMgr::AddWatcherAndCheck(sight, user)
          -> object.OnAppearInSight({user})
          -> child.OnAppearInSight({user})
      -> BattleHeroInfo / State / RebornTimes / UserAskReconnect
```

#### 逐帧展开

##### `T-2`：玩家掉线时，旧 watcher 关系先被拆掉

`CSSBattle::OnUserOffline(...)` 会做几件关键事：

- `RemoveISSUserToSight(heroCamp, user)`
- `RemoveUserNet(user)`
- `bIfLoadComplete = FALSE`
- `bIfReconnect = TRUE`
- 记录 `offLineTime`

这里最关键的是第一步。

它说明 C++ 的断线语义不是“保留 watcher 订阅，等他回来继续用”，而是：

- **断线就先退订 sight**
- 之后回来时，再重新做一次订阅 + 补快照

##### `T-1`：玩家重新上线，但此时还没有恢复视野

`CSSBattle::OnUserOnline(...)` 恢复网络后，会先给客户端发：

- `GSToGC::BattleBaseInfo`
- 且 `ifreconnect = true`

这一拍的意义只是：

- 告诉客户端“你要按重连模式重新加载 battle”
- **还没有真正恢复世界对象视野**

也就是说，在线恢复与世界快照恢复是分开的两层。

##### `T0`：客户端回 `LoadBattleComplete`，重连恢复主链才真正开始

当客户端重新加载完成后，会进入：

- `CSSBattleMgr::OnMsgFromGC_LoadBattleComplete(...)`

它会：

- 把 `pInfo->bIfLoadComplete = TRUE`
- 如果 battle 已经在 `eSSBS_Playing`
- 直接调用 `CSSBattle::UserReconnectToBattleSS(user)`

所以真正的恢复入口不在外层网络消息，而在 battle 内部的 `UserReconnectToBattleSS(...)`。

##### `T1`：先补 battle 时序快照，而不是先补 AOI 对象

`UserReconnectToBattleSS(...)` 一进来先发的是：

1. `BattleStateChange`
2. `SyncBattleDelayTime(user)`
3. `SyncBattleSpanTime(user)`

也就是说，第一批消息是：

- 当前 battle 处在哪个阶段
- 还有多少 delay / span 时间

这一步的设计意图是：

- 先让客户端恢复“这个世界此刻跑到哪了”
- 再恢复“世界里有哪些对象对我可见”

##### `T2`：再次 `RemoveISSUserToSight(...)`，把陈旧 watcher 状态清干净

`UserReconnectToBattleSS(...)` 里会再执行一次：

```text
RemoveISSUserToSight(pHero->GetCampID(), piUser)
```

这一步很像“保险丝”——即使离线阶段已经做过一次，也在真正 world replay 前再清一次。

更重要的是：

- `RemoveISSUserToSight(...)` 最终只是 `pSight->RemoveWatcher(user)`
- 它不会遍历全部 object 给该用户补一轮 disappear

所以 C++ 的重连不是“先发一屏 disappear，再发一屏 appear”，而是：

- 旧订阅直接退掉
- 新订阅重新补快照

##### `T3`：先把“自己英雄”重新 appear 给自己

接着 `UserReconnectToBattleSS(...)` 会手工构造一个只含自己的 watcher 列表：

```text
vector<CSSUser*> cTempUserMap;
cTempUserMap.push_back(piUser);
pHero->OnAppearInSight(cTempUserMap);
```

这一步非常关键，因为它保证：

- 在重新挂 watcher 之前
- 自己这个 hero 先对自己可见

而 `CSSHero::OnAppearInSight(...)` 本身又不是只发 `GOAppear`，它还会继续补：

- `NotifyHPInfo / NotifyMPInfo`
- `NotifyHeroInfo`
- `SyncState(this, cTempUserMap)`

所以这一拍实际上完成的是：

> **“先把我自己的英雄对象和它的基础状态重新立起来。”**

##### `T4`：再把自己重新挂回 camp sight

然后才调用：

```text
AddISSUserToSight(piUser, pHero->GetCampID())
```

这一步进入：

- `GetSightByCamp(camp, true)`
- `CSSightMgr::AddWatcherAndCheck(pSight, piUser)`

这说明重连 AOI 恢复根本不是“查附近对象表”，而是直接复用 watcher 初次订阅 sight 的主链。

##### `T5`：`AddWatcherAndCheck(...)` 把这个重连玩家当成“新 watcher”处理

`AddWatcherAndCheck(...)` 会先：

- `pSight->AddWatcher(user)`
- 构造只包含这个 user 的 `pWatcherVec`

然后遍历 `m_SightObjectMap` 的所有对象。

对每个对象，它仍旧是同一条判断：

```text
if (pObject->GetOwner() == pSight || pSight->IsInSight(pObject))
```

一旦满足，就会：

1. `pObject->OnAppearInSight({user})`
2. 遍历该对象 `childSet`
3. 对每个 child 再做 `OnAppearInSight({user})`

也就是说，这一拍做的其实是：

- 父对象全量 world replay
- 附属 child 对象跟随补发

##### `T6`：为什么重连时老的 `RangeEffect`、`Buff`、`Passive` 都能回来

原因完全不同：

- **`RangeEffect`**：它是独立 `ISSightObject`，只要当下仍在 `m_SightObjectMap`，就会在 `AddWatcherAndCheck(...)` 里再次命中，重新走 `RangeEffect::OnAppearInSight({user})`
- **`Buff / Passive / Link`**：它们很多并不独立跑空间判定，而是挂在父对象的 `childSet` 上；当父对象命中可见时，child 会在同一拍跟着补发

所以你可以把重连恢复理解成：

- 先补父对象快照
- 再顺带补它身上的附属状态

##### `T7`：AOI 恢复后，再补世界榜单/状态类快照

`UserReconnectToBattleSS(...)` 在 AOI 恢复后还会继续补：

- `PostMsgToGC_BattleHeroInfo(piUser)`
- `SyncState(pGameObj)`

这里的含义是：

- AOI 负责“哪些对象现在该看见”
- 但一些 world summary / 状态同步消息，仍然会在 battle 层再补一次

也就是：

- **AOI 可见快照** 和 **battle 级汇总快照** 是两层

##### `T8`：如果英雄正处于死亡态，还要补 `RebornTimes`

如果此时 `pGameObj->IsDead()`，`UserReconnectToBattleSS(...)` 会额外补：

- `GSToGC::RebornTimes`

这是一个很典型的“世界对象已出现，但仍需补私有/特殊运行态”的例子。

##### `T9`：最后再补玩家私有快照

最后 `pHero->UserAskReconnect()` 会继续发：

- `GoodsInfo`
- `SkillState`
- `FuryValue`
- `FuryState`
- `Absorb` 信息

所以完整顺序并不是“AOI 一次性解决所有事”，而是：

1. battle 时序快照
2. self hero 重新 appear
3. watcher AOI 全量重建
4. world 汇总补发
5. 死亡态特殊补发
6. 玩家私有快照补发

#### 这条链为什么非得“先 self appear，再 AddWatcherAndCheck”

因为如果直接先把 watcher 挂回 sight，再等待 AOI 重扫：

- 客户端会先收到一批“周围对象出现”
- 但自己的 hero 还未必已经先被重新立起来

C++ 这里显式先做：

```text
pHero->OnAppearInSight({self})
```

再做：

```text
AddISSUserToSight(self, camp)
```

本质上是在保证：

- **先恢复“我是谁”**
- 再恢复“我现在能看见谁”

#### 这条链为什么不是 heartbeat diff

`AddWatcherAndCheck(...)` 虽然也会触发 `OnAppearInSight(...)`，但它和 `CheckObjectInSight(...)` 语义完全不同：

- `AddWatcherAndCheck(...)`：对 **单个新/重连 watcher** 做一次当前世界快照回放
- `CheckObjectInSight(...)`：对 **运行中的对象可见性变化** 做增量 diff

把这两条链混在一起看，是 review 时最容易懵掉的地方之一。

#### 一个专门看 `childSet` 的小图

```text
重连 watcher -> AddWatcherAndCheck(sight, user)
  -> 命中 hero / npc / range 父对象
    -> father.OnAppearInSight({user})
    -> for child in childSet:
         child.OnAppearInSight({user})
```

这意味着：

- 重连时不是某个 Buff 自己去“找周围玩家”
- 而是父对象先被判定为可见，Buff/Passive/Link 再顺着 `childSet` 一起补发

---

### 3. `Buff / Passive / Link` 如何跟着父对象进入新 watcher 视野

#### 一句话先说结论

这条链的本质不是“Buff/Passive/Link 也像 `RangeEffect` 一样自己做 AOI 计算”，而是：

1. 父对象（通常是 `Hero/NPC`）先作为独立 `ISSightObject` 进入 `m_SightObjectMap`
2. `Buff / Passive / Link` 作为 child 挂进这个父对象的 `childSet`
3. 新 watcher 加入 sight 时，`CSSightMgr::AddWatcherAndCheck(...)` 只判断父对象是否可见
4. 一旦父对象命中可见，先发父对象 `OnAppearInSight(...)`
5. 再把 `childSet` 里的 `Buff / Passive / Link` 逐个补发给这个 watcher

所以它本质上是：

> **父对象负责“能不能看见”，child 负责“看见以后要附带哪些状态消息”。**

#### 先把边界说死

这条链覆盖的 child 类型，当前 C++ 代码里最明确的是：

- `CSSPassiveSkill`
- `CSSSkillEffect_Buf`
- `CSSSkillEffect_Link`

它们的共同点是：

- 都实现了 `ISSightObject`
- 但都不通过 `AddSightObject(this)` 独立进入 `m_SightObjectMap`
- 而是通过 `AddChildSightObject(father, this)` 挂在父对象上

对照组是：

- `CSSSkillEffect_Range`

它会：

- `AddSightLight(this, this, camp)`
- `AddSightObject(this)`

所以 `Range` 是独立 AOI 对象，而 **`Buff / Passive / Link` 不是。**

#### 参与者

- 父对象：`CSSHero` / `CSSNPC` / `CSSGameUnit`
- child：`CSSPassiveSkill` / `CSSSkillEffect_Buf` / `CSSSkillEffect_Link`
- `CSSBattle`
- `CSSight`
- `CSSightMgr`
- 新 watcher（通常是新加入或重连的 `CSSUser`）

#### 主图

```text
父对象先进入战场
  -> AddSightLight(father, father, camp)
  -> AddSightObject(father)

Passive/Buff/Link 生效
  -> AddChildSightObject(father, child)
    -> father.childSet += child

新 watcher 加入 sight
  -> AddISSUserToSight(user, camp)
    -> CSSightMgr::AddWatcherAndCheck(sight, user)
      -> 命中 father
      -> father.OnAppearInSight({user})
      -> child1.OnAppearInSight({user})
      -> child2.OnAppearInSight({user})
      -> child3.OnAppearInSight({user})
```

#### 逐帧展开

##### `T-4`：父对象必须先是一个真正的 sight object

这条链不是从 Buff/Passive/Link 自己开始，而是从父对象入场开始。

`CSSBattle::EnterBattle(...)` 对单位入场的顺序是：

1. `AddSightLight(pcGO, pcGO, camp)`
2. `AddSightObject(pcGO)`

到这一拍结束时，父对象已经：

- 被挂进某个 camp 的 `CSSight`
- 成为了 `m_SightObjectMap` 里的一个独立父对象
- 拥有自己的 `SSightObjectInfo`，其中包含 `sightArray[3]` 和 `childSet`

如果没有这一步，后面的 child 连“挂在哪”都没有地方挂。

##### `T-3`：`Passive / Buff / Link` 生效时，并不是注册独立 object，而是挂到父对象上

这三类 child 的挂载入口分别是：

- `CSSPassiveSkill::OnAdd()`
- `CSSSkillEffect_Buf::Begin()`
- `CSSSkillEffect_Link::Begin()`

它们最终都落到同一个 battle 接口：

```text
battle->AddChildSightObject(father, child)
```

这一步最值得注意的是：

- `Passive` 的 father 是 `m_pcMasterGO`
- `Buff` 的 father 是 `m_pcTarGU`
- `Link` 的 father 也是 `m_pcTarGU`

也就是说，child 的“可见归属”跟谁走，不是看谁施法，而是看它挂在哪个父对象上。

##### `T-2`：`AddChildSightObject(...)` 只把 child 插进父对象 `childSet`

进入 `CSSightMgr::AddChildSightObject(father, child)` 后，核心动作其实非常少：

1. 先在 `m_SightObjectMap` 里找到 father 对应的 `SSightObjectInfo`
2. `childSet.insert(child)`
3. 遍历 father 当前的 `sightArray[3]`
4. 如果这些 sight 已经有 watcher，就立刻让 child 对这些 watcher `OnAppearInSight(...)`

这一步的设计含义是：

- child 不自己做 `IsInSight(...)`
- child 完全复用 father 当前“已经被哪些 sight 看见”的缓存
- child 是依附状态，不是独立空间实体

##### `T-1`：如果父对象此时已经被人看见，child 会立刻补给现有 watcher

这是一个很容易被忽略的点。

如果父对象此时已经处于某些 sight 中，而且这些 sight 已有 watcher，那么 `AddChildSightObject(...)` 会在挂载当拍直接调：

```text
child->OnAppearInSight(pSight->GetWatchers())
```

这意味着：

- child 挂上去不需要等下一轮 heartbeat
- 也不需要等父对象重新发生一次 AOI 变化
- 只要父对象现在已经可见，child 当拍就能立即对当前 watcher 补发

所以它既支持“新 watcher 补快照”，也支持“旧 watcher 正在看着时，父对象身上新挂一个 Buff/Passive/Link 的即时同步”。

##### `T0`：新 watcher 加入 sight，catch-up 主链开始

真正回答你这个问题的关键入口，是：

```text
AddISSUserToSight(user, camp)
  -> CSSightMgr::AddWatcherAndCheck(sight, user)
```

这条链可能来自：

- 普通 watcher 初次进入 sight
- 玩家重连后重新订阅 camp sight

但对 `CSSightMgr` 来说，语义完全一样：

- **来了一个新的 watcher，要给它补当前世界快照。**

##### `T1`：`AddWatcherAndCheck(...)` 先把 watcher 挂进 sight

`CSSightMgr::AddWatcherAndCheck(...)` 一开始会：

- `pSight->AddWatcher(pWatcher)`
- 构造只包含这个 user 的 `pWatcherVec`

这一拍的意义是：

- 后面整轮补发只针对这个 watcher
- 不会把已有对象重播给旧 watcher

##### `T2`：它遍历的是所有父对象，而不是遍历 child

接着 `AddWatcherAndCheck(...)` 遍历的是：

- `m_SightObjectMap`

这里面存的是：

- 父对象
- 像 `RangeEffect` 这种独立 sight object

而不是 `childSet` 里的 child 本身。

这一步特别重要，因为它揭示了这套模型的真正中心：

> **AOI 判断永远先围绕“父对象/独立对象”展开，child 只是后续附带广播。**

##### `T3`：先判断 father 对这个新 watcher 是否可见

对每个父对象，判断条件仍然是：

```text
if (pObject->GetOwner() == pSight || pSight->IsInSight(pObject))
```

命中的两种典型情况是：

- `owner == pSight`：自己 camp 的 owner object，天然归这个 sight
- `IsInSight(...)`：父对象确实落在该 sight 的可见范围里

注意：

- 这里判断的是 father
- 不是 child

也就是说，`Buff / Passive / Link` **没有自己的“你现在是不是在这个 watcher 视野里”的判定分支**。

##### `T4`：一旦 father 命中，先调用 father 的 `OnAppearInSight({user})`

源码顺序里，命中后第一件事是：

```text
pObject->OnAppearInSight(pWatcherVec)
```

对 `Hero/NPC` 来说，这一拍会先把父对象本体立起来。

例如：

- `CSSHero::OnAppearInSight(...)`
  - `GOAppear`
  - `NotifyHPInfo / NotifyMPInfo`
  - `NotifyHeroInfo`
  - `SyncState`
- `CSSNPC::OnAppearInSight(...)`
  - `GOAppear`
  - `NotifyHPInfo / NotifyMPInfo`
  - `SyncState`

这一步的设计非常关键，因为它保证：

- 客户端先知道“主体对象出现了”
- 后面的 Buff/Passive/Link 才有附着目标

##### `T5`：然后才遍历 `childSet`，逐个调用 child 的 `OnAppearInSight({user})`

紧接着才执行：

```text
for child in childSet:
    child->OnAppearInSight({user})
```

这就是这条链最重要的“逐拍顺序保证”：

1. 先父对象 appear
2. 再 child appear

也因此，客户端收到的语义通常是：

- 先有 `GOAppear`
- 再有附属的 Buff / Passive / Link 消息

##### `T6`：不同 child 各自发送自己的协议

虽然这三类 child 共用同一条 `childSet` 补发链，但最终下发的协议并不一样：

- `CSSPassiveSkill::OnAppearInSight(...)`
  - `GSToGC::NotifyPassitiveSkillLoad`
- `CSSSkillEffect_Buf::OnAppearInSight(...)`
  - `GSToGC::BuffEffect`，且 `state = Start`
- `CSSSkillEffect_Link::OnAppearInSight(...)`
  - `GSToGC::NotifySkillModelStartLink`

所以可以把 `childSet` 理解成：

- 统一调度顺序由 sight 系统负责
- 具体发什么协议，由 child 自己负责

##### `T7`：消息最后都还是通过 battle 广播桥发给新 watcher

这些 child 的 `OnAppearInSight(...)` 最终都会落到：

```text
GetBattle()->SendMsgToWatchers(..., cTempUserMap)
```

然后由 `CSSBattle::SendMsgToWatchers(...)` 把消息推给当前在线 watcher。

也就是说：

- `CSSightMgr` 决定“现在该不该触发 child appear”
- child 决定“我要发什么协议”
- `CSSBattle` 决定“把这条协议怎么送出去”

##### `T8`：因此新 watcher 看到的不是“做了一次 child AOI 计算”，而是“父对象快照 + 附属状态快照”

从客户端结果看，新 watcher 通常感知到的是：

1. 某个 hero / npc 出现
2. 这个对象身上已有的 Buff / Passive / Link 也紧跟着出现

所以用户体验更像：

- **一次完整对象快照恢复**

而不是：

- 父对象和 Buff 分别做了两套独立 AOI 发现

#### 一个专门看三类 child 差异的小图

```text
Passive OnAdd
  -> AddChildSightObject(masterGO, passive)
  -> childSet += passive

Buff Begin
  -> AddChildSightObject(targetGU, buff)
  -> childSet += buff

Link Begin
  -> AddChildSightObject(targetGU, link)
  -> childSet += link

新 watcher 加入
  -> father.OnAppearInSight({user})
  -> passive.OnAppearInSight({user}) -> NotifyPassitiveSkillLoad
  -> buff.OnAppearInSight({user})    -> BuffEffect(Start)
  -> link.OnAppearInSight({user})    -> NotifySkillModelStartLink
```

这个小图里最重要的一点是：

- `Buff/Passive/Link` 的“出现顺序”是统一的
- 但它们挂靠的 father 和发送的协议不完全相同

#### 为什么这条链不能和 `RangeEffect` 混为一谈

因为两者虽然最后都会触发 `OnAppearInSight(...)`，但入口完全不同：

- `RangeEffect`
  - 自己 `AddSightObject(this)`
  - 自己进 `m_SightObjectMap`
  - 自己参与独立 AOI 判断
- `Buff / Passive / Link`
  - 不进 `m_SightObjectMap`
  - 只进某个 father 的 `childSet`
  - 只在 father 命中可见时被顺带补发

所以它们的差异不是“发的协议不同”这么简单，而是：

> **一个是独立空间对象，一个是父对象附属状态。**

#### 为什么这条链在迁移时最容易漏

因为如果只盯着 `Buff.cpp`、`PassiveSkill.cpp`、`Link.cpp` 自己看，会很容易误以为：

- 它们只是实现了 `OnAppearInSight(...)`
- 但看不出来“是谁、在什么时候、以什么顺序调用了它们”

真正的调度中心其实在 `CSSightMgr`：

- `AddChildSightObject(...)` 负责 **挂载当拍的即时补发**
- `AddWatcherAndCheck(...)` 负责 **新 watcher 的全量 catch-up**
- `CheckObjectInSight(...)` 负责 **运行时增量 diff**

把这三条链同时连起来，才看得清：

- child 何时被挂上
- 已有 watcher 何时立刻收到它
- 新 watcher 何时补收到它
- 父对象 AOI 变化时它又如何跟随 appear/disappear

### 4. “独立 AOI 对象 vs 父附属 child 对象”总对照表

#### 先给一句总抽象

前面三类单条时序合起来，其实可以收敛成一个很稳定的模型：

- **独立 AOI 对象**：自己决定“我是否对这个 sight 可见”，并在命中时自己触发 `OnAppearInSight/OnDisappearInSight(...)`
- **父附属 child 对象**：自己不做独立 AOI 判定，只复用父对象的可见性结果，在父对象命中后作为附属状态被顺带补发/撤销

如果后面做 Java 迁移，只要先判断一个运行态对象属于哪一类，后面的建模方式基本就定了。

#### 总对照表

| 对比维度 | 独立 AOI 对象 | 父附属 child 对象 | Java 迁移时应保留的语义 |
| --- | --- | --- | --- |
| 典型 C++ 类型 | `CSSHero`、`CSSNPC`、`CSSSkillEffect_Range` | `CSSPassiveSkill`、`CSSSkillEffect_Buf`、`CSSSkillEffect_Link` | 先把对象分类，别把两类都塞进同一套 AOI 注册表 |
| 注册入口 | `AddSightLight(this, ...)` + `AddSightObject(this)` | `AddChildSightObject(father, this)` | Java 里要区分“注册为独立可见对象”和“挂到父对象附属列表”两条 API |
| 是否进入 `m_SightObjectMap` | **会进入**，是 `AddWatcherAndCheck(...)` / `CheckObjectInSight(...)` 的直接遍历对象 | **不会进入**，只存在于 father 的 `childSet` | Java 里不要让 child 也进入主 AOI object map，否则会重复判定、重复广播 |
| 是否拥有自己的 `ISSightLight` / 空间半径 | 通常有；至少有独立的可见性归属与空间判定入口 | 没有独立空间判定，完全依赖 father 当前可见结果 | Java 里 child 不应再维护一套独立 radius / nearby-check |
| “能不能看见”由谁决定 | 对象自己：`owner==pSight` 或 `pSight->IsInSight(pObject)` | 父对象：father 先命中，child 才有机会补发 | 迁移时要把“可见性判定权”固定在 father 或独立 object 上 |
| 新 watcher catch-up 入口 | `AddWatcherAndCheck(...)` 遍历到该对象后，直接 `pObject->OnAppearInSight({user})` | `AddWatcherAndCheck(...)` 先命中 father，再遍历 `childSet` 调 `child->OnAppearInSight({user})` | Java 里 catch-up 应先恢复主体，再恢复附属状态 |
| 运行时增量 diff 入口 | `CheckObjectInSight(...)` 直接比较对象对各 sight 的可见变化 | father 在 `CheckObjectInSight(...)` 中变化时，顺带带出 child 的 appear/disappear | child 不应该自己参加主 diff 循环；应复用 father 的 diff 结果 |
| 挂载当拍是否会立刻补给现有 watcher | 对象注册进 sight 后，会按独立 object 语义参与 appear | 会；`AddChildSightObject(...)` 在 father 当前 sight 已有 watcher 时，直接调用 `child->OnAppearInSight(watchers)` | Java 里 child 挂载不应等下一帧扫描，需支持“挂上即补发当前 watcher” |
| 下发消息的内容 | 本体出现/消失、血蓝、状态、范围效果表现等 | 附属状态消息，如 `NotifyPassitiveSkillLoad`、`BuffEffect(Start)`、`NotifySkillModelStartLink` | Java 里建议分成“主体快照消息”和“附属状态快照消息”两层 |
| 客户端感知语义 | “世界里出现了一个独立对象” | “某个已出现对象身上又带着哪些状态/关系” | 迁移时要避免 child 被客户端误识别成新的 world entity |
| disappear 顺序 | 独立对象按自己生命周期 disappear | 通常跟随 father，且实现上常常先 child disappear、后 father disappear | Java 里要保留先撤附属、再撤主体的表现顺序 |
| 建模建议 | 建成独立 `VisibleObject` / `AoiObject` | 建成 `AttachedSightState` / `ChildSightState` 一类附属模型 | 最终目标是：独立对象负责可见性，附属对象负责状态回放 |

#### 用一句话套三类单条时序

如果把前面三类单条时序压缩成统一判断，其实就是：

1. **对象入场时**：先看它是不是独立 AOI 对象
2. **状态挂载时**：如果只是附属状态，就挂到 father 的 `childSet`
3. **新 watcher 加入时**：只对独立 object / father 做 AOI 命中判断
4. **命中后补发时**：严格保持“先 father / object，本体后 child”的顺序
5. **运行时 diff 时**：仍以独立 object / father 为中心，child 只做跟随 appear/disappear

#### 对 Java 迁移最实用的套用模板

可以直接按下面这个判断顺序落：

- **第一问**：这个东西在客户端看来，是“一个独立世界实体”，还是“某个实体身上的附属状态”？
- **第二问**：如果新 watcher 加入，是不是要先做一次独立空间命中判断？如果要，它就更像独立 AOI 对象；如果不要，它就更像 child。
- **第三问**：它在运行中新增时，是否需要“挂上当拍立即补给当前 watcher”？如果需要，而且又依赖某个父实体可见性，那就应该走 child 挂载模型。
- **第四问**：它消失时，是否必须先撤附属效果、再撤主体？如果是，也说明它更适合做父附属模型，而不是独立 object。

#### 一个最小 Java 对齐原则

后面 Java 不一定要逐字照抄 C++ 类名，但建议死守下面这个分层：

- **`SightSystem/AoiSystem`**：只负责独立对象或 father 的可见性判定与 diff
- **`AttachedStateSync` 一层**：负责 child 的挂载、卸载、现有 watcher 即时补发、新 watcher catch-up 跟随补发
- **`NotifyService` 一层**：负责把本体消息和附属状态消息按顺序下发

只要这三层不混，Java 就不容易把 `RangeEffect` 和 `Buff/Passive/Link` 做成同一种错误模型。

---

## 关键算法细节与实现含义

### 1. `ISSightLight::IsInSight(x, y)` 为什么先做方框裁剪，再做圆判定？

默认实现是：

1. 先比较 `diffX/diffY` 是否超出 `lightDist`
2. 再做 `diffX*diffX + diffY*diffY < r^2`

这是很常见的低成本优化：

- 先用矩形包围盒做快速 reject
- 只有通过粗筛后才做平方距离判断

收益是：

- 省掉一部分乘法
- 不用开根号
- 在大量对象遍历时更稳定

### 2. 为什么 `CSSight::IsInSight(...)` 第一行就判断 `HasWatcher()`？

因为如果这个 sight 当前没有 watcher：

- 算出来也没人消费
- `OnAppearInSight/OnDisappearInSight` 也不会真正下发

所以直接短路掉。

这体现出系统有一个很明确的设计取向：

> **“先看有没有订阅者，再决定是否值得算。”**

### 3. 为什么 `RemoveWatcher(...)` 只是退订，不补一轮 disappear？

`CSSBattle::RemoveISSUserToSight(...)` 最后只是：

- `pSight->RemoveWatcher(pWatcher)`

并没有去遍历所有 object 给该 watcher 发 disappear。

这说明 C++ 当前的 watcher 离场语义更接近：

- **取消订阅**
- 而不是“把当前所有对象对这个 watcher 做一次完整镜像卸载”

这在断线/离场流程里很重要，因为它决定了：

- watcher 下线时不一定会看到一轮消失风暴
- 重连时恢复靠的是重新订阅 + 补快照，而不是“先清再重建”的全量事件镜像

### 4. 为什么 `RemoveSightObject(...)` 里是 child 先 disappear，父对象后 disappear？

从实现看，顺序是：

1. 遍历当前 sight
2. 对 `childSet` 中所有 child 触发 disappear
3. 对父对象本体触发 disappear

这可以理解为一种表现层友好顺序：

- 先撤附属状态
- 再撤主体

避免客户端端上留下“主体都没了，但身上的 Buff/Link 还在”的短暂反直觉状态。

### 5. 为什么 `GetWatcher(...)` 直接按 `sightArray` 拼 watcher，不做复杂去重？

`GetWatcher(...)` 的实现是：

- 遍历对象的 `sightArray[3]`
- 把每个 sight 的 watcher 直接写到数组里

这说明在当前设计里，作者默认：

- 一个 watcher 通常只会订阅一个主 sight（或很有限）
- 运行态不会频繁出现复杂重叠去重需求

这也是整个模块“以当前业务模型换低开销”的一个缩影。

---

## 为什么这套系统不是传统格子 AOI

如果用一句话概括：

> **传统格子 AOI 更关注“空间分桶”，而这套 `CSSight` 更关注“业务可见频道 + 对象级 diff”。**

### 传统格子 AOI 常见做法

- 地图切格子
- 玩家进格触发邻格计算
- 每个玩家单独维护 nearby objects

### 这里的做法

- 先按 camp / OB / 特殊频道组织 sight 容器
- 每个 sight 里维护 watcher 和 light 的并集
- 对象层维护自己历史出现在哪些 sight 中
- 只在进入/离开某 sight 时触发对象回调

### 这样做的好处

- **天然支持阵营共享视野**
- **天然支持 OB 全图视角**
- **child 模型很容易挂载附属表现对象**
- **协议组装职责留在对象本身，扩展效果类型更方便**

### 代价

- 对 sight 类型数量有业务假设，`sightArray[3]` 不够泛化
- 不像标准 AOI 网格那样对超大规模场景有明显统一模型
- watcher 离场不是镜像卸载，理解时容易误判
- 若未来 sight 类型快速膨胀，会先碰到容器上界和索引设计瓶颈

---

## review 时最容易看不懂的点

### 1. `AddWatcherAndCheck(...)` 和 `CheckObjectInSight(...)` 都会触发 `OnAppearInSight(...)`

这不是重复代码，而是两种完全不同的触发场景：

- `AddWatcherAndCheck(...)`：**新 watcher 订阅时补快照**
- `CheckObjectInSight(...)`：**运行时可见性状态切换时做 diff**

### 2. child 不独立进 `m_SightObjectMap`

`Buff/Passive/Link` 的可见性是托管给父对象的，不是自己独立跑空间判定。

### 3. `Range` 不是 child，而是独立 object + light

因为它既要被看见，又要参与照亮视野。

### 4. `owner` 不是“对象主人单位”，而是“对象所属 sight 容器”

这里的 `ISSightObject::mOwner` 指向的是 `CSSight*`，不是 hero / unit。

它表达的是：

- 这个对象当前被业务上挂在哪个 sight 上
- 因而它对该 sight 可见时不再依赖普通空间判定

### 5. `Sensitive` 不是“重要对象”这个抽象概念，而是“要高频重算 AOI 的对象类型”

它直接决定 heartbeat 中是否跳过 500ms 节流。

---

## 为什么这样设计

### 1. 先把“可见性判断”和“消息内容”拆开

这是整套系统最重要的设计收益。

- 视野系统只决定 **该不该触发**
- 对象自己决定 **触发后发什么**

这样 `Hero/Buff/Passive/Link/Range` 就可以共用一套 AOI 时序，但保留各自业务消息格式。

### 2. 用 sight 容器而不是 watcher 单算，天然适合阵营共享视野

同 camp 的 watcher 共用一个 sight，很适合 MOBA / RTS 类战斗。

### 3. 用 childSet 托管附属状态，避免给每种效果各写一套 AOI

如果没有 childSet：

- 被动要自己算 visible watchers
- Buff 要自己维护目标可见集
- Link 还要额外处理跟随目标进入/离开视野

现在统一挂到父对象上，复杂度会小很多。

### 4. 用小数组缓存而不是动态结构，是明显的性能工程化取向

这和 2014 年左右的 C++ 战斗服风格很一致：

- 少分配
- 少容器层级
- 用业务上限换运行时开销

---

## 优点 / 局限 / 坑点

### 优点

- **分层清晰**：可见性判定和消息构造分开
- **很适合阵营共享视野**
- **child 机制非常适合附属表现对象**
- **owner==sight 的快速通道能优雅承载 range/light 这类对象**
- **性能意识明确**：无 watcher 不算、低频/高频分层、小数组缓存

### 局限

- `sightArray[3]` 明显带有业务上限假设
- child 过度使用时，父对象可见性会牵动很多附属同步
- 对 watcher 离场的语义不是显式镜像卸载，调试时容易误判
- `GetWatcher(...)` 的实现偏朴素，更依赖当前业务模型不出现复杂重叠订阅

### 坑点

- 不要把 `owner` 误解成“技能主人/对象主人”
- 不要把 `childSet` 误解成“对象树”
- 不要把 `AddWatcherAndCheck` 当成 heartbeat diff
- 不要忽略 `EnterBattle` 里“先加 light，再加 object”的时序意义
- 不要假设所有对象都高频重算；很多对象默认是 500ms 一次

---

## Java 迁移提示

如果 Java 侧想保持这套 C++ 语义，最不能丢的是以下几点：

### 1. 保留“历史可见性缓存”

无论 Java 用数组、`LinkedHashMap` 还是其它结构，都必须保留：

- 某对象当前落在哪些 sight 中
- 当前状态 vs 历史状态的 diff

否则 `CheckObjectInSight(...)` 这类增量同步会退化成重复全量广播。

### 2. 保留“new watcher catch-up”独立于 heartbeat diff

`AddWatcherAndCheck(...)` 和 `CheckObjectInSight(...)` 必须是两条不同语义的链：

- 一个解决订阅时补世界快照
- 一个解决运行中状态变化

### 3. 保留 child 附属对象机制

被动、Buff、Link 这类对象不应该都去重造一套 AOI 逻辑。

### 4. 保留 owner-sight 快速通道

像 `Range` 这种既是 light 又是 object 的类型，非常依赖这条语义。

### 5. 保留高频/低频分层

是否仍然是 500ms 可以工程化调整，但要保留：

- 高价值对象高频重算
- 长尾对象低频重算

否则性能画像会和 C++ 差别很大。

---

## 源码定位

### 视野主干

- `SceneServer/SSBattleMgr/SSightMgr.h`
  - `SSightObjectInfo`
  - `sightArray[3]`
  - `childSet`
- `SceneServer/SSBattleMgr/SSightMgr.cpp`
  - `AddWatcherAndCheck(...)`
  - `AddSightObject(...)`
  - `AddChildSightObject(...)`
  - `RemoveSightObject(...)`
  - `RemoveChildSightObject(...)`
  - `OnHeartBeat(...)`
  - `CheckObjectInSight(...)`
- `SceneServer/SSBattleMgr/SSight.h/.cpp`
  - `AddWatcher(...)`
  - `AddSightLight(...)`
  - `RemoveSightLight(...)`
  - `IsInSight(...)`
- `SceneServer/SSBattleMgr/ISSightLight.h`
  - `IsInSight(x, y)` 的默认圆形判定
- `SceneServer/SSBattleMgr/SSightObject.h`
  - `OnAppearInSight / OnDisappearInSight`
  - `mOwner`

### 战斗入口与广播桥接

- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `GetSightByCamp(...)`
  - `AddISSUserToSight(...)`
  - `RemoveISSUserToSight(...)`
  - `AddSightLight(...)`
  - `RemoveSightLight(...)`
  - `SendMsgToAllWatcher(...)`
  - `SendMsgToSelfAndOB(...)`
  - `SendMsgToOB(...)`
- `SceneServer/SSBattleMgr/SSBattle_Scene.cpp`
  - `EnterBattle(...)`
  - `LeaveBattle(...)`

### 典型对象实现

- `SceneServer/SSBattleMgr/SSGameUnit.h`
  - `GetLightDistance()`
  - `IfInvisible()`
  - 默认 `GetSightObjectType()`
- `SceneServer/SSBattleMgr/SSHero.h/.cpp`
  - `GetSightObjectType() == Sensitive`
  - `OnAppearInSight(...)`
- `SceneServer/SSBattleMgr/SSPassiveSkill.cpp`
  - `OnAdd / OnRemove`
  - `OnAppearInSight / OnDisappearInSight`
- `SceneServer/SSBattleMgr/SSSkillEffect_Buf.cpp`
  - `Begin / End`
  - `OnAppearInSight / OnDisappearInSight`
- `SceneServer/SSBattleMgr/SSSkillEffect_Link.cpp`
  - `Begin / End`
  - `OnAppearInSight / OnDisappearInSight`
- `SceneServer/SSBattleMgr/SSSkillEffect_Range.cpp`
  - `Begin / End`
  - `OnAppearInSight / OnDisappearInSight`

---

## 一句话收口

如果要把这套 C++ 视野模块用一句话重新翻译成便于 review 理解的表述，可以写成：

> **`CSSight` 负责“一个阵营/视角容器当前能看见什么”，`CSSightMgr` 负责“对象历史上已经被哪些 sight 看见过，以及什么时候触发 appear/disappear”，`childSet` 负责“让附属状态跟着父对象同步”，而 `owner==pSight` 则负责承载“对象直接属于某个 sight”的特殊语义。**

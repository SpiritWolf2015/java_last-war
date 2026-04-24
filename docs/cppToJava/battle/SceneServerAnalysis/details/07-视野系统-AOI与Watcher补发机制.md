## 背景与范围

这篇文档专门解释 **C++ SceneServer 中“视野/AOI 到底是如何组织的，以及 watcher 新加入后为什么能收到已有对象的补发”**。

它重点覆盖：

- `CSSightMgr` 如何保存运行时可见性缓存
- `CSSight` 如何把 camp/OB 视野抽象成统一容器
- `AddWatcherAndCheck(...)` 与 `CheckObjectInSight(...)` 的职责边界
- `childSet` / `sightArray` 这两个核心缓存的真实语义
- 这套实现为什么更像“按 camp 聚合视野 + 对象级增量 diff”，而不是典型格子 AOI

本文不展开：

- 单位本身的移动与寻路算法
- 各具体对象 `OnAppearInSight(...)` / `OnDisappearInSight(...)` 的协议细节
- Java 当前 `SightSystem` 的实现细节（这里只给迁移提示）

---

## 结论摘要

- **这套 SceneServer 的视野主干不是严格的格子 AOI，而是 `CSSight` + `CSSightMgr` 组织出来的“按 sight 容器聚合、按对象做增量同步”的可见性系统。**
- **`CSSight` 代表某个阵营或 OB 的统一视野容器。** 它内部维护 watcher 列表和 sight light 集合，`IsInSight(...)` 语义是“任一 light 能看到该对象即可”。
- **`CSSightMgr::AddWatcherAndCheck(...)` 负责 watcher 新加入后的状态回放。** 它会遍历当前所有对象，对已经可见的对象和其 `childSet` 立即补发 `OnAppearInSight(...)`。
- **`CSSightMgr::CheckObjectInSight(...)` 负责运行时增量 diff。** 它依赖 `sightArray` 判断“当前可见/历史可见”差异，再决定发 appear 还是 disappear。
- **`childSet` 不是通用父子树，而是“父对象可见性变化时要顺带广播的一组附属状态”。** 被动技能、Buff、Link 都挂在这里。
- **`SSightObjectInfo.sightArray` 是一个固定大小为 3 的小数组缓存。** 它明显是为了降低 per-object 视野状态维护成本，而不是用动态容器做完全泛化。
- **非敏感对象默认每 500ms 检查一次，敏感对象每帧检查。** 这说明系统把实时性预算优先给英雄等高频对象，把长尾对象放到低频扫描。
- **watcher 离开 sight 时不会主动补一轮 disappear。** `RemoveWatcher(...)` 只是退订，不会镜像发送完整卸载广播。

---

## 关键类与职责

### 1. `CSSightMgr`

视野总管理器，保存：

- 全部 sight 容器：`m_SightVec`
- 全部视野对象运行态：`m_SightObjectMap`
- 非敏感对象的低频刷新时间戳：`m_lastHeartBeatTime`

其中最关键的是 `SSightObjectInfo`：

- `childSet`：挂在父对象上的附属可见状态集合
- `sightArray[3]`：该对象当前处于哪些 sight 中的缓存

可以把它理解成：

- `sightArray` 负责 **历史可见性缓存**
- `childSet` 负责 **父对象可见性变化时的附带广播**

### 2. `CSSight`

单个 sight 实体，代表一个阵营或 OB 的可见性容器。

它内部维护：

- `watcherVec`：当前订阅这个 sight 的用户
- `sightLightMap`：提供视野范围的对象集合
- `sightType`：例如 camp 视野或 `ESightType_OB`

`IsInSight(...)` 的核心语义：

- 若当前没有 watcher，直接返回 false
- 若是 OB 视野，直接返回 true
- 若对象 `IfInvisible()`，直接返回 false
- 否则只要任一 `ISSightLight` 能覆盖该对象坐标，就视为可见

这说明 `CSSight` 的含义不是“单个单位的视野”，而是 **某个 sight 容器内全部 light 的并集**。

### 3. `ISSightObject`

所有“可进入/离开视野同步链”的对象接口。

关键职责：

- 提供坐标：`GetSightPosX/Y()`
- 提供对象类型：`GetSightObjectType()`
- 提供隐身判断：`IfInvisible()`
- 提供可见性回调：`OnAppearInSight(...)` / `OnDisappearInSight(...)`

`CSSGameUnit`、`CSSPassiveSkill`、`CSSSkillEffect_Buf`、`CSSSkillEffect_Link`、`CSSSkillEffect_Range` 都在用这套接口，但进入系统的方式并不相同。

### 4. `ISSightLight`

提供视野范围的接口。典型实现者是英雄/NPC 等单位。

它决定的是“我能照亮哪些位置”，而不是“我自己是否可见”。

这也是为什么一个对象既可能是 `ISSightObject`，也可能同时是 `ISSightLight`。

### 5. `CSSGameUnit`

单位是这套系统里的核心桥接者：

- 自己作为 `ISSightObject` 参与 appear/disappear
- 作为 `ISSightLight` 给己方 sight 提供视野
- 作为父对象承载 `childSet` 上的被动/Buff/Link 等附属状态

### 6. `CSSPassiveSkill` / `CSSSkillEffect_Buf` / `CSSSkillEffect_Link`

这三类对象都说明了同一个事实：

- 它们虽然实现了 `ISSightObject`
- 但多数情况下并不自己独立参与空间裁剪
- 而是通过 `AddChildSightObject(father, child)` 挂在父对象的 `childSet` 上

也就是说，**ChildSight 是视野系统的通用附属状态机制，不是被动技能的特例 hack。**

### 7. `CSSSkillEffect_Range`

`Range` 是重要对照组：

- 它自己既是 `ISSightObject` 又是 `ISSightLight`
- 会通过 `AddSightObject(this)` 独立进入视野系统
- 不依赖父对象 `childSet`

因此可以清楚分辨：

- **Range 是独立空间对象**
- **Passive/Buff/Link 是附着式 child 对象**

---

## 核心函数与调用链

### 1. 对象初次进入视野系统

`CSSBattle::AddSightObject(...)`
→ `CSSightMgr::AddSightObject(pObject)`
→ 遍历全部 `m_SightVec`
→ 若 `pObject->GetOwner()==pSight` 或 `pSight->IsInSight(pObject)`
→ `info.AddSight(pSight)`
→ 若 sight 当前有 watcher，则立刻调用 `pObject->OnAppearInSight(...)`
→ 最后插入 `m_SightObjectMap`

这条链的意义是：

- 新对象进系统时会立即对当前已满足可见性的 watcher 做首轮同步
- 首轮同步不依赖 heartbeat diff

### 2. watcher 新加入后的补发主链

`CSSBattle::AddISSUserToSight(user, camp)`
→ `CSSightMgr::AddWatcherAndCheck(pSight, pWatcher)`
→ `pSight->AddWatcher(...)`
→ 构造只包含这个 watcher 的临时 `pWatcherVec`
→ 遍历 `m_SightObjectMap`
→ 若对象归属该 sight 或当前 `IsInSight(...)`
→ 先调父对象 `OnAppearInSight(pWatcherVec)`
→ 再遍历 `childSet`，逐个 `child->OnAppearInSight(pWatcherVec)`

这条链解决的是：

> **不是“对象刚出现”时广播，而是“新订阅者刚加入”时，对当前世界状态做一次 catch-up。**

这也是 ChildSight、Buff、Passive 这些状态在新 watcher 加入后仍能补发的根因。

### 3. 运行时增量 diff 主链

`CSSBattle::DoPlayHeartBeat(...)`
→ `m_pSightMgr->OnHeartBeat(tUTCMilsec, tTickSpan)`
→ 遍历全部对象 × 全部 sight
→ 若是敏感对象或已到 500ms 低频刷新点
→ `CheckObjectInSight(pSight, pObject, soInfo)`

在 `CheckObjectInSight(...)` 中：

- 若当前可见且历史不可见：
  - `soInfo.AddSight(pSight)`
  - 父对象 `OnAppearInSight(...)`
  - `childSet` 全部 `OnAppearInSight(...)`
- 若当前不可见且历史可见：
  - `soInfo.RemoveSight(pSight)`
  - 父对象 `OnDisappearInSight(...)`
  - `childSet` 全部 `OnDisappearInSight(...)`
- 若当前与历史状态一致：
  - 不重复广播

所以：

- `AddWatcherAndCheck(...)` 负责 **新 watcher 补发**
- `CheckObjectInSight(...)` 负责 **运行时可见性 diff**

两者都会触发 `OnAppearInSight(...)`，但语义完全不同。

### 4. child 对象挂载主链

`CSSBattle::AddChildSightObject(father, child)`
→ `CSSightMgr::AddChildSightObject(pFather, pChild)`
→ 找到父对象的 `SSightObjectInfo`
→ `childSet.insert(pChild)`
→ 遍历 `sightArray[3]`
→ 对父对象当前已经处于的每个 sight，若有 watcher，则立刻对 child 调 `OnAppearInSight(...)`

这条链非常关键，因为它意味着：

- child 并不会自己计算当前可见 sight
- 它直接复用父对象已经缓存好的 `sightArray`
- 所以 child 的 appear 是 **“借父对象历史可见性做即时挂载”**

### 5. 父对象离场主链

`CSSBattle::LeaveBattle(pcGO)`
→ `RemoveSightLight(...)`
→ `RemoveSightObject(pcGO)`
→ `CSSightMgr::RemoveSightObject(...)`
→ 先对 `childSet` 全部调用 `OnDisappearInSight(...)`
→ 再对父对象本体调用 `OnDisappearInSight(...)`
→ 从 `m_SightObjectMap` 擦除

这里的顺序也很有意思：

- 先卸附属状态
- 再卸父对象本体

这更符合客户端表现层的直觉：先把附着状态撤掉，再把主体移出世界。

### 6. child 对象卸载主链

`CSSBattle::RemoveChildSightObject(father, child)`
→ `CSSightMgr::RemoveChildSightObject(...)`
→ 通过父对象 `sightArray` 遍历当前所在 sight
→ 对 child 调 `OnDisappearInSight(...)`
→ 最后 `childSet.erase(pChild)`

它并不会把 child 当成独立对象去查 `m_SightObjectMap`，再次说明：

- child 从设计上就不是独立 AOI 实体
- 它只是附属同步状态

---

## 算法语义 / 技术细节

### 1. `sightArray[3]` 的真实含义

`SSightObjectInfo` 没有使用 `set<CSSight*>` 或 `vector<CSSight*>`，而是用了固定长度 3 的数组。

这说明源码假设是：

- 一个对象运行时最多只会落在非常有限的 sight 容器里
- 这里追求的是 **小内存、低分配、快判断**
- 它更像一个轻量 cache，而不是抽象完备的数据结构

对迁移来说，这个细节很重要：

- Java 不一定要照抄固定数组
- 但要保留“**对象可见 sight 的历史缓存**”这个语义，否则 diff 和 child 挂载都会变重

### 2. `childSet` 不是逻辑父子树

`childSet` 最容易被误读成“对象树”。

但从实际用法看，它的真实语义是：

> **当父对象对某些 watcher 可见时，需要顺带广播的一组附属状态对象。**

它不用于：

- 空间碰撞
- 路径寻路
- 独立生命周期调度

它只服务于 **视野同步的附带广播**。

### 3. `GetOwner()==pSight` 是“我方归属 sight”的特判

无论在 `AddSightObject(...)` 还是 `AddWatcherAndCheck(...)` 里，都能看到：

- 若 `pObject->GetOwner() == pSight`
- 则不用再走 `IsInSight(...)`

这说明 sight owner 关系本身就是一种可见性捷径：

- 该对象天然属于这个 sight
- 不需要再做距离判断

典型场景是：

- 某阵营单位作为 sight light 加入 camp sight 后，其 owner 就是该 sight

### 4. `CSSight::IsInSight(...)` 是“light 并集”，不是“最近 light”

`IsInSight(...)` 对 `m_sightLishtMap` 的判断逻辑非常直接：

- 只要任意一个 `ISSightLight` 返回可见
- 该对象就视为在此 sight 中

因此这不是“按最近观察者”的模型，而是：

- **对同一 sight 内全部 light 做并集**
- 更接近“阵营共享视野”

### 5. 调度频率是“敏感对象每帧 + 非敏感对象每 500ms”

`CSSightMgr::OnHeartBeat(...)` 中：

- 若 `tUTCMilsec - m_lastHeartBeatTime > 500`，则开启一次 `updateAllSight`
- 否则只处理 `GetSightObjectType() == Sensitive` 的对象

这套策略意味着：

- 英雄这类高速移动、玩家强感知对象走高频 diff
- Passive/Buff/Link 这类低优先对象不做高频独立刷新
- 性能预算主要投向“对象位置变化”和“需要即时显示的主体对象”

### 6. watcher 离开不是事件镜像，而是退订

`CSSight::RemoveWatcher(...)` 只是从 `m_watcherVec` 移除 watcher，不会主动给它补发一轮 `OnDisappearInSight(...)`。

这说明 C++ 这里的设计不是严格事件镜像，而是：

- 进入订阅时做一次 catch-up
- 退出订阅时直接停止接收后续广播

如果 Java 想完全贴 C++，就不要额外虚构一套“watcher 离场全量 disappear”流程。

### 7. OB 视野是独立分支

`CSSight::IsInSight(...)` 中 `m_sightType == ESightType_OB` 会直接返回 true。

这表示 OB/上帝视角并不是“视野更大”，而是：

- **在语义上直接跳过普通可见性裁剪**
- 只要对象进入系统，对 OB sight 就天然可见

### 8. 这套实现为什么说“不是典型格子 AOI”

从源码看不到典型 grid AOI 常见的这些结构：

- 格子索引桶
- 基于格子的增删对象表
- 九宫格/邻接格扫描
- watcher 与对象都挂在空间格子里的双向索引

当前主干反而是：

- sight 容器聚合 watcher 与 light
- 对象本身保存当前 sight 缓存
- heartbeat 时按对象逐个判断 `IsInSight(...)`

所以更准确的说法应该是：

> **这是“按 camp/OB 聚合视野 + 对象级历史缓存 + 增量消息同步”的 AOI/广播系统。**

---

## 为什么这样设计

### 1. 设计目标一：把空间判断集中在少数核心对象上

如果所有附属状态都当独立 AOI 对象处理：

- 要单独算坐标
- 要单独维护可见 sight 历史
- 要单独处理父对象离场、死亡、隐身联动

而当前实现把这部分工作压缩为：

- 只有真正占空间的主体对象高频参与可见性判断
- 附属状态全部挂在 `childSet`

这是一种明显的工程化减负。

### 2. 设计目标二：让同阵营共享视野天然成立

`sight light` 并集 + `watcherVec` 的结构，天然适合：

- 同 camp 玩家共享视野
- OB 用户单独挂在特殊 sight
- 一个对象只需知道自己在哪些 sight 可见，而不是分别对每个 watcher 算一遍

### 3. 设计目标三：把“新 watcher 补发”统一成一个通用入口

`AddWatcherAndCheck(...)` 做的其实是“**对单个新 watcher 执行一遍世界快照回放**”。

这个入口一旦建立，所有对象只要实现：

- `OnAppearInSight(...)`
- `OnDisappearInSight(...)`

就能自动获得：

- 新 watcher catch-up
- 运行时 diff
- child 状态级联同步

### 4. 可推断的核心设计原则

可以把这套实现总结成：

> **主体对象负责可见性判断，附属对象复用主体对象的可见性结果；视野系统只负责“该不该同步”，协议细节留给对象自身。**

---

## 优点 / 局限 / 坑点

### 优点

- **结构统一**：主体对象、附属状态、OB 视野都能被纳入同一套框架。
- **性能可控**：通过 `Sensitive` / `Insensitive` 分层，避免所有对象都高频扫描。
- **补发自然**：`AddWatcherAndCheck(...)` 让新 watcher 进入时不需要每个模块单独补快照逻辑。
- **附属状态复用强**：`childSet` 模式让 Passive/Buff/Link 共享同一套同步机制。
- **状态 diff 清晰**：`sightArray` 明确区分“当前判定”和“历史已同步”。

### 局限

- **可见性语义比较隐式**：单看对象自身代码，很难看出补发发生在 `SightMgr`。
- **容器能力是经验型上限**：`sightArray[3]` 依赖当前业务假设，扩展性一般。
- **不适合大量独立短命空间对象**：若对象必须脱离父对象独立存在，就不能走 child 模型。
- **源码入口分散**：要真正看明白，需要同时看 `Battle`、`SightMgr`、`Sight`、对象本身。

### 迁移时最容易踩的坑

- 只做“对象进入视野”的广播，**漏掉 watcher 新加入时的 catch-up**
- 只同步父对象，**漏掉 `childSet` 的级联 appear/disappear**
- 把 `childSet` 误建模成完整对象树，导致职责扩散
- 给 watcher 离场额外补一整套 disappear，结果和 C++ 时序不一致
- 忽略 `Sensitive/Insensitive` 的频率分层，导致全量高频扫描

---

## Java 迁移提示

如果 Java 侧要对齐这套 C++ 语义，至少要保证下面几件事：

1. **要有“新 watcher 视角下的快照补发”入口**
   - 不是只在对象状态变化时广播
   - watcher 新加入时，也要把当前已可见对象补发一遍

2. **要保留“主体可见性 + child 附属状态”的双层模型**
   - 被动/Buff/Link 不应各自再造一套 AOI
   - 应复用主体对象的可见性结论

3. **要保留“历史可见性缓存”**
   - 不管数据结构是数组、集合还是 bitset
   - 都要能区分“现在可见，但之前没同步过”和“之前已同步过”

4. **要保留敏感对象与非敏感对象的频率分层**
   - 不一定非要 500ms
   - 但要保留“高频主体对象”和“低频长尾对象”的预算区分

5. **不要把 watcher 离场误实现成强制全量卸载广播**
   - C++ 当前语义更接近退订，而不是事件镜像
   - Java 当前对齐落点已经收口为 `SightSystem.onPlayerDisconnected(...)`：断线时只移除 watcher 订阅与当前可见缓存，不补一轮人为的全量 `Disappear`
   - 对应运行态要点是：`SightSystem.tick(...)` 需要跳过离线 watcher，直到 `rebuildWatcherVisibilityForReconnect(...)` 再恢复 AOI 可见集

6. **OB 视角建议继续单独建模**

   - 它不是普通 sight 半径更大，而是逻辑上绕过普通裁剪

7. **普通 Range 要同时保留 `SightObject + CAMP extra light` 双重语义**

   - C++ `CSSSkillEffect_Range` 进入 sight 后，不只是自己可见，还会通过 `AddSightLight(effect, effect, camp)` 参与同 camp 视野并集
   - Java 当前已收口到 `SightSystem.getWatchersForPosition(...)`：即时 seed 会同时合并 hero light 与 `sightExtraLights`
   - 这一步是让“远端同阵营 watcher 在 Range 创建当拍就收到 `RangeEffect`，并在下一拍看到敌人”的关键，不应只靠后续 tick 被动收敛

8. **单位移除时要统一回收 owner/caster 派生的视野模型，而不只是 child/link**

   - C++ `LeaveBattle(...)` 的真实语义不是“只删父对象本体”，而是把和该对象生命周期绑定的 sight object / sight light 一并回收
   - Java 当前已在 `SightSystem.onUnitRemoved(...)` 中新增 `cleanupOwnedSightModelsOnUnitRemoved(...)`
   - 统一回收范围包括：施法者创建的 `Range`、owner 创建的 `TRAP/PRIVATE_EFFECT`，以及它们在 `playerVisibleObjGuids` / `sightExtraLights` 中留下的索引
   - 否则会出现“单位已退场，但 extra light 仍在照亮远端敌人”或“owner-only 虚拟对象仍能被旧 watcher 收到”的残留问题

9. **SPECIAL 分组的即时 seed 也必须遵守断线 watcher 退订语义**

   - C++ watcher 离场是退订，不是完整事件镜像；Java 当前已经把这个语义收口到 `onPlayerDisconnected(...) + rebuildWatcherVisibilityForReconnect(...)`
   - 因此 SPECIAL 路径不能绕开这层约束：`getWatchersBySpecialSightKey(...)`、`seedVirtualVisibility(...)` 都需要过滤 `disconnectedWatchers`
   - 这样 `SPECIAL Range` / `scoped level object` 才不会把断线 watcher 重新种回 AOI，可见集只能在重连重建时恢复

10. **本轮 Java 收口后的状态口径（2026-04-24）**

   - 已补齐：在 `CssSightMgr` 中新增 `objectToSightRefs` 作为 Java 版 `sightArray[3]` 的运行时等价账本，并通过 `tryAcquireSightSlot/releaseSightSlot` 把 `MAX_SIGHTS_PER_OBJECT = 3` 正式接入 tick diff、new watcher seed、removeWatcher、external visibility add/remove 等主链；同时 `SightSystem` 已新增 `resolveWatcherSightKey(...) + addVisibleObjectForWatcher/removeVisibleObjectForWatcher`，把 `Range/Link/child/virtual object/summon/owner-only visible` 的即时 seed 与 cleanup 路径统一收口到同一套 3 槽约束。
   - 已补回归：`CssSightMgrExtraLightTest.objectShouldRejectFourthSightContainer()`、`SightRangeLightLifecycleTest.rangeSeedShouldRespectMaxSightContainers()`，以及上一轮已落地的 `SightRangeLightLifecycleTest`、`SightDisconnectWatcherCleanupTest`、`BattleWorldLifecycleServiceTest`。
   - 已验证：`sight-targeted-tests.log` 已确认 `Tests run: 11, Failures: 0, Errors: 0`；`mvn -pl scene-server test` 已确认 `Tests run: 716, Failures: 0, Errors: 0`；根工程 `mvn clean install` 已在 `full-build-after-sight-limit.log` 中确认 `Reactor Summary ... SUCCESS` + `BUILD SUCCESS`。
   - 当前口径：`CssSightMgr.MAX_SIGHTS_PER_OBJECT = 3` 的 enforce 与专项边界测试已闭环，不再属于视野未完成项；后续长尾主要剩余更多 sight 类型扩面与更细运行态边界继续验收。

---


## 源码定位

### 视野主干

- `SceneServer/SSBattleMgr/SSightMgr.h`
  - `SSightObjectInfo`
  - `childSet`
  - `sightArray[3]`
- `SceneServer/SSBattleMgr/SSightMgr.cpp`
  - `AddWatcherAndCheck(...)`
  - `AddSightObject(...)`
  - `AddChildSightObject(...)`
  - `RemoveSightObject(...)`
  - `RemoveChildSightObject(...)`
  - `OnHeartBeat(...)`
  - `CheckObjectInSight(...)`
- `SceneServer/SSBattleMgr/SSight.cpp`
  - `AddWatcher(...)`
  - `RemoveWatcher(...)`
  - `AddSightLight(...)`
  - `IsInSight(...)`

### 战斗层入口

- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `DoPlayHeartBeat(...)`
- `SceneServer/SSBattleMgr/SSBattle_Scene.cpp`
  - `EnterBattle(...)`
  - `LeaveBattle(...)`

### child 附属状态旁证

- `SceneServer/SSBattleMgr/SSPassiveSkill.cpp`
  - `OnAdd()`
  - `OnRemove()`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Buf.cpp`
  - `AddBuffEffect(...)`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Link.cpp`
  - `Begin()`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Range.cpp`
  - 作为独立空间对象的对照组

---

## 一句话记忆法

> **这套 AOI 的核心不是“对象在哪个格子里”，而是“对象当前在哪些 sight 容器里可见”，再由 `AddWatcherAndCheck(...)` 和 `CheckObjectInSight(...)` 分别解决 watcher 补发与运行时 diff。**

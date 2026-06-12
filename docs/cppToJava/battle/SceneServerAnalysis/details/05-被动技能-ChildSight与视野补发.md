## 背景与范围

这篇文档专门解释 **C++ SceneServer 中“被动技能可见效果为什么能跟随父单位进入/离开视野，以及为什么新 watcher 加入时还能收到补发”**。

它的核心不是单独某个 `PassiveSkill` 文件，而是 **被动技能、父单位、视野系统三者之间的协作机制**。

本文重点覆盖：

- `CSSPassiveSkill` 如何挂入视野系统
- `CSSightMgr.childSet` 的真实语义
- 新 watcher 加入时的补发入口
- 父对象进出视野时 child 如何跟随同步
- 该设计为什么不是“让 passive 自己做独立 AOI 计算”

本文不展开：

- 被动技能数值触发公式本身
- 具体 passive effect（如 `BloodSeek/Rebound/Relive`）内部数值逻辑
- Java 最终实现细节（这里只点到迁移提示）

---

## 结论摘要

- **被动技能的 ChildSight 不是独立子系统，而是 `CSSightMgr` 的“父对象附带可见状态”机制。**
- **`CSSPassiveSkill` 虽然实现了 `ISSightObject`，但并不独立参与空间可见性判断。** 它通过 `AddChildSightObject(masterGO, passive)` 依附在父 `CSSGameUnit` 上。
- **只有 `bIfHasStartEffect=true` 的被动技能才会进入这套视野同步链。**
- **新 watcher 加入时，真正负责补发的是 `CSSightMgr::AddWatcherAndCheck(...)`。** 它会对“当前已可见的父对象及其 `childSet`”补发 `OnAppearInSight`。
- **父对象可见性变化时，真正负责增量 diff 的是 `CSSightMgr::CheckObjectInSight(...)`。** child 只是跟着父对象一起 Appear / Disappear。
- **被动技能结束时，并不是简单本地删除。** 它会走 `RemoveChildSightObject(...)`，从而对当前 watcher 发 `NotifyPassitiveSkillUnLoad(83)`。
- **这个设计的核心收益是：child 不需要单独做 AOI 计算，性能和一致性都更稳定；代价是语义比较隐式，迁移时很容易漏掉“新 watcher 补发”这条链。**

---

## 关键类与职责

### 1. `CSSightMgr`

视野总管理器，负责维护“哪些对象在视野系统里”以及“每个对象当前被哪些 sight 看见”。

它内部最关键的数据结构是 `SSightObjectInfo`：

- `childSet`：挂在父对象身上的子视野对象集合
- `sightArray`：父对象当前处于哪些 sight 中的缓存

可以把它理解成：

- `sightArray` 负责 **父对象可见性状态缓存**
- `childSet` 负责 **父对象可见性变化时要顺带广播的附属状态**

### 2. `CSSight`

单个 sight 实体，代表某个阵营或 OB 视野容器。

它负责：

- 保存 watcher 列表
- 保存 sight light（谁提供视野）
- 通过 `IsInSight(...)` 判断某个对象当前是否应该对该 sight 可见

### 3. `ISSightObject`

所有“可在视野中出现/消失”的对象接口。

关键接口：

- `OnAppearInSight(...)`
- `OnDisappearInSight(...)`
- `GetSightPosX/Y()`
- `GetSightObjectType()`
- `IfInvisible()`

`CSSGameUnit`、`CSSPassiveSkill`、`CSSSkillEffect_Buf`、`CSSSkillEffect_Link`、`CSSSkillEffect_Range` 都实现了这个接口。

### 4. `CSSGameUnit`

父对象/宿主对象。它既是 `ISSightObject`，也是 `ISSightLight`。

职责：

- 自己作为单位进入视野系统
- 提供视野半径
- 保存被动技能 uniqueId 列表
- 在移动、受伤、心跳、死亡等时机驱动被动触发

### 5. `CSSPassiveSkill`

被动技能运行时对象。它是本文主角，但注意它的“视野身份”很特殊：

- 实现了 `ISSightObject`
- `GetSightPosX/Y()` 返回 `0`
- `GetSightObjectType()` 为 `Insensitive`
- **不会自己单独进 `m_SightObjectMap` 做独立空间裁剪**
- 而是在 `OnAdd()` 时按条件挂到父对象 `childSet`

这说明它的设计定位不是“独立空间对象”，而是“依附在单位身上的可见效果状态”。

### 6. `CSSPassiveSkillMgr`

被动技能管理器，负责：

- 创建 passive runtime
- 注册到宿主单位的触发列表
- 心跳驱动长时被动效果
- 延迟删除 passive

### 7. `CSSSkillEffect_Buf` / `CSSSkillEffect_Link`

这两个类是很好的旁证。

它们也都实现 `ISSightObject`，并通过 `AddChildSightObject(...)` 挂到父单位上。这说明 **ChildSight 在 C++ 里是一个通用机制，不是被动技能专属 hack**。

### 8. `CSSSkillEffect_Range`

这是重要对照组：

- Range 自己既是 `ISSightObject` 又是 `ISSightLight`
- 它通过 `AddSightObject(this)` 独立进入视野系统
- 不走 child 依附模型

因此可以清楚看出：

- **Range 是独立空间对象**
- **Passive/Buff/Link 是依附式 child 对象**

---

## 核心调用链

### 1. 被动技能挂载主链

`CSSPassiveSkillMgr::AddPassiveSkill(target, passiveSkillId)`
→ 创建 `CSSPassiveSkill`
→ `pTarget->AddPassiveSkill(triggerType, uniqueId)` 注册触发索引
→ `CSSPassiveSkill::OnAdd()`
→ 若 `bIfHasStartEffect && m_pcMasterGO`，调用 `battle->AddChildSightObject(m_pcMasterGO, this)`
→ `CSSightMgr::AddChildSightObject(...)`
→ 对父对象当前所在 `sightArray` 的 watcher 立即补发 `CSSPassiveSkill::OnAppearInSight(...)`
→ 下发 `NotifyPassitiveSkillLoad(82)`

这条链说明：

- 被动技能添加时，**不仅注册触发逻辑**，还会按配置进入可见性系统
- 如果父对象当下已经可见，那么 child 会立即对当前 watcher 补发 Load

### 2. 新 watcher 加入时的补发主链

`CSSBattle::AddISSUserToSight(user, camp)`
→ `CSSightMgr::AddWatcherAndCheck(pSight, pWatcher)`
→ 遍历全部父对象 `m_SightObjectMap`
→ 如果 `pObject->GetOwner()==pSight` 或 `pSight->IsInSight(pObject)`
→ 先调父对象 `pObject->OnAppearInSight(...)`
→ 再遍历 `pSOInfo.childSet`
→ 对每个 child 调 `child->OnAppearInSight(...)`

对被动技能来说，最终就是：

`CSSPassiveSkill::OnAppearInSight(...)`
→ 构造 `NotifyPassitiveSkillLoad`
→ `SendMsgToWatchers(...)`

**这就是“新 watcher 加入后仍能看到已有被动技能视觉状态”的根因。**

### 3. 父对象进出视野时的增量同步主链

`CSSightMgr::OnHeartBeat(...)`
→ 按“敏感对象每帧、非敏感对象每 500ms”调度
→ `CheckObjectInSight(pSight, pObject, soInfo)`

在 `CheckObjectInSight(...)` 内：

- 若当前可见、历史不可见：
  - `soInfo.AddSight(pSight)`
  - 父对象 `OnAppearInSight(...)`
  - `childSet` 全部 `OnAppearInSight(...)`
- 若当前不可见、历史可见：
  - `soInfo.RemoveSight(pSight)`
  - 父对象 `OnDisappearInSight(...)`
  - `childSet` 全部 `OnDisappearInSight(...)`

这说明 child 的 Appear / Disappear **完全继承父对象的视野 diff 结果**。

### 4. 被动技能移除主链

`CSSPassiveSkillMgr::RevmovePassiveSkill(uniqueId)`
→ 进入延迟删除队列
→ 下一轮 `CSSPassiveSkillMgr::OnHeartBeat(...)`
→ 从宿主单位触发表中移除
→ `delete pSkill`
→ `CSSPassiveSkill::~CSSPassiveSkill()`
→ `CSSPassiveSkill::OnRemove()`
→ `battle->RemoveChildSightObject(masterGO, this)`
→ 对当前 watcher 调 `OnDisappearInSight(...)`
→ 下发 `NotifyPassitiveSkillUnLoad(83)`

### 5. 父对象离场主链

`CSSBattle::LeaveBattle(pcGO)`
→ `RemoveSightLight(...)`
→ `RemoveSightObject(pcGO)`
→ `CSSightMgr::RemoveSightObject(...)`
→ 先对 `childSet` 全部发 `OnDisappearInSight(...)`
→ 再对父对象发 `OnDisappearInSight(...)`
→ 从 `m_SightObjectMap` 擦除

这意味着：

- 父对象离场时，不需要单独清每个 child 的 AOI 状态
- 视野系统会统一卸载 child 附属状态

---

## 算法语义与技术细节

### 1. `childSet` 到底是什么

`childSet` 不是“父子对象关系”的通用数据结构，它的真实语义是：

> **当父对象进入/离开某个 sight，除了父对象本体消息外，还需要顺带广播的一组附属可见状态。**

典型成员：

- 被动技能可见效果
- Buff 可见效果
- Link 可见效果

因此它更像“附带广播集合”，而不是“完整子对象树”。

### 2. `sightArray` 的意义

`SSightObjectInfo.sightArray` 只缓存 **父对象已经处于哪些 sight 中**。

它的作用是让 `CheckObjectInSight(...)` 能做增量 diff：

- 当前判断为可见，但历史没记录 → 触发 Appear
- 当前判断为不可见，但历史有记录 → 触发 Disappear

这比“每帧全量重发可见快照”更节省消息量。

### 3. 为什么被动技能自己不做空间判定

`CSSPassiveSkill` 的 `GetSightPosX/Y()` 返回 0，本身几乎已经在接口层表明：

- 它不是一个真正占据空间位置的 AOI 对象
- 它的可见性完全取决于父对象

这是一种很典型的“**逻辑附着于单位、表现跟随单位**”的建模方式。

### 4. `bIfHasStartEffect` 是进入视野链的门禁

被动技能并不是全部都参与视野同步。

只有满足：

- `m_pCfg->bIfHasStartEffect == true`

才会在 `OnAdd()` 时执行 `AddChildSightObject(...)`，在 `OnRemove()` 时执行 `RemoveChildSightObject(...)`。

这说明 C++ 的设计假设是：

- 有些 passive 只是数值逻辑，不需要视觉 Load/Unload
- 只有“带可见开始效果”的 passive，才需要进 AOI 表现同步链

### 5. 新 watcher 补发与父对象进入视野补发，不是同一入口

容易混淆的两条链：

- **新 watcher 加入**：`AddWatcherAndCheck(...)`
- **父对象状态变化**：`CheckObjectInSight(...)`

两者都会触发 child 的 `OnAppearInSight(...)`，但语义不同：

- 前者是 **状态回放 / catch-up**
- 后者是 **增量变化 / diff**

这也是 Java 迁移里最容易漏掉的点：

- 如果只补“对象刚进入视野时”的消息，而没有补“新 watcher 加入后对已有对象的补发”，表现就会少一截。

### 6. 调度频率依赖父对象类型

`CSSightMgr::OnHeartBeat(...)` 的调度策略：

- `Sensitive`：每次 heartbeat 都检查
- `Insensitive`：默认每 500ms 才全量检查一次

`CSSHero` 是 `Sensitive`；`CSSPassiveSkill`、`Buff`、`Link` 默认都是 `Insensitive`。

但对 passive 而言，这一点并不关键，因为它本来就不独立参与空间判断。**真正决定其可见性刷新节奏的是父对象。**

### 7. watcher 移除时不会主动补发 Disappear

`CSSight::RemoveWatcher(...)` 只是把 watcher 从 `m_watcherVec` 里删掉，不会主动给这个 watcher 发一轮 `OnDisappearInSight(...)`。

这意味着：

- watcher 断线/离开，并不是靠一套完整的 Disappear 消息做收尾
- 而是直接退出订阅集合

这个细节在做“严格事件镜像”迁移时要注意，不要误补一套 C++ 本来没有的 watcher 离场 Disappear 广播。

### 8. 协议层含义

被动技能可见状态对应协议：

- `NotifyPassitiveSkillLoad`：消息号 `82`
- `NotifyPassitiveSkillUnLoad`：消息号 `83`

字段很轻量：

- `guid`：宿主对象 GUID
- `skillid`：被动技能 ID
- `uniqueid`：运行时唯一 ID

这再次说明它同步的是“**附着在对象身上的一个可见状态实例**”，不是独立世界对象快照。

---

## 为什么这样设计

### 1. 设计动机

从源码结构可以推断，C++ 这里追求的是：

- **把真正需要空间判断的对象数量降到最少**
- **让附属表现与父对象保持绝对一致的可见性生命周期**
- **让新 watcher 加入时能统一走同一套状态回放逻辑**

如果 passive 自己作为独立 sight object：

- 要单独算位置
- 要单独缓存 sight 状态
- 要单独处理和父对象不同步的风险
- 要额外解决“父死了 / 父离场了 / 父隐身了”的联动问题

而走 child 模型以后，这些问题几乎都自动被父对象生命周期吸收了。

### 2. 可推断的设计原则

可以把它总结成一句话：

> **空间对象负责可见性判断，附属效果对象负责在父对象可见时做轻量消息投递。**

这也是 Buff / Link / Passive 三者都复用同一机制的原因。

---

## 优点、局限与坑点

### 优点

- **性能更稳**：child 不做独立 AOI 计算。
- **一致性更好**：父对象进入/离开视野时，child 自动一起同步。
- **补发自然**：新 watcher 加入时，只要遍历父对象并顺带遍历 `childSet` 即可。
- **协议更轻**：只同步附着状态，不需要完整世界对象建模。
- **机制复用强**：Buff、Link、Passive 共用一套 ChildSight 模板。

### 局限

- **语义比较隐式**：单看 `CSSPassiveSkill` 很难意识到“新 watcher 补发”发生在 `CSSightMgr::AddWatcherAndCheck(...)`。
- **跨模块耦合重**：Passive 的可见性依赖 SightSystem，而不是 passive manager 自己闭环。
- **不适合独立空间对象**：如果效果需要脱离父对象独立存在，就不能走 child 模型。
- **源码入口分散**：要把这套逻辑看明白，必须同时看 `PassiveSkill`、`Battle`、`SightMgr`、`GameUnit`。

### 迁移时最容易漏的坑

- 只补 `onAdd/onRemove`，**漏掉新 watcher 加入时的 catch-up**
- 只补 `sendAppear`，**漏掉 `sendDisappear` 的 child 卸载**
- 把 passive 当成独立 AOI 对象处理，结果复杂度上升且语义跑偏
- 忽略 `bIfHasStartEffect` 门禁，导致所有 passive 都错误参与可见性同步

---

## 对 Java 迁移的直接启示

如果 Java 要对齐这套语义，至少要保证四件事：

1. **被动技能挂载时**
   - 对 `hasStartEffect=true` 的 passive 发 load 通知
2. **被动技能卸载时**
   - 对当前 watcher 发 unload 通知
3. **新 watcher 进入视野时**
   - 要把单位身上当前仍然活跃的 `hasStartEffect=true` passive 全部补发一遍
4. **单位离开 watcher 视野时**
   - 要把这些 passive 也一并补发 unload

也就是说，Java 不能只做“事件触发型广播”，还必须做“**状态快照型补发**”。

## Java 侧实现情况（2026-06-12）

### 1. 被动技能通知重构

> 重构目标：统一被动技能通知的消息发送入口，消除冗余依赖。

#### 1.1 重构前

```
PassiveSkillNotifyHelper / BattleNotifyService
    ↓ 调用
SightSystem.sendMsgToAllWatcher(...) / sendToVisibleOrBroadcast(...)
    ↓ 委托
BattleSession.BattleOutbound.broadcast(...) / BattleUnicastOutbound.sendToUser(...)
```

#### 1.2 重构后

```
PassiveSkillNotifyHelper / BattleNotifyService
    ↓ 直接调用
BattleSession.sendMsgToAllWatcher(...) / sendMsgToWatchers(...)
    ↓ 内部路由
BattleSession.BattleOutbound.broadcast(...) / BattleUnicastOutbound.sendToUser(...)
```

#### 1.3 重构内容

1. **`BattleNotifyService` 被动技能相关方法重构**：
   - `notifyPassiveSkillLoad`：改为 `session.sendMsgToAllWatcher()`
   - `notifyPassiveSkillUnload`：改为 `session.sendMsgToAllWatcher()`
   - `notifyPassiveSkillCoolDown`：改为 `session.sendMsgToAllWatcher()`
   - `notifyPassiveSkillRelease`：改为 `session.sendMsgToAllWatcher()`

2. **删除 `SightSystem` 中的冗余方法**：
   - `sendMsgToAllWatcher(objGuid, msg, msgId)` → 改为业务系统直接调用 `session.sendMsgToAllWatcher(objGuid, msg, msgId)`
   - `sendToVisibleOrBroadcast()` → 已删除，由 `session.sendMsgToAllWatcher()` 替代

#### 1.4 对齐情况

| C++ 调用点 | Java 调用点 | 状态 |
|---|---|---|
| `SSPassiveSkill.cpp:273`（`NotifyPassitiveSkillReleaseToGC`） | `PassiveSkillNotifyHelper.notifyPassiveSkillRelease` | ✅ 已对齐 |
| `SSPassiveSkill.cpp:OnAppearInSight`（`NotifyPassitiveSkillLoad`） | `PassiveSkillNotifyHelper.notifyPassiveSkillLoad` | ✅ 已对齐 |
| `SSPassiveSkill.cpp:OnDisappearInSight`（`NotifyPassitiveSkillUnLoad`） | `PassiveSkillNotifyHelper.notifyPassiveSkillUnload` | ✅ 已对齐 |

### 2. Java 对应面

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/PassiveSkillNotifyHelper.java`
  - `notifyPassiveSkillLoad(...)`
  - `notifyPassiveSkillUnload(...)`
  - `notifyPassiveSkillCoolDown(...)`
  - `notifyPassiveSkillRelease(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleNotifyService.java`
  - `notifyPassiveSkillLoad(...)`
  - `notifyPassiveSkillUnload(...)`
  - `notifyPassiveSkillCoolDown(...)`
  - `notifyPassiveSkillRelease(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`
  - `sendMsgToAllWatcher(...)`
  - `sendMsgToWatchers(...)`

---

## 最值得回看的源码定位

### 视野主干

- `SceneServer/SSBattleMgr/SSightMgr.h`
  - `SSightObjectInfo`
  - `childSet`
  - `sightArray`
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
  - `AddSightLight(...)`
  - `IsInSight(...)`

### 战斗层入口

- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `AddISSUserToSight(...)`
  - `AddChildSightObject(...)`
  - `SendMsgToWatchers(...)`
- `SceneServer/SSBattleMgr/SSBattle_Scene.cpp`
  - `EnterBattle(...)`
  - `LeaveBattle(...)`

### 被动技能主干

- `SceneServer/SSBattleMgr/SSPassiveSkillMgr.cpp`
  - `AddPassiveSkill(...)`
  - `RevmovePassiveSkill(...)`
  - `OnHeartBeat(...)`
- `SceneServer/SSBattleMgr/SSPassiveSkill.cpp`
  - `OnAdd()`
  - `OnRemove()`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSGameUnit.cpp`
  - `AddPassiveSkill(...)`
  - `OnPassitiveSkillCalled(...)`

### 旁证 / 对照组

- `SceneServer/SSBattleMgr/SSSkillEffect_Buf.cpp`
  - `AddBuffEffect(...)`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Link.cpp`
  - `Begin()`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Range.cpp`
  - `Begin()`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`

---

## 一句话记忆法

> **Passive 的 ChildSight 本质不是“被动技能自己有一套 AOI”，而是“父单位 AOI diff 时，顺带把挂在 `childSet` 上的附属状态一起广播”。**

因此：

- `AddWatcherAndCheck(...)` 解决 **新 watcher 补发**
- `CheckObjectInSight(...)` 解决 **父对象进出视野增量同步**
- `AddChildSightObject(...)` / `RemoveChildSightObject(...)` 解决 **附属状态挂载与卸载**

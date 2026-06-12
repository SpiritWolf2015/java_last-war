## Spec: `add-sight-object-call`

> 对应 change：`add-sight-object-call`
> 目的：移植 C++ `CSSBattle::AddSightObject` / `RemoveSightObject` 函数调用链到 Java

---

## 1. 功能规格

### 1.1 `SightSystem.addSightObject(ISSightObject obj)`

**功能**：将视野对象注册到视野系统，并立即向可见观察者发送 Appear 消息。

**对齐 C++**：`CSSightMgr::AddSightObject` (SSightMgr.cpp:75-92)

**输入**：
- `obj`：`ISSightObject` 接口实现（如 `GameUnit`、`RangeSightObject` 等）

**输出**：无（void 方法）

**行为**：
1. 参数校验：`obj == null` 时直接返回
2. 遍历所有 `CssSight`（通过 `cssSightMgr.getSightList()`）
3. 判断对象是否在该 sight 中可见：
   - `obj.isInSightContainer(sight, obj.getSightGuid())`（对象属于该 sight 容器）
   - 或 `sight.isInSight(ctx, obj)`（在视野距离内且未隐身）
4. 若可见：记录该 sight 到对象的可见 sight 集合
5. 若该 sight 有观察者（`sight.hasWatcher()`）：立即调用 `obj.onAppearInSight(watcherGuid, ctx)`
6. 将对象注册到 `sightRegistryCenter`

**异常**：不抛出异常，仅记录日志。

---

### 1.2 `SightSystem.removeSightObject(ISSightObject obj)`

**功能**：将视野对象从视野系统注销，并立即向观察者发送 Disappear 消息。

**对齐 C++**：`CSSightMgr::RemoveSightObject` (SSightMgr.cpp:116-135)

**输入**：
- `obj`：`ISSightObject` 接口实现

**输出**：无（void 方法）

**行为**：
1. 参数校验：`obj == null` 时直接返回
2. 获取对象当前可见的 sight 集合（从 `sightRegistryCenter` 或内部映射）
3. 遍历所有可见 sight：
   - 先对子对象发送 `onDisappearInSight`
   - 再对父对象本体发送 `onDisappearInSight`
4. 将对象从 `sightRegistryCenter` 注销

**异常**：不抛出异常，仅记录日志。

---

## 2. 调用点规格

### 2.1 单位进入战场时调用 `addSightObject`

**对齐 C++**：`CSSBattle::EnterBattle` (SSBattle_Scene.cpp:70)

**Java 调用位置**：`BattleSession.enterBattle()` 或类似方法

**调用顺序**（对齐 C++）：
1. 先添加视野光源：`sightSystem.addSightLight(unit, unit.getCamp())`
2. 再添加为可见对象：`sightSystem.addSightObject(unit)`

---

### 2.2 单位离开战场时调用 `removeSightObject`

**对齐 C++**：`CSSBattle::LeaveBattle` (SSBattle_Scene.cpp:92-98)

**Java 调用位置**：`BattleSession.leaveBattle()` 或类似方法

**调用顺序**（对齐 C++）：
1. 先注销可见对象：`sightSystem.removeSightObject(unit)`
2. 再移除视野光源：`sightSystem.removeSightLight(unit, unit.getCamp())`

---

### 2.3 范围技能效果开始时调用 `addSightObject`

**对齐 C++**：`CSSSkillEffect_Range::Begin` (SSSkillEffect_Range.cpp:98-101)

**Java 调用位置**：`RangeSightObject.onCreate()` 或类似方法

**调用逻辑**：
```java
if (rangeEffectConfig.hasEffect) {
    sightSystem.addSightLight(this, this, camp);
    sightSystem.addSightObject(this);
}
```

---

### 2.4 范围技能效果结束时调用 `removeSightObject`

**对齐 C++**：`CSSSkillEffect_Range::End` (SSSkillEffect_Range.cpp:109-115)

**Java 调用位置**：`RangeSightObject.onDestroy()` 或类似方法

**调用逻辑**：
```java
if (rangeEffectConfig.hasEffect) {
    sightSystem.removeSightObject(this);
    sightSystem.removeSightLight(this, this, camp);
}
```

---

## 3. 非功能性规格

### 3.1 线程安全

- 必须在 BattleSession executor 线程中执行
- 不能在外部线程直接调用 `addSightObject` / `removeSightObject`

### 3.2 幂等性

- `addSightObject` 应支持重复调用（幂等）
- `removeSightObject` 应支持重复调用（幂等）

### 3.3 性能

- `addSightObject` 遍历所有 sight，时间复杂度 O(S)（S = sight 数量，通常 ≤ 10）
- `removeSightObject` 遍历对象可见的 sight，时间复杂度 O(V)（V = 可见 sight 数量，最多 3）

---

## 4. 测试规格

### 4.1 单元测试

| 测试方法 | 测试场景 | 状态 |
|---------|---------|------|
| `testAddSightObjectWhenSightExists` | 验证 sight 存在时注册对象并发送 Appear | 待实现 |
| `testAddSightObjectWhenSightNotExists` | 验证 sight 不存在时不发送 Appear | 待实现 |
| `testAddSightObjectWithNull` | 验证 `obj == null` 时的边界情况 | 待实现 |
| `testRemoveSightObjectWhenRegistered` | 验证已注册对象注销并发送 Disappear | 待实现 |
| `testRemoveSightObjectWhenNotRegistered` | 验证未注册对象调用时不抛出异常 | 待实现 |

### 4.2 集成测试

- 单位进入战场 → 验证 `addSightObject` 被调用
- 单位离开战场 → 验证 `removeSightObject` 被调用
- 范围效果开始 → 验证 `addSightObject` 被调用
- 范围效果结束 → 验证 `removeSightObject` 被调用

---

## 5. 依赖关系

### 5.1 依赖的 Java 类/方法

- `ISSightObject` 接口：`onAppearInSight`、`onDisappearInSight`、`isInSightContainer`、`getSightGuid`
- `CssSight` 类：`isInSight`、`hasWatcher`、`getWatchers`
- `CssSightMgr` 类：`getSightList`
- `SightRegistryCenter` 接口：`registerObject`、`unregisterObject`
- `SightNotifyService` 类：发送 Appear/Disappear 协议

### 5.2 被依赖的调用点

- `BattleSession.enterBattle()`：调用 `addSightObject`
- `BattleSession.leaveBattle()`：调用 `removeSightObject`
- `RangeSightObject.onCreate()`：调用 `addSightObject`
- `RangeSightObject.onDestroy()`：调用 `removeSightObject`

---

## 6. 验收标准

### 6.1 功能验收

- [ ] `SightSystem.addSightObject` 方法存在且行为对齐 C++
- [ ] `SightSystem.removeSightObject` 方法存在且行为对齐 C++
- [ ] 单位进入战场时，`addSightObject` 被调用
- [ ] 单位离开战场时，`removeSightObject` 被调用
- [ ] 范围效果开始时，`addSightObject` 被调用
- [ ] 范围效果结束时，`removeSightObject` 被调用

### 6.2 测试验收

- [ ] 所有单元测试通过（5 个测试方法）
- [ ] 所有集成测试通过（4 个场景）

### 6.3 代码验收

- [ ] 代码符合项目规范（命名、注释、日志）
- [ ] 无 CheckStyle 警告
- [ ] 无 FindBugs 警告

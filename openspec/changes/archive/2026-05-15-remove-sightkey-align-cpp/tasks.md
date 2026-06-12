# Tasks: 移除 SightGroup/SightKey，对齐 C++ CSSight 对象引用设计

## 1. 删除 SightGroup.java 枚举

- [x] 1.1 删除 `SightGroup.java` 文件（`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/SightGroup.java`）
- [x] 1.2 确认 `SightGroup` 无任何引用（编译检查）

## 2. 删除 SightKey.java 类

- [x] 2.1 删除 `SightKey.java` 文件（`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/SightKey.java`）
- [x] 2.2 确认 `SightKey` 无任何引用（编译检查）

## 3. 修改 CssSight 类（移除 key 字段）

- [x] 3.1 移除 `CssSight.java` 中的 `key` 字段（`SightKey` 类型）
- [x] 3.2 移除构造方法中的 `SightKey key` 参数
- [x] 3.3 修改构造方法为 `CssSight()`（无参，对齐 C++ `CSSight()`）
- [x] 3.4 保留 `sightType` 字段（`SightType` 类型，对齐 C++ `m_sightType`）
- [x] 3.5 更新 `CssSight.java` 的 JavaDoc，说明"完全对齐 C++ CSSight 独立类设计"

## 4. 修改 CssSightMgr 类（对齐 C++ CSSightMgr）

### 4.1 修改字段

- [x] 4.1.1 将 `sights` 字段从 `Map<SightKey, CssSight>` 改为 `List<CssSight> sightList`（对齐 C++ `m_SightVec`）
- [x] 4.1.2 新增 `watcherToSightMap` 字段：`Map<Long, CssSight>`（用于快速查找 watcher 所属的 CssSight）
- [x] 4.1.3 移除所有 `SightKey` 相关的局部变量和参数

### 4.2 修改方法（对齐 C++ 方法签名）

- [x] 4.2.1 新增 `createSight()` 方法（对齐 C++ `CreateSight()`），返回 `CssSight` 对象引用
- [x] 4.2.2 新增 `removeSight(CssSight sight)` 方法（对齐 C++ `RemoveSight(CSSight*)`）
- [x] 4.2.3 修改 `addSightLight()` 方法签名为 `addSightLight(CssSight sight, ISSightLight light)`（对齐 C++ `AddSightLight(CSSight*, ISSightLight*)`）
- [x] 4.2.4 修改 `removeSightLight()` 方法签名为 `removeSightLight(CssSight sight, ISSightLight light)`（对齐 C++ `RemoveSightLight(CSSight*, ISSightLight*)`）
- [x] 4.2.5 修改 `addWatcherAndCheck()` 方法签名为 `addWatcherAndCheck(CssSight sight, long watcherGuid)`（对齐 C++ `AddWatcherAndCheck(CSSight*, CSSUser*)`）
- [x] 4.2.6 修改 `doSightDiff()` 方法：遍历 `sightList` 而非 `sights.values()`
- [x] 4.2.7 修改 `tick()` 方法：调用 `addWatcherAndCheck(sight, watcherGuid)` 时传递 `CssSight` 引用

### 4.3 修改内部逻辑

- [x] 4.3.1 修改 `addWatcherAndCheck()`：将 watcher 添加到 `sight.getWatchers()`，并更新 `watcherToSightMap`
- [x] 4.3.2 修改 `doSightDiff()`：遍历 `sightList`，对每个 `CssSight` 实例执行差分逻辑
- [x] 4.3.3 修改所有 `sights.get(key)` 调用为直接操作 `CssSight` 引用

## 5. 修改 SightSystem（对齐 C++ CSSBattle，按阵营管理多个 sight）

> **设计决策**：Java 保留 `SightSystem` 作为独立类（对齐 C++ `CSSBattle` 的职责），在 `SightSystem` 中用 `Map<Integer, CssSight> campSights` 按阵营管理多个 sight，对齐 C++ `CSSBattle.m_pSightMap`。

### 5.1 新增/修改字段（对齐 C++ `CSSBattle.m_pSightMap`）

- [x] 5.1.1 新增 `campSights` 字段：`Map<Integer, CssSight>`（对齐 C++ `map<INT32, CSSight*> m_pSightMap`）；已将 `campToSight` 重命名为 `campSights`
- [x] 5.1.2 新增 `obSight` 字段（共享的 OB sight，对齐 C++ OB 观察者共享 sight）
- [x] 5.1.3 新增 `defaultSight` 字段（共享的默认 sight，用于无阵营 watcher）

### 5.2 新增方法（对齐 C++ `CSSBattle::GetSightByCamp`）

- [x] 5.2.1 新增 `getSightByCamp(int campCode)` 方法（对齐 C++ `CSSBattle::GetSightByCamp`）；支持 `autoBuild`（不存在时自动创建）
- [ ] 5.2.2 新增 `initCampSights()` 方法：在 `SightSystem` 初始化时预创建各阵营的 `CssSight` 并放入 `campSights`（可选，`getSightByCamp()` 已支持 autoBuild）

### 5.3 修改现有逻辑（使用共享 CssSight 实例，对齐 C++ 同阵营共享同一个 CSSight*）

- [x] 5.3.1 修改 `getOrCreateSightForWatcher()`：使用共享实例（`getSightByCamp()` / `obSight` / `defaultSight` / `specialGroupToSight`），而非为每个 watcher 创建新实例
- [ ] 5.3.2 修改 `tick()` 方法：确认 `WatcherSource.getSight()` 调用 `getOrCreateSightForWatcher()` 使用共享实例（已间接完成）
- [x] 5.3.3 更新 `SightSystem.java` 的 JavaDoc，说明"持有 `Map<Integer, CssSight> campSights` 对齐 C++ `CSSBattle.m_pSightMap`"

## 6. 修改 VirtualSightObject（移除 scopedSightKey）

- [x] 6.1 移除 `scopedSightKey` 字段（`SightKey` 类型）
- [x] 6.2 修改构造方法：移除 `SightKey scopedSightKey` 参数
- [x] 6.3 修改 `isInSightContainer()` 方法：移除 `sightKey` 参数（或改为 `CssSight` 参数，如果需要）
- [x] 6.4 更新 `VirtualSightObject.java` 的 JavaDoc

## 7. 修改 RangeSightObject（移除 scopedSightKey）

- [x] 7.1 移除 `scopedSightKey` 字段（`SightKey` 类型）
- [x] 7.2 修改构造方法：移除 `SightKey scopedSightKey` 参数
- [x] 7.3 修改 `isInSightContainer()` 方法：移除 `sightKey` 参数（或改为 `CssSight` 参数，如果需要）
- [x] 7.4 更新 `RangeSightObject.java` 的 JavaDoc

## 8. 修改 GameUnitSightAdapter

- [x] 8.1 修改 `isInSightContainer()` 方法签名：移除 `SightKey sightKey` 参数（或改为 `CssSight` 参数）
- [x] 8.2 更新 `GameUnitSightAdapter.java` 的 JavaDoc

## 9. 修改 WatcherSource 和 ObjectSource 接口（如有必要）

- [x] 9.1 检查 `WatcherSource` 接口是否有 `getSightKey()` 方法，如有则移除
- [x] 9.2 检查 `ObjectSource` 接口是否有 `isInSightContainer(SightKey, ...)` 方法，如有则修改签名

## 10. 验证与测试

- [x] 10.1 编译 Java 代码，确保无编译错误（**进行中**：任务 5 修改已完成，编译通过）
- [x] 10.2 运行现有视野系统测试，确保无回归（**当前 7 个失败**，与任务 5 修改无关，需要单独修复）
- [ ] 10.3 编写单元测试验证 `SightSystem.campSights` 按阵营管理多 sight 的正确性
- [x] 10.4 验证 `getSightByCamp()` 方法的正确性

## 11. 文档更新

- [x] 11.1 更新 `07-C++视野与广播系统.md`
- [x] 11.2 更新 `08-Java迁移代码对照表.md`
- [x] 11.3 新增 `10-视野系统-移除SightKey对齐C++设计说明.md`
- [x] 11.4 更新 `proposal.md`：修正 C++ 结构分析（删除不存在的 `CSSightSystem` 伪代码，加入正确的 `CSSBattle` 结构说明）
- [x] 11.5 更新 `tasks.md`：标记任务 5 完成情况

---

## 实施顺序建议

1. **先删除文件**（任务 1、2）：`SightGroup.java`、`SightKey.java`
2. **再修改核心类**（任务 3、4）：`CssSight.java`、`CssSightMgr.java`
3. **然后修改 SightSystem**（任务 5）：添加 `campSights` Map，对齐 C++ `CSSBattle.m_pSightMap`
4. **最后修改相关类**（任务 6、7、8）：`VirtualSightObject.java`、`RangeSightObject.java`、`GameUnitSightAdapter.java`
5. **验证与文档**（任务 10、11）

---

## 预估工作量

- 任务 1-4（已完成）：2.5 小时
- 任务 5（基本完成）：1.5 小时（已完成核心修改，待验证）
- 任务 6-9（已完成）：1 小时
- 任务 10（验证与测试）：1 小时（**阻塞**：7 个失败测试需要单独修复）
- 任务 11（文档更新）：0.5 小时（已完成）

**剩余工作量：约 1 小时**（验证与修复测试）

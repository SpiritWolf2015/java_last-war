## 1. 创建 CssSight.java 独立类

- [x] 1.1 在 `com.gzc.just.play.last.war.sceneserver.sight.cssight` 包中新建 `CssSight.java`
- [x] 1.2 将 `CssSightMgr.Sight` 内部类的所有字段复制到 `CssSight`：`key`（`SightKey`）、`watchers`（`Map<Long, Set<Long>>`）、`lightSet`（`Set<ISSightLight>`）、`sightType`（`SightType`）
- [x] 1.3 将 `CssSightMgr.Sight` 内部类的所有方法复制到 `CssSight`：`hasWatcher()`、`addSightLight()`、`removeSightLight()`、`clear()`、`isInSight()`
- [x] 1.4 确保 `CssSight` 的构造方法为 `CssSight(SightKey key)`（与原内部类一致）
- [x] 1.5 添加类级 JavaDoc，说明"对齐 C++ CSSight 独立类的设计"

## 2. 修改 CssSightMgr 引用 Sight → CssSight

- [x] 2.1 将 `CssSightMgr.sights` 字段的值类型从 `Sight` 改为 `CssSight`（`Map<SightKey, CssSight>`）
- [x] 2.2 修改 `CssSightMgr.addSightLight()`：将 `new Sight(key)` 改为 `new CssSight(key)`
- [x] 2.3 修改 `CssSightMgr.removeSightLight()`：将 `Sight sight = sights.get(key)` 的类型从 `Sight` 改为 `CssSight`
- [x] 2.4 修改 `CssSightMgr.doSightDiff()`：将所有 `Sight sight` 局部变量改为 `CssSight sight`
- [x] 2.5 修改 `CssSightMgr` 中其他引用 `Sight` 内部类的地方，改为 `CssSight`

## 3. 删除 CssSightMgr 中的 Sight 内部类定义

- [x] 3.1 删除 `CssSightMgr.java` 中的 `private static final class Sight {...}` 定义
- [x] 3.2 确保 `CssSightMgr.java` 中不再有对 `Sight` 内部类的引用（编译检查）

## 4. 处理 WatcherState 内部类（如需要）

- [x] 4.1 检查 `WatcherState` 是否也被 `CssSight` 需要（结论：不需要，`CssSight.watchers` 类型为 `Map<Long, Set<Long>>`）
- [x] 4.2 将 `WatcherState` 删除，`CssSight.watchers` 直接使用 `Map<Long, Set<Long>>`
- [x] 4.3 修改 `CssSightMgr` 中所有使用 `WatcherState` 的地方，改为使用 `Set<Long>`

## 5. 验证与测试

- [x] 5.1 编译 Java 代码，确保无编译错误
- [x] 5.2 运行现有视野系统测试（`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`），确保无回归
- [ ] 5.3 编写单元测试验证 `CssSight` 独立类的正确性（可选，因为原有逻辑未变）

## 6. 文档更新

- [x] 6.1 更新 `07-C++视野与广播系统.md`：补充 `CSSight` 独立类设计的说明
- [x] 6.2 更新 `08-Java迁移代码对照表.md`：将 `CSSight` 类的对齐状态更新为"✅ 已实现（独立类）"
- [x] 6.3 在 `SceneServerAnalysis/details/` 下新增 `09-视野系统-CssSight独立类设计说明.md`（可选，沉淀设计决策）

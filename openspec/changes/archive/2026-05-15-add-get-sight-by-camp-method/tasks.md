## 1. 准备工作

- [x] 1.1 分析 C++ `CSSBattle::GetSightByCamp` 函数的完整调用流程逻辑链条
- [x] 1.2 修改 Java 中 `GameObjectCamp` 枚举，使其与 C++ 中的 `EGameObjectCamp` 枚举**完全一致**（包括命名和代码值）
  - [x] 1.2.1 修改 `GameObjectCamp.java` 枚举定义，改为：
    ```java
    public enum GameObjectCamp {
        ALL_ENEMY(-1),    // 对应 C++ 的 eGOCamp_AllEnemy
        ALL_PEACE(0),     // 对应 C++ 的 eGOCamp_AllPeace
        CAMP_1(1),       // 对应 C++ 的 eGOCamp_1
        CAMP_2(2),       // 对应 C++ 的 eGOCamp_2
        CAMP_3(3),       // 对应 C++ 的 eGOCamp_3
        CAMP_4(4),       // 对应 C++ 的 eGOCamp_4
        CAMP_5(5),       // 对应 C++ 的 eGOCamp_5
        CAMP_6(6);       // 对应 C++ 的 eGOCamp_6
    }
    ```
  - [x] 1.2.2 删除现有的 `NEUTRAL`、`RED`、`BLUE`、`MONSTER` 枚举值
  - [x] 1.2.3 修改所有使用 `GameObjectCamp.RED` 的地方，将其改为 `GameObjectCamp.CAMP_1`（影响多个文件）
  - [x] 1.2.4 修改所有使用 `GameObjectCamp.BLUE` 的地方，将其改为 `GameObjectCamp.CAMP_2`（影响多个文件）
  - [x] 1.2.5 修改所有使用 `GameObjectCamp.MONSTER` 的地方，根据实际语义选择 `GameObjectCamp.CAMP_3` 或其他 `CAMP_*`（影响 13 个文件）
  - [x] 1.2.6 修改所有使用 `GameObjectCamp.NEUTRAL` 的地方，将其改为 `GameObjectCamp.ALL_PEACE`（影响 6 个文件）
  - [x] 1.2.7 更新 `GameObjectCamp.fromCode(int code)` 方法，使其支持新的枚举值
  - [x] 1.2.8 添加 `GameObjectCamp.fromCode(int code)` 方法的测试用例（创建 `GameObjectCampTest.java`）
  - [x] 1.2.9 确保编译通过，所有使用 `GameObjectCamp` 的地方都已正确修改
- [x] 1.3 确认 Java 中 `SightType` 枚举不需要扩展，已覆盖 C++ 中的所有视野类型

## 2. 实现 getSightByCamp 方法

- [x] 2.1 在 `SightSystem.java` 中添加 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)` 方法签名
- [x] 2.2 实现从 `campToSight` 中查找指定阵营的 `CssSight` 的逻辑
- [x] 2.3 实现当阵营视野不存在且 `ifAutoBuild=true` 时自动创建新 `CssSight` 的逻辑
- [x] 2.4 实现当 `ifOBSight=true` 时设置返回的 `CssSight` 类型为 `SightType.OB` 的逻辑
- [x] 2.5 实现当阵营视野不存在且 `ifAutoBuild=false` 时返回 `null` 的逻辑
- [x] 2.6 实现当阵营为 `GameObjectCamp.ALL_ENEMY` 时不自动创建阵营视野的逻辑

## 3. 修改相关调用点

- [x] 3.1 修改 `SightSystem.java` 中与阵营视野相关的调用点，使用新的 `getSightByCamp` 方法
- [x] 3.2 确保 `getSightForWatcher` 方法在特定情况下调用 `getSightByCamp` 方法，减少重复逻辑

## 4. 测试验证

- [x] 4.1 编写单元测试验证 `getSightByCamp` 方法的基本功能
- [x] 4.2 测试验证：当阵营视野存在时，返回该阵营视野
- [x] 4.3 测试验证：当阵营视野不存在且 `ifAutoBuild=true` 时，自动创建新阵营视野
- [x] 4.4 测试验证：当阵营视野不存在且 `ifAutoBuild=false` 时，返回 `null`
- [x] 4.5 测试验证：当 `ifOBSight=true` 时，设置返回的 `CssSight` 类型为 `SightType.OB`
- [x] 4.6 测试验证：当阵营为 `GameObjectCamp.ALL_ENEMY` 时，不自动创建阵营视野
- [x] 4.7 运行现有测试，确保没有引入新的回归

## 5. 文档更新

- [x] 5.1 更新 `SightSystem.java` 的 JavaDoc，说明 `getSightByCamp` 方法对齐 C++ `CSSBattle::GetSightByCamp` 函数
- [x] 5.2 更新迁移文档，记录 `getSightByCamp` 方法的实现和调用流程
  - [x] 5.2.1 更新 `details/07-视野系统-CSSight与CSSightMgr设计和算法详解.md`
    - 在 "## 关键类与职责" -> "### 1. `CSSBattle`" 部分，添加 `GetSightByCamp` 函数的详细分析
    - 添加子章节 "#### `GetSightByCamp` 函数详解"，包括：
      - 函数签名：`CSSight* GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild = FALSE, bool bIfOBSight = FALSE)`
      - 参数含义：`eCamp`（阵营）、`bIfAutoBuild`（是否自动创建）、`bIfOBSight`（是否OB类型）
      - 返回值：成功返回 `CSSight*`，失败返回 `NULL`
      - 实现逻辑：从 `m_pSightMap` 查找 -> 如果找到且 `bIfOBSight=true` 设置类型 -> 如果没找到且 `bIfAutoBuild=true` 且不是 `eGOCamp_AllEnemy` 则创建 -> 否则返回 `NULL`
      - 调用点分析：列出所有调用 `GetSightByCamp` 的函数和调用场景
  - [x] 5.2.2 更新 `details/09-视野系统-CssSight独立类设计说明.md`
    - 在文档末尾添加新章节 "## 4. `getSightByCamp` 方法实现"
    - 添加内容：
      - Java 方法签名：`getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)`
      - 对齐 C++ 的设计决策：
        - 使用 `campToSight` (Map<Integer, CssSight>) 对齐 C++ 的 `m_pSightMap` (map<EGameObjectCamp, CSSight*>)
        - 使用 `computeIfAbsent` 对齐 C++ 的 `bIfAutoBuild=true` 自动创建逻辑
        - 使用 `obSight` 实例对齐 C++ 的 `bIfOBSight=true` 和 `ESightType_OB`
        - 返回 `null` 对齐 C++ 返回 `NULL`
      - 方法实现代码片段
      - 与 `getSightForWatcher` 方法的关系：说明 `getSightForWatcher` 在特定情况下调用 `getSightByCamp`
  - [x] 5.2.3 创建新文档 `details/11-视野系统-GetSightByCamp函数分析与Java实现.md`
    - 文档目的：专门记录 `GetSightByCamp` 函数的完整分析和 Java 实现细节
    - 章节结构：
      - "## 1. C++ `GetSightByCamp` 函数分析"
        - 函数签名和参数含义
        - 返回值说明
        - 完整实现逻辑（附代码片段）
        - 调用流程链条分析（调用点列表和调用场景）
      - "## 2. Java `getSightByCamp` 方法实现"
        - 方法签名和设计决策
        - 完整实现逻辑（附代码片段）
        - 与 C++ 的对应关系表
      - "## 3. 调用流程链条迁移"
        - C++ 调用点列表
        - Java 对应调用点实现状态
        - 已迁移的调用点详细说明
        - 待迁移的调用点计划
      - "## 4. 测试验证"
        - 单元测试覆盖情况
        - 集成测试覆盖情况
      - "## 5. 迁移提示"
        - Java 实现与 C++ 的差异点
        - 潜在的风险和注意事项
        - 后续优化方向

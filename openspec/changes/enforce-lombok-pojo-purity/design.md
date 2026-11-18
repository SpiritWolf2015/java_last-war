## 决策 1 · 严格结构判据，与现有方法体判据并存

用户判定口径：「POJO 用 Lombok，代码可读判断简单，POJO 能有写函数就不对，必须移走」。
本轮把它落成**结构门禁**：`InBattlePojo` 源码里除构造器与 `record`/`enum` 声明外，
SHALL NOT 出现任何手写方法声明。Lombok 生成的访问器不在源码里，因此用 `@Getter`/`@Setter`/
`@Data` 替换手写访问器后，POJO 源码只剩字段 + 构造器 + 注解，一眼可判。

现有 `hasBusinessFeature`（按时间源 / synchronized / 写自身字段 / 控制流 / 跨对象调用）
继续保留：它负责「手写方法体里有没有业务逻辑」，本轮门禁负责「有没有手写方法」。
两者互补，SHALL NOT 互相替代。

## 决策 2 · 渐进登记，避免门禁一次性炸掉 36 个类

44 个 `InBattlePojo` 实现类实测：36 个有手写方法、8 个（枚举/常量类）已合规。
按项目既有 `KNOWN_POJO_BUSINESS_METHODS` 的渐进治理范式，新建
`KNOWN_POJO_HANDWRITTEN_CLASSES`（按 FQN 字符串登记，避免 import 36 个类）：
- 未登记类若含手写方法 → `pojoClassesHoldNoHandwrittenMethods` FAIL。
- 已登记类跳过，作为**已知缺口**，后续批次每完成一个类的 Lombok 化 SHALL 同步销项。
- 新增第二条断言 `knownPojoHandwrittenClassesAreStillImpure`：登记项 SHALL 在目标类
  确有手写方法，防止类改完后忘记销项（stale 登记等于门禁失效）。

登记清单用 FQN 字符串而非 `Class<?>`，是因为 `layerClasses(InBattlePojo.class)` 返回的是
`Class<?>`，用 `clazz.getName()` 比对即可，无需把 36 个类 import 进测试文件。

## 决策 3 · 门禁正则要避开三个误报

`detectPojoBusinessMethodsByBody()` 复用的 `methodBodies()` 正则
`^\s*(public|protected|private)\s+...[\w...]+\s+(\w+)\s*\(` 会把
`public record Cell(int x, int y) {` 的 `Cell` 当方法名；且构造器因无返回类型本来就
不匹配该正则。本轮门禁单独写正则并加负向先行断言：

```java
^\s*(?:public|protected|private)\s+
  (?!record\b)(?!class\b)(?!interface\b)(?!enum\b)
  (?:static\s+)?(?:final\s+)?[\w<>,.?\[\]]+\s+(\w+)\s*\([^;]*\)\s*(?:throws ...)?\s*\{
```

- 排除 `record` / `class` / `interface` / `enum` 声明。
- 构造器无返回类型，正则要求「返回类型 + 方法名」两段，天然不匹配。
- 方法名等于类简名时再兜底过滤一次。
- **不排除** `equals` / `hashCode` / `toString`：这些也 SHALL 交给 Lombok
  （`@Data` / `@ToString`），手写即违规。8 个已合规的枚举/常量类没有这些方法，天然通过。

Python 侧用同一正则预演，得到 36 个需登记类、8 个已合规类，
与 `BattleLayerContractTest` 的扫描口径一致。

## 决策 4 · 试点选 `AStarPathResult`，零调用点改动

`scene-server/.../move/astar/AStarPathResult.java`：
- 3 个 `final` 字段 + 1 个构造器 + 3 个纯 getter + 1 个嵌套 `record Cell`。
- 无带逻辑方法、无时间源、无跨对象协作，是最干净的 Lombok 化样本。
- `@Getter` 生成 `isSuccess()`（boolean 走 `isXxx`）、`getPath()`、`getExpandedNodes()`，
  与手写签名**完全一致** → 9 + 8 + 0 个调用点零改动。
- 改造后源码只剩 `@Getter` + 字段 + 构造器 + `record Cell`，门禁判为零手写方法，
  从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 销项。

scene-server 已通过 root pom 继承 `org.projectlombok:lombok`（`Hero.java` 与
`gameobject/base/Position.java` 已有 Lombok 使用且编译通过），无需新增依赖。

## 决策 5 · 本轮不示范「逻辑方法迁出」，列为下一批

用户判据里的「写函数必须移走」针对的是 `setSummonTotalLife` / `getAttribute` /
`isValid()` 这类带逻辑的手写方法。它们迁到 service/dao 需要改调用点：
- `UserNetInfo.isValid()` 有 5 处调用点，分散在 `EnhancedBattleSessionManager`（2）、
  `BattleMessageOutbound`（1，processor 层）、`BattleService`（2）；
  processor 直接调 dao 会违反 controller → service → dao 单向依赖，需先定落点。
- `GameUnit.setSummonTotalLife` 等属大体量迁移。

按既定分批节奏，本轮只做「结构门禁 + 纯访问器 Lombok 化」这一块能闭环的事，
逻辑方法迁出登记为下一批，不在本轮半途开工。

## 边界（Non-Goals）

- 不删除其余 35 个类的手写方法、不引入 Lombok 到 GameUnit、不改 `battle-pojo-anemia` req1 文本。
- 不派 doc-syncer：纯 Java 结构改动，无 C++ 语义变更，按
  `移植文档沉淀规则.md` 第 4 节的工程化例外处理。
- 不动 CI 配置（checkstyle 硬门禁已在上一批落地）。

## 验收准则

- 定向 `BattleLayerContractTest` 全绿；新增 2 个门禁断言 + 1 个语义锁定测试。
- 真红验证：给 `AStarPathResult` 临时加一个手写方法 → 结构门禁 SHALL FAIL；
  恢复后全绿。
- 全量 `mvn test` 通过；`python scripts/ci/check_all.py` EXIT=0；
  `openspec validate --changes` 通过；归档后主 spec 与 delta 一致。
- 修改既有 Java 文件保持纯 CRLF。

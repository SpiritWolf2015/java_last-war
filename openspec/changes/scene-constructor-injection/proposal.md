## Why

归档 change `2026-11-24-wire-runtime-assembly` 的 `tasks.md` 登记「scene-server 100+ 处 `@Inject` 另开 change 补构造注入」，并把 `SceneProcessConfig.miniBattleObjNum` 一并列为缺口。开工前全库实测（2026-11-24）：

- `scene-server/src/main` 共 **105 处**真实 `@Inject` 注解（排除 Javadoc 内联 `{@code @Inject}` 后）。
- 其中 **35 处构造器 `@Inject`** 由编译期 Dagger 图 `DaggerBattleRootComponent` 管理的战斗级对象持有，属正常注入，SHALL 保持不变。
- 真正缺口是 **70 处字段 `@Inject` / 45 个类**：这些进程级对象由 5 个 `Scene*Configuration` 显式工厂 `new` 出来，字段 `@Inject` 没有任何注入来源，运行期触发相关业务即 NPE。
- `MessageHandlerScanner` 只从显式注册表取 handler 实例、不反射 `new`，因此工厂按带参构造改造后的运行期实例有效。
- `src/test` 有 214 处反射注入（`ReflectionTestUtils` / `setField` / `getDeclaredField`），依赖「无参构造 + 字段可变」，故必须保留无参构造与字段可变性，SHALL NOT 改成 `final` 字段 + 唯一带参构造。
- `ServerConfig.xml` 已有 `lastwar.battle.mini-battle-obj-num=112`，`ServerConfigXml.longConfig(...)` 可直接读取。

用户裁定（2026-11-24）大工程组五项全部实施、每项独立 change，本 change 为第 4 项。

## What Changes

- **45 个类去字段 `@Inject`**：移除 `javax.inject.Inject` import 与字段注解；每类保留 / 新增 `public Xxx()` 无参构造（兼容历史测试反射注入），新增 `public Xxx(依赖...)` 带参构造显式赋值非 final 字段；新构造器**不标** `@Inject`（这些对象由显式工厂构造、不进 Dagger 图）。
- **5 个 `Scene*Configuration` 工厂**（约 45 个方法）按依赖传参，SHALL NOT 再以无参 `new` 构造这 45 个类；仅 3 个无依赖 handler 保持无参工厂调用。
- **`SceneRuntimeBootstrap.start()`**：按拓扑顺序一次性构造进程级依赖，handlers 与 `ProcessGraphEntry` 复用同一实例；`miniBattleObjNum` 从 `ServerConfig.xml` 精确注入 `SceneProcessConfig`。
- **6 处 Javadoc**：把「决策 10 / 字段 `@Inject` 无注入来源 / 登记后续 change 补构造注入」缺口措辞订正为现状说明。
- **验收**：新增 `SceneConstructorInjectionTest`（S1/S2/S3）静态扫描源码 + 反射断言工厂产出持有真实依赖；可控门禁，不触网、不构建完整 Dagger 图。
- **不做**：35 处构造器 `@Inject` 保持不变；其余大工程项（all-in-one 真实链路）另开 change；push。

## Capabilities

### New Capabilities

- `scene-constructor-injection`：scene 进程级对象由显式工厂构造注入、配置值精确注入的可观察验收。

### Modified Capabilities

（无）

## Impact

- **架构原则**：触碰 A2（实例由显式工厂构造、配置构造期从 XML 读取、SHALL NOT 用容器反查）、A9（不触碰只读外部源码）、A10（新增构造器属结构变更，按停服更新处理；测试类一文件一主体、显式 for 循环、无 lambda / 方法引用 / 匿名类 / 嵌套类型）。A1 / A3 / A4 / A5 / A6 / A7 / A8 不触碰。
- **显式偏离**：保留 45 个类的无参构造与可变字段，是为了兼容 `src/test` 既有的反射注入（214 处），并非引入第二套装配入口；运行期唯一装配路径仍是 `SceneRuntimeBootstrap` 的带参构造。
- **代码**：改 45 个类 + 5 个配置类 + `SceneRuntimeBootstrap` + `SceneProcessConfig` + 6 处 Javadoc；新增 1 个测试；另含 openspec 产物 4 个 md。
- **C++ 语义**：无变更，纯 Java 工程化；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **门禁**：定向 `mvn -pl scene-server -Dtest=SceneConstructorInjectionTest test`、`python scripts/ci/check_all.py`、`openspec validate --changes/--specs`、`git diff --check`；真红验证。
- **提交**：单独本地 commit（不 push），change 保持活动直至五项全部收口。

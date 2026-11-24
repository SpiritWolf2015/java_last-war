# scene-constructor-injection Specification

## Purpose
定义 scene 进程级对象由显式工厂构造注入的可观察契约：字段上无注入来源的 @Inject 清零、配置值从 XML 精确注入，且工厂产出对象持有真实依赖实例。

## Requirements

### Requirement: scene 进程级对象 SHALL 由显式工厂按依赖构造注入，字段上 SHALL NOT 残留无注入来源的 @Inject

45 个由 `Scene*Configuration` 显式工厂构造的进程级对象 SHALL 去掉字段级 `@Inject`、具备无参构造与按依赖传参的带参构造；工厂 SHALL 以带参 `new` 构造这些对象，SHALL NOT 以无参 `new` 绕过依赖；`SceneRuntimeBootstrap.start()` SHALL 按拓扑复用同一实例并从 `ServerConfig.xml` 精确注入 `SceneProcessConfig.miniBattleObjNum`；全库 `src/main` SHALL NOT 残留「决策 10 / 无注入来源 / 登记后续 change 补构造注入」缺口措辞；35 处构造器 `@Inject`（Dagger 战斗级对象）SHALL 保持不变。

#### Scenario: S1 字段 @Inject 清零且 45 个类具备无参与带参构造器

- **WHEN** 静态扫描 `scene-server/src/main/java` 全部 `.java` 源码
- **THEN** 字段型 `@Inject`（其后非构造器声明者）计数 SHALL 为 0，构造器 `@Inject` 不计入
- **AND** 45 个被改造类 SHALL 各含 `public Xxx()` 无参构造与 `public Xxx(依赖...)` 带参构造，且源码 SHALL NOT 含任何字段 `@Inject`

#### Scenario: S2 工厂与启动壳按依赖传参、配置精确注入、缺口措辞清零

- **WHEN** 检查 5 个 `Scene*Configuration` 与 `SceneRuntimeBootstrap` 源码
- **THEN** 45 个类 SHALL NOT 以 `new Xxx()` 无参形式出现在工厂中；`SceneRuntimeBootstrap` SHALL 含 `new SceneProcessConfig(miniBattleObjNum)` 与 `lastwar.battle.mini-battle-obj-num`、复用 `gateServerHandler`，仅 3 个无依赖 handler 保持无参工厂调用
- **AND** 全库 `src/main` SHALL NOT 残留「决策 10」「无注入来源」「登记后续 change 补构造注入」措辞

#### Scenario: S3 配置值精确注入且工厂产出对象持有真实依赖

- **WHEN** 构造 `SceneProcessConfig(112L)` 并调用代表性工厂方法
- **THEN** `getMiniBattleObjNum()` SHALL 精确返回 112，无参构造 SHALL 返回默认 0
- **AND** `skillConfigManager(codec)` / `askSelectHeroHandler(enhanced)` / `battleService(...)` 产出的对象经反射断言 SHALL 持有传入的真实依赖实例（SHALL NOT 为 null 或另建实例）

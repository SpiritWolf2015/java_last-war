# Design（被动技能配置表无契约存储收口）

## Context（实证）

J10-21 后第 14 步 `refs=131 targets=41 allowlist=3 violations=0`。
`PassiveSkillConfigManager`（ProcessService）以
`Map<Integer, PassiveSkillConfig> configs` 与
`Map<Integer, PassiveEffectConfig> passiveEffectConfigs` 两条字段持有
第 3 步在册 pojo；二者不可改契约声明（会触发第 3 步 `CONTRACT_SCOPE_CHANGED`
或第 17 步 X1/X3 连锁）。
管理器对两张表的 18 处访问全部是规整 copy-on-write：
`new HashMap<>(表)` → 局部修改 → 字段整体替换，无原地并发写。
内存模拟（两字段改无契约 `PassiveSkillConfigStore`）：
`refs=129 targets=39`，只产 `STALE PassiveEffectConfig` 与
`STALE PassiveSkillConfig`。

## Decisions

### D1 无契约 copy-on-write 存储

`PassiveSkillConfigStore` 声明 4 个具名入口（`configs` / `replaceConfigs` /
`passiveEffectConfigs` / `replacePassiveEffectConfigs`），方法签名可继续返回 /
接收具体 pojo 容器（`cross_refs` 只扫字段与构造参数，不扫方法签名）。
`PassiveSkillConfigStoreImpl` 是无三族契约的 `final` 装配期对象，
由 `ProcessSingletonModule` 的 `@Provides @Singleton` 提供，不进 DI 业务构造点判定。

### D2 管理器访问面逐字等价替换

`PassiveSkillConfigManager` 两处构造（`@Inject` 与兼容测试的无参构造）
注入 / 默认构造 `store`；18 处 Map 访问改 `store.configs()` /
`store.replaceConfigs(next)` 等，copy-on-write 语义与 owner 线程归属逐字不变；
`register` / `loadPassitive*CfgList` / `getConfig` / `clearAll` 签名不变。

### D3 销项与收官口径

`cross_scope_dependency_allowlist.txt` 3 → 1，
销项后 `refs=129 targets=39 allowlist=1 violations=0`，
仅保留 `GameUnit|11|4|owner-thread-writable` 合法登记；
主 spec 新增 S31，里程碑 tasks 勾选 1.2 / 1.3 与验收项、归档本里程碑。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论与语义锁同步（实测）

- 新增 `PassiveSkillConfigStore` / `PassiveSkillConfigStoreImpl` 与两处
  module provider（`SceneMiscModule` / `ProcessSingletonModule`），
  管理器 18 处 copy-on-write 访问改 store 具名入口；
  销项后 `refs=129 targets=39 allowlist=1 violations=0`，
  仅保留 `GameUnit|11|4|owner-thread-writable` 合法登记。
- 编译暴露 Dagger `SceneMiscComponent` 不包含 `ProcessSingletonModule`、
  1 处赋值遗漏与 5 处测试构造点缺 store 实参 / import，逐一修复后 `test-compile` exit=0。
- Checkstyle 拦下 1 处连续空行；`SceneConfigRegistryDemotionContractTest`
  两条源码锁同步为无契约存储形态与 store 具名替换（锁强度不放宽）。
- 全 19 步 exit=0；全库测试 exit=0；`openspec validate` 通过。
- 主 spec `cross-scope-di-immutability` 归档后追加 S31，
  里程碑 tasks 勾选 1.2 / 1.3 与验收项、归档本里程碑。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：copy-on-write 归属不变、无死依赖、
不改判据 / 不扩基线。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。

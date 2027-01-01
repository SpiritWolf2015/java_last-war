# Proposal

## Why

里程碑 S-8 第八批：用户要求持续收口静态函数直到基线清零。按 S-2 已验证的
「零调用点类直接改实例方法」范式，一次收口 13 个零 / 仅测试调用点的四层类，
销 13 条基线（62 → 49，686 → 635 方法），为后续大扇入簇腾出验证节奏。

## What Changes

- 13 个类的 51 个 static 方法改实例方法（`static final` 常量与嵌套类型不动）：
  central-server 的 `MapLogicCfgManager` / `CsSkillCfgManager` /
  `SceneServerRegistry` / `UserStatusService`；scene-server 的
  `CommonWildMonsterConfigManager` / `HeroBirthConfigManager` /
  `MapBaseConfigManager` / `MapObjConfigManager` / `ShopConfigManager` /
  `SkillConfigManager` / `UserHeroConfigManager` / `SceneCfgSyncService` /
  `UserNetRegistry`。
- 这些类的 static 方法只在类内部互相调用或全库零调用，改实例方法后
  类内调用形式不变，无需给任何调用方加构造参数；唯一外部静态调用面是
  `MapLogicCfgManagerTest` 的 8 处 `MapLogicCfgManager.splitInt(...)`，
  改由测试字段 `configManager` 承载实例。
- 判据按 `check_static_layer_methods.py` 的 `STATIC_METHOD_RE` 口径，
  以门禁 `--report` 与 STALE 销项复核；SHALL NOT 追加新文件或抬高计数。

## Impact

- 第 19 步 `files=49 methods=635 allowlist=49 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-8：批量改造范式定型——先按 `main` / `test` 调用点统计分组，
  零调用点类用门禁同款正则整类去 `static`，编译 + STALE 销项验证，
  不触碰调用方构造签名，风险最低。
- 新增实证：`SkillConfigManager` 的 5 个用例经反射
  `Method.invoke(null, src)` 调静态私有 helper，去 `static` 后编译无错、
  运行期才报 NPE；收口 SHALL 同步把反射调用点改为传实例
  （`SKILL_CONFIG_MANAGER` / 新增 `MANAGER` 字段）。
- 剩余 49 类按「小簇注入 / 静态调用网 / 大扇入 dao / @BattleScope 共用工厂」
  四组继续逐批收口，SHALL NOT 一次性全量改写（S-2 实证会级联触发
  Dagger `IncompatiblyScopedBindings` / `MissingBinding`）。

# Proposal

## Why

用户复核提交历史时指出：`BattleValueFactoryDao` 等四层类里全是 `static` 静态方法，
而 4 层架构里的 controller / service / dao 属于作用域内实例，SHALL 由编译期 DI 图
构造并注入调用；写成静态函数等于再次跳过 DI，与里程碑
`milestone-process-tcpsession-single-track-di` 的单轨目标态冲突。

实证（2026-12-31，只减不增基线生成口径）：全库 **88 个四层类共 795 个 static 方法**，
分布 `InBattleDao` 15 类 / 220、`InBattleService` 26 类 / 228、
`ProcessDao` 38 类 / 313、`ProcessService` 9 类 / 34；
Controller 与 TcpSession 族零命中。这些静态入口是 C++ 移植过程中
「贫血化 / dao 具名入口 / 规则服务静态归一」留下的历史形态。

## What Changes

- 新增 `check_static_layer_methods.py` 与 `check_all.py` 第 19 步：
  按 `implements` 识别九类契约，检出 `static` 方法声明，
  以 `static_layer_methods_allowlist.txt` 只减不增基线逐批销项；
  `--self-test` 九组具名真红与 `StaticLayerMethodContractTest` 锁定形态。
- 六处执行点同步：`openspec/config.yaml`、`change-review.js` 的
  `no-static-layer-methods` 维度、四个 agent 检查表、
  `openspec/architecture-principles.md` 检查项、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 第 11 节。
- 按类分批把 `static` 方法改实例方法，调用方经 `@Inject` 构造器 / `@Provides`
  取得实例；每批实证 Dagger scope、第 14 步跨族引用与第 18 步单轨门禁后销项。
- 里程碑 `milestone-j10-cross-scope-closure` 按用户要求暂停处理，保持活动不改动。

## Capabilities

### Added Capabilities

- `no-static-layer-methods`：新增「四层类 SHALL NOT 声明 static 方法」
  Requirement 与 Scenario。

## Impact

- 门禁：`check_all.py` 18 → 19 步，18 处步骤标签与 11 个语义锁断言同步；
  第 19 步 `files=88 methods=795 allowlist=88 violations=0`。
- 代码：判据脚本、基线、语义锁、执行点文字；Java 生产代码按子批逐类改动。
- **BREAKING**：实例方法改造属 P1 / P6 结构变更，发布 SHALL 走停服更新，
  不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。


## 归档说明（2027-01-02）

S-0 与 S-1 ~ S-34 共 34 个子 change 完成，88 类 / 795 个 `static` 方法全部改为
实例方法 + 编译期 DI 注入；`static_layer_methods_allowlist.txt` 已清零删除，
第 19 步转为 `evaluate(hits)` 纯全量硬门禁（`VIOLATION STATIC_LAYER_METHODS`），
`StaticLayerMethodContractTest` 与 `--self-test` 九组具名真红锁定无基线形态。
主 spec `openspec/specs/no-static-layer-methods/spec.md` 已建立，六处执行点同步。

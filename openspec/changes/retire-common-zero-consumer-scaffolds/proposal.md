# Proposal

## Why

`openspec/changes/archive/2026-11-16-audit-common-share-dead-beans` 的 C 簇 FQN 复核登记了一个
待裁定点：`common.inventory.InventoryManager` / `common.quest.QuestManager` 是「被容器实例化、
零业务消费者、自成 bean 图」的类，形态与 A 簇子批二已删的 6 个实例化类同构，SHALL 另开
子批逐类裁定、SHALL NOT 凭零 import 直接判死代码。本 change 承接该裁定点：先做四维运行时
实证，再清理。

这两类是 Java 侧自造的通用背包 / 任务管理器脚手架（`@Component` + 内存 `ConcurrentHashMap`
+ 内部类 `Item` / `Quest`），与 central-server 侧的 `InventoryManager` / `QuestManager` 是完全
不同的 FQN、无导错包（C 簇已实证）。它们的专属业务方法全库零调用点、无 FQN import、无同包
依赖、无测试，仅在 `AllInOneImportConfiguration` 的 `@Import` 清单与 coverage 断言里被登记，
被 Spring 按类 `@Import` 以 FQN bean 名实例化后无任何业务消费者。C++ 全库无对应移植语义，
属 A6「不抄死代码」允许清理的自造脚手架。

## What Changes

- 四维全库 + 运行时实证：FQN import / 短名与同包引用 / 专属方法调用点 / 测试 / 反射与配置 /
  `@Import` 清单与 coverage 断言 / 启动日志实例化计数 / scene-server 独立部署扫描路径
- `git rm` 两个类文件
- `AllInOneImportConfiguration` 移除 2 个 `@Import` 项（66 → 64）
- `AllInOneImportCoverageTest` 的 `BATCH_1D1` 移除 2 项、`assertEquals(66, ...)` → 64、
  订正 `@DisplayName` 历史数字说明
- 全量回归 + 删类后新 jar 启动实证（共享装配链仍注册、无 BeanCreationException、
  被删两类日志零残留），单独本地 commit（不 push）

## Capabilities

### New Capabilities
- `common-scaffold-retirement`: 清理「被实例化但零业务消费者、自成 bean 图」的自造脚手架类时
  SHALL 满足的四维实证与装配清单连带约束

### Modified Capabilities
（无）

## Impact

- 删除 2 个 common 源文件；改 2 个 all-in-one 文件（1 个配置类 + 1 个测试门禁）
- 两条注册路径同时收敛：all-in-one 靠 `@Import` 清单、scene-server 独立部署靠
  `@ComponentScan` 扫 `common` 包；删类后两者都不再注册这两个 bean，SHALL NOT 改扫描配置
- 不涉及 C++ 语义移植（Java 自造脚手架），按 `.codebuddy/rules/移植文档沉淀规则.md` 第 1 节
  不触发 SceneServerAnalysis 回写
- 涉及架构约束：A2（进程级单例由图持有，本次删的是非图持有的 Spring 脚手架 bean）、
  A6（不抄死代码 / 死代码清理先实证）、A9（外部源码只读）
- 纯删除、无行为变更可验红，无语义锁测试，改由全量回归 + 启动实证承载（C 规则）

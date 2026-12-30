# Proposal

## Why

里程碑 B / M2-5 第十九个子批：第十八批的逐工厂子图形态可继续收口剩余 3 条
scene 装配边，使 assembly 分类清零。参数中仅 `BattleHeroTypeAssigner` 是无契约
且不匹配装配豁免的具体类，需按第十七批先例抽窄接口。

## What Changes

- 抽 `BattleHeroTypeAssignAccess` 窄接口，`BattleHeroTypeAssigner` 实现它，
  `BattleService` 改按窄接口依赖。
- 新建 3 个逐工厂 `@Component.Builder` + `@BindsInstance` 子图，
  三个被构造类补 `@Inject` 有参构造并订正类注释；
  两个配置类共 3 个工厂方法改 provision 转发，签名与调用链零改动。
- 单轨基线销 3 条（16 → 13），主 spec 新增 S34 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「剩余 scene 装配边 SHALL 逐工厂子图化，无契约参数 SHALL 抽窄接口」Requirement 与 S34 Scenario。

## Impact

- 代码：3 个新增 Java 组件 + 1 个新增窄接口 + 6 个生产类 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步 `points=354 compliant=292 exempt=62 violations=0`；
  第 18 步 hits 与 allowlist 同降 3 条；第 3 步 16 条 /
  第 13 步 8 条 / 第 14 步 / 第 15、16、17 步保持绿。
- **BREAKING**：新增构造器注解与图组件属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第十九个子批，销 3 条（16 → 13），assembly 分类清零；
  全 18 步 exit=0（hits=13 / allowlist=13）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

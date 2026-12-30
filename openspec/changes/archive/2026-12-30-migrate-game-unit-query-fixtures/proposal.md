# Proposal

## Why

里程碑 B / M2-5 第二十二个子批：第二十一批实证了 `GameUnitQueryService`
6 条静态兜底不能单独收口（622 处测试依赖无 session 兜底语义）。
本批按 design D3 结论先做**夹具先行迁移**，统一测试创建入口并预埋后置
bind，使下一子批可以安全地去掉 6 处手写 `new`。

## What Changes

- `QuerySupport` 新增 `unitQuery()` 夹具；92 个测试文件
  622 处 `new GameUnitQueryService()` 统一替换，79 个文件补 import。
- `GameUnitQueryService` 预埋 `bindAccessFallback(...)`，
  `BattleGraphInitializer` 构造期绑定图内回退服务；
  3 个静态方法与 6 条基线本批保持不变。
- 实证并回退 44 处静态形式调用点的简单改法（design D3），
  主 spec 新增 S37 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「单位能力域静态兜底 SHALL 经夹具先行迁移后收口」Requirement 与 S37 Scenario。

## Impact

- 代码：2 个生产类 + 93 个测试文件；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步无新增锚点、第 14 步跨族引用零变化；
  第 18 步 `hits=10 / allowlist=10` 保持绿（本批零销项）；
  第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步保持绿。
- **BREAKING**：新增方法属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第二十二个子批，夹具迁移铺路、基线仍 10 条；全 18 步 exit=0
  （hits=10 / allowlist=10）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

## Why

`battle-scoped-message-routing`（2026-11-06）用户拍板④登记「新建四个层次契约标记接口，接口当前为空、后续渐进填充」，
`design.md:18/85`、`proposal.md:9` 与 `.codebuddy/rules/BattleSession拆分开发规则.md`
§4.1、四个接口 Javadoc 都沿用「重构完成后补方法」的未来时表述。

但其后的架构演进已把「保持空标记」钉死为硬性现状：

- 主 spec `battle-layer-dao-service-declaration:47`（含专门 scenario `:54`）与
  `battle-layer-coverage-closure:37` 明写「四个层次契约接口 **SHALL 保持为空标记**」；
- `BattleLayerContractTest.java:519` `contractsAreEmptyMarkersWithoutGlobalLookup` 强制四接口零方法、零字段；
- 四个 change 的架构原则表（`message-routing:182`、`dao-service:137`、`coverage:305`、`pojo-anemia:708`）
  均把「空标记」判为 **ISP 满足 / 改善**；
- `architecture-reviewer.md:52` 已把「空标记接口当前不声明方法是否保持」列为评审检查项。

全库实测进一步表明「补方法」没有真实需求：唯一 `extends InBattle*` 的角色子接口
`BattleMessageHandler` 已自带 `handle(...)`，项目实际形成「空标记管层次归属 + 角色子接口管能力契约」模式；
各层共性方法（覆盖率 ≥50%）为 controller 25 类中 23 个 `handle`（已在子接口内），
**service 165 / dao 6 / pojo 44 类全部零共性方法**。强迫 218+ 类实现生造的公共方法会直接违反 ISP。

因此「渐进填充」候选应按 ISP **定稿关闭**，把叙述层（4 个接口 Javadoc + 规则 §4.1）对齐到约束层，
消除「注释说未来要补、主 spec 与测试说不许补」的自相矛盾。

## What Changes

- 修订 4 个 `InBattle*` 接口的 Javadoc：由「当前为标记接口、重构完成后补方法」改为
  「按 ISP 永久保持空标记，能力方法由角色子接口承载，渐进填充候选已定稿关闭」
- 修订 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.1 对应条目为同一口径
- **不改动**任何主 spec、契约测试、生产代码、方法签名、字段、线程模型、协议与数值
- **不回改**已归档 change 文档（`battle-scoped-message-routing` 等属历史快照）
- 新增 1 条 `battle-layer-marker-contract` capability，把「层次契约永久空标记」固化为可校验约束

## Capabilities

### New Capabilities

- `battle-layer-marker-contract`：四层层次契约接口的空标记约束——接口 SHALL 只标识层次归属、SHALL NOT 声明方法或字段，层间能力方法 SHALL 由角色子接口 / 能力域窄接口承载，SHALL NOT 以「渐进填充」为由上提

### Modified Capabilities

（无。既有主 spec 的「SHALL 保持为空标记」与 `battle-layer-contract:21`「接口为空时仍可声明」已描述现状，
本 change 只消除叙述层矛盾、不改 requirement 语义；按 `fix-battle-spec-purpose-sections` D1 先例，
零语义变更不建 `## MODIFIED Requirements` delta，现有主 spec 不动。）

## Impact

- **触及文件**：`scene-server/src/main/java/.../battle/layer/` 下 4 个接口 Javadoc、
  `.codebuddy/rules/BattleSession拆分开发规则.md` §4.1；新增 4 个 change artifacts；
  归档后生成 `openspec/specs/battle-layer-marker-contract/spec.md`
- **架构原则**：纯文档 / 注释修订，无生产代码改动。ISP（原则 5）为本次定稿的直接依据；
  A1-A9 均不涉及（A6 无 C++ 语义变更、不引入死代码；A9 未读改外部源码）。
- **执行点复核**：`openspec/config.yaml` design rules、`change-review.js`、`architecture-reviewer.md`
  三处经 grep 复核均无「补方法 / 渐进填充」措辞，**零改动**。
- **纯注释 / 文档修订，无 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  **不适用** `SceneServerAnalysis` 回写，归档 tasks 中注明。
- **行尾**：4 个 Java 接口与规则文件均纯 CRLF，Edit 精确替换保持；新建 change 文档纯 LF。
- **验证**：`BattleLayerContractTest` 定向、模块全量、全模块 `mvn test`；
  `mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
  `openspec validate --changes --specs`（均先 export JDK 21）
- **依赖**：无；单独本地 commit、不 push。

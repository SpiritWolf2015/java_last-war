## Context

前四批已验证这套清理模板：scene-server 约 6900 → 0、common 2387 → 0、gate-server 168 → 0、
login-server 536 → 0。四段式 commit 结构与 4 个 scripts/format-utils-*.py 脚本全部固化。
本批应用到 central-server（134 个源文件、2357 条违规）。

central-server 与前四批的差异：

1. **规模第二大**：134 个文件、2357 条违规，与 common 批次相当。
   违规构成中行尾空格（1312）与 import 顺序（735）占绝对多数，都在脚本覆盖范围内。
2. **首次集中遇到跨模块同名类**：本模块内有 BattleRoom（battle 与 battle.model 两份）、
   并与 common 共享 CacheManager / InventoryManager / QuestManager，与 scene-server 共享 BattleState。
   这些已由 change resolve-duplicate-class-names 登记为 C 类、明确不在本批处理；
   本批遇到时按既有口径规避（保留全限定名或折行），不顺手删除或重命名。
3. **含 JPA 实体与持久化代码**：jakarta.persistence.* 通配符 import 有 12 处，
   展开依赖脚本候选表——common 批次已把 PrePersist / PreUpdate / PostLoad 等生命周期注解补齐，
   本批可直接使用，预计不会重现 common 批次「候选不全导致编译失败」的迭代。
4. **无泛型参数命名争议**：本批 ClassTypeParameterName / MethodTypeParameterName 违规为 0。

存量基线（134 个源文件，2026-10-31 实测 2357 条）：行尾空格 1312、import 顺序 735、大括号位置 106、
超 120 字符 56、连续空行 53、LOGGER 命名 41、通配符 import 28、末尾换行 13、单句未加括号 8、
未使用 import 2、一行多语句 / switch default / 空白各 1。

## Goals / Non-Goals

**Goals:**

- central-server 全量收敛到规范基线：mvn -pl central-server spotless:check 通过、Checkstyle warning 为 0。
- 全程零语义变更：自身编译通过、全模块测试通过，git diff 不含逻辑改动。
- 遇到跨模块同名类时按既有口径规避，并把该约束固化进 spec（见 specs）。

**Non-Goals:**

- 不删除、不重命名任何同名类（BattleRoom / CacheManager / InventoryManager / QuestManager / BattleState）——
  由 resolve-duplicate-class-names 后续处理。
- 不改持久化、排行榜、匹配与房间管理逻辑，不改对外 API 与线格式。
- 不做类拆分、依赖注入改造、线程模型调整。
- 不在本批处理 central-server 以外的模块。
- 不为本批放宽任何既有规范。

## Decisions

**决策 1：沿用四段式 commit 结构与现有脚本，不做流程调整**

自动项 → 人工项 → 半自动项 → 收尾，四段各自独立 commit 并标注 format-only；
脚本以 central-server/src 为参数调用。前四批已证明可用，保持一致比临时优化更重要。

**决策 2：同名类只规避、不治理**

本批会遇到 BattleRoom 等跨模块同名类。按 duplicate-class-name-governance spec 的口径：
同名类不得用简单名 import，format-utils-shorten-fqn.py 遇冲突回退为折行。
本批**不在格式批次内顺手删除或重命名它们**——结构性改动需要独立的核查流程
（反射 / Spring 注解 / 组件扫描四维核查），混进格式 commit 会破坏「纯格式可单独 revert」的性质。

**决策 3：jakarta.persistence.* 展开依赖已补齐的候选表**

common 批次把 PrePersist / PreUpdate / PreRemove / PostPersist / PostUpdate / PostRemove / PostLoad
等生命周期注解补进了 format-utils-expand-star-imports.py 的候选表，本批直接受益。
若仍有遗漏，按既有做法以编译反馈补齐——不预先猜测。

**决策 4：proto 生成代码不纳入清理**

Spotless 的 includes 限定 src/main/java、src/test/java，
Checkstyle 已用 BeforeExecutionExclusionFileFilter 排除 generated-sources。本批不额外处理。

## Risks / Trade-offs

- **[格式化重排产生大 diff]** → 单独 commit 并标注 format-only；review 只看编译与测试结果。
- **[中文注释被折行破坏]** → formatter 已关闭 comment.format_*；本批同样做中文字符数守恒校验。
- **[误伤持久化 / 匹配逻辑]** → 本批只做排版；以全模块测试作为行为等价兜底；
  发现任何非排版类改动立即回退该 commit。
- **[logger 与非 Logger 变量同名]** → 沿用加固后的 format-utils-rename-logger.py：
  只处理含 static final Logger 声明的文件，遇到非 static 实例字段或同名形参整文件跳过。
- **[同名类触发类型歧义]** → 按决策 2 回退为折行，不强行生成 import。
- **[JPA 实体被 formatter 改动导致行为变化]** → formatter 只改排版，不动注解内容与字段顺序；
  以编译与既有持久化用例确认。

## Migration Plan

1. 记录基线（已做：2357 条，见 proposal 表格）。
2. 自动项：临时注释 root pom 的 ratchetFrom → mvn -pl central-server spotless:apply → 恢复 → 编译 → commit A。
3. 人工项：28 处通配符 import 展开 + 41 处 LOGGER 重命名 → 编译 → commit B。
4. 半自动项：mvn -pl central-server spotless:apply@format-full → 中文守恒校验 → 编译 → commit C。
5. 收尾：补大括号 / switch default / 一行多语句，处理剩余行宽 → commit D。
6. 验收：mvn -pl central-server spotless:check 通过、checkstyle warning 为 0、
   编译通过、全模块 mvn test 通过。
7. 回滚：任一纯格式 commit 可单独 git revert。

## Open Questions

无。本批不涉及新的规范决策；同名类治理的时机由 resolve-duplicate-class-names 决定，
与本批的先后顺序不影响本批执行。

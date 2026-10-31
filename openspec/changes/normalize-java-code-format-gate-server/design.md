## Context

前两批已验证这套清理模板：`scene-server` 约 6900 → 0（4 个 `format-only` commit，1012 测试全绿），
`common` 2387 → 0（4 个 `format-only` commit + 1 个泛型收敛 commit，全模块测试通过）。
本批把同一模板应用到 `gate-server`。

`gate-server` 与前两批的差异：

1. **规模小**：14 个源文件、168 条违规，约为 `common` 批次的 7%。因此本批不需要新的脚本能力，
   也不需要新的规范决策——前两批沉淀的 4 个 `scripts/format-utils-*.py` 直接够用。
   本批的价值在于**验证模板可复制**：同样的四段式在新模块上应当不假思索就能跑完。
2. **含路由中枢代码**：`gs/GateServerManager` 与 `battle/manager/UserNetRegistry` 决定
   `(namespace, msgId)` 的消息归属（A7：路由必须唯一归属，歧义报错不误投）。
   这类代码的大括号与空行改动必须零语义影响——本批只做排版，路由判定逻辑一行不动。
3. **通配符 import 指向本工程包**：`com.gzc.just.play.last.war.gateserver.handler.*`（2 处）。
   与 `common` 批次的 `io.netty.channel.*` / `jakarta.persistence.*` 不同，
   本工程包的类名可以由 `format-utils-expand-star-imports.py` 从源码目录直接读出，
   不存在候选表不全导致编译失败的风险。
4. **无泛型参数命名争议**：本批 `ClassTypeParameterName` / `MethodTypeParameterName` 违规为 0，
   不涉及 `common` 批次那类 `Repository<T, ID>` 决策。

存量基线（14 个源文件，2026-10-31 实测 168 条）：import 顺序 76、行尾空格 46、超 120 字符 21、
`LOGGER` 命名 9、连续空行 7、末尾换行 4、未使用 import 3、通配符 import 2。

## Goals / Non-Goals

**Goals:**

- `gate-server` 全量收敛到规范基线：`mvn -pl gate-server spotless:check` 通过、Checkstyle `warning` 为 0。
- 全程零语义变更：自身编译通过、**全模块测试**通过，`git diff` 不含逻辑改动。
- 验证四段式模板在小模块上的可复制性，为后续 5 个模块铺路。

**Non-Goals:**

- 不改消息路由规则、`GateServerManager` / `UserNetRegistry` 的判定逻辑、消息 ID 与线格式。
- 不做类拆分、依赖注入改造、线程模型调整。
- 不在本批处理 `gate-server` 以外的模块。
- **不为本批放宽任何既有规范**，也不新增规范口径。

## Decisions

**决策 1：完全沿用四段式 commit 结构，不做任何流程创新**

自动项（Spotless）→ 人工项（通配符 import + `LOGGER`）→ 半自动项（Eclipse formatter 重排）→ 收尾，
四段各自独立 commit 并标注 `format-only`。前两批已证明该结构可定点回滚、可分级 review。
本批规模小，不做分组合并——保持与前两批一致的结构，比"为小模块优化流程"更重要。

**决策 2：复用前两批沉淀的 4 个脚本，不新写一次性脚本**

`scripts/format-utils-expand-star-imports.py`、`format-utils-rename-logger.py`、
`format-utils-fix-braces.py`、`format-utils-shorten-fqn.py` 均接受模块 src 路径作为参数，
本批直接以 `gate-server/src` 调用。前两批踩过的坑（非 static Logger 实例字段、裸 `log` 引用、
同名类冲突）已在脚本或流程中固化，本批按同一顺序执行即可规避。

**决策 3：验收仍包含全模块测试**

虽然 `gate-server` 只被 `all-in-one` 聚合、不被其它业务模块编译依赖，
但它是客户端链路的入口，且 `all-in-one` 会在单进程内拉起它。
因此验收除 `gate-server` 自身编译外，仍跑一次全模块 `mvn test`，与前两批口径一致。

**决策 4：proto 生成代码不纳入清理**

Spotless 的 `<includes>` 限定 `src/main/java`、`src/test/java`，
Checkstyle 已用 `BeforeExecutionExclusionFileFilter` 排除 `generated-sources`。本批不额外处理。

## Risks / Trade-offs

- **[格式化重排产生 diff]** → 单独 commit 并标注 `format-only`；本批仅 14 个文件，diff 规模可控。
- **[中文注释被折行破坏]** → formatter 已关闭 `comment.format_*`；本批同样做中文字符数守恒校验。
- **[误伤路由代码语义]** → 本批只做排版；`GateServerManager` / `UserNetRegistry` 的路由判定由
  现有测试与全模块测试兜底；发现任何非排版类改动立即回退该 commit。
- **[`logger` 与非 Logger 变量同名]** → 沿用加固后的 `format-utils-rename-logger.py`：
  只处理含 `static final Logger` 声明的文件，遇到非 static 实例字段或同名形参整文件跳过。
- **[同名类冲突]** → `common` 批次在 `MessageHandlerScanner` / `MessageDeserializerRegistry`
  踩过（`annotation.MessageHandler` vs `message.MessageHandler`）。本批若用
  `format-utils-shorten-fqn.py` 后出现类型歧义，改用折行而非 import。

## Migration Plan

1. 记录基线（已做：168 条，见 proposal 表格）。
2. 自动项：临时注释 root pom 的 `ratchetFrom` → `mvn -pl gate-server spotless:apply` → 恢复 → 编译 → commit A。
3. 人工项：2 处通配符 import 展开 + 9 处 `LOGGER` 重命名 → 编译 → commit B。
4. 半自动项：`mvn -pl gate-server spotless:apply@format-full` → 中文守恒校验 → 编译 → commit C。
5. 收尾：处理剩余行宽（可折行则折，长字面量按例外保留）→ commit D。
6. 验收：`mvn -pl gate-server spotless:check` 通过、`mvn -pl gate-server checkstyle:check` warning 为 0、
   `mvn -pl gate-server` 编译通过、**全模块 `mvn test` 通过**。
7. 回滚：任一纯格式 commit 可单独 `git revert`。

## Open Questions

无。本批不涉及新的规范决策，流程与口径均沿用前两批。

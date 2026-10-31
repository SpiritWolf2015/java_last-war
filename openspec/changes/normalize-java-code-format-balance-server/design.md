## Context

前五批已验证这套清理模板：scene-server 约 6900 → 0、common 2387 → 0、gate-server 168 → 0、
login-server 536 → 0、central-server 2357 → 0。四段式 commit 结构与 4 个 scripts/format-utils-*.py
脚本全部固化。本批应用到 balance-server（10 个源文件、196 条违规）。

balance-server 与前五批的差异：

1. **规模最小**：10 个源文件、196 条违规，约为 central-server 的 1/12。
   违规构成集中在行尾空格（79）与 import 顺序（78），完全落在脚本覆盖范围内。
2. **含 Nacos 服务发现逻辑**：balance-server 的服务器列表数据源只有 Nacos，
   这是 CODEBUDDY.md 明确标注的强制架构（无静态 host/port 兜底）。
   本批只做排版，不动服务发现与列表下发的任何一行逻辑——
   改动后以全模块测试与既有用例确认行为等价。
3. **无泛型参数争议、无同名类冲突**：本批 ClassTypeParameterName / MethodTypeParameterName 违规为 0；
   模块内不存在需要规避的同名类（ServerStatusHandler 与 central-server 的同名类属跨模块 C 类，
   由 resolve-duplicate-class-names 后续处理，不在本批范围）。
4. **通配符 import 指向本工程包**：balanceserver.handler.*（1 处）可由脚本从源码目录读出真实类名。

存量基线（10 个源文件，2026-10-31 实测 196 条）：行尾空格 79、import 顺序 78、连续空行 19、
LOGGER 命名 8、末尾换行 6、超 120 字符 5、通配符 import 1。

## Goals / Non-Goals

**Goals:**

- balance-server 全量收敛到规范基线：mvn -pl balance-server spotless:check 通过、Checkstyle warning 为 0。
- 全程零语义变更：自身编译通过、全模块测试通过，git diff 不含逻辑改动。
- Nacos 服务发现与服务器列表下发逻辑保持行为等价。

**Non-Goals:**

- 不改服务器列表下发逻辑、Nacos 数据源与连接时序，不改对外 API 与线格式。
- 不做类拆分、依赖注入改造、线程模型调整。
- 不在本批处理 balance-server 以外的模块。
- 不为本批放宽任何既有规范，也不新增规范口径。

## Decisions

**决策 1：沿用四段式 commit 结构与现有脚本**

自动项 → 人工项 → 半自动项 → 收尾，四段各自独立 commit 并标注 format-only；
脚本以 balance-server/src 为参数调用。规模小不构成调整流程的理由——
保持与前五批一致，才能让「每批一个 module、四段 commit」这个约定继续可预测。

**决策 2：Nacos 相关文件只做排版，验收仍跑全模块测试**

balance-server 是客户端的第一跳，且 Nacos 是强制架构（无本地兜底）。
虽然纯排版改动理论上不改变行为，本批仍把全模块测试列为强制验收项，
确认服务发现与列表下发路径未受影响。

**决策 3：proto 生成代码不纳入清理**

Spotless 的 includes 限定 src/main/java、src/test/java，
Checkstyle 已用 BeforeExecutionExclusionFileFilter 排除 generated-sources。本批不额外处理。

## Risks / Trade-offs

- **[格式化重排产生 diff]** → 单独 commit 并标注 format-only；本批仅 10 个文件，diff 规模很小。
- **[中文注释被折行破坏]** → formatter 已关闭 comment.format_*；本批同样做中文字符数守恒校验。
- **[误伤 Nacos 服务发现逻辑]** → 本批只做排版；以全模块测试兜底；
  发现任何非排版类改动立即回退该 commit。
- **[logger 与非 Logger 变量同名]** → 沿用加固后的 format-utils-rename-logger.py：
  只处理含 static final Logger 声明的文件，遇到非 static 实例字段或同名形参整文件跳过。

## Migration Plan

1. 记录基线（已做：196 条，见 proposal 表格）。
2. 自动项：临时注释 root pom 的 ratchetFrom → mvn -pl balance-server spotless:apply → 恢复 → 编译 → commit A。
3. 人工项：1 处通配符 import 展开 + 8 处 LOGGER 重命名 → 编译 → commit B。
4. 半自动项：mvn -pl balance-server spotless:apply@format-full → 中文守恒校验 → 编译 → commit C。
5. 收尾：处理剩余行宽（可折行则折，长字面量按例外保留）→ commit D。
6. 验收：mvn -pl balance-server spotless:check 通过、checkstyle warning 为 0、
   编译通过、全模块 mvn test 通过。
7. 回滚：任一纯格式 commit 可单独 git revert。

## Open Questions

无。本批不涉及新的规范决策，流程与口径均沿用前五批。

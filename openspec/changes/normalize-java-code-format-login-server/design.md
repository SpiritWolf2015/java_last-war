## Context

前三批已验证这套清理模板：scene-server 约 6900 → 0、common 2387 → 0、gate-server 168 → 0，
四段式 commit 结构与 4 个 scripts/format-utils-*.py 脚本全部固化。本批应用到 login-server。

login-server 与前几批的差异：

1. **规模小且形态熟悉**：16 个源文件、536 条违规，违规构成与 gate-server 高度相似
   （行尾空格占比最大、import 顺序次之），完全落在现有脚本的覆盖范围内。
2. **含认证与令牌代码**：登录流程、令牌签发与校验（RedisGateTokenService / InMemoryGateTokenService、
   common.auth 包）。这类代码的大括号与空行改动必须零语义影响——本批只做排版，逻辑一行不动。
3. **通配符 import 指向本工程包**：loginserver.handler.*（2 处）可由脚本从源码目录读出真实类名，
   另有 java.util.*（1 处）走内置候选表。风险低于 common 批次的 netty / jakarta 包。
4. **无泛型参数与同名类争议**：本批不涉及 Repository<T, ID> 那类命名决策，
   format-utils-shorten-fqn.py 若遇同名类冲突会按 resolve-duplicate-class-names 建立的口径回退为折行。

存量基线（16 个源文件，2026-10-31 实测 536 条）：行尾空格 386、import 顺序 88、大括号位置 22、
LOGGER 命名 16、末尾换行 13、超 120 字符 6、通配符 import 3、空白 1、未使用 import 1。

## Goals / Non-Goals

**Goals:**

- login-server 全量收敛到规范基线：mvn -pl login-server spotless:check 通过、Checkstyle warning 为 0。
- 全程零语义变更：自身编译通过、全模块测试通过，git diff 不含逻辑改动。
- 认证与令牌相关代码保持行为等价（由全模块测试与既有认证用例兜底）。

**Non-Goals:**

- 不改登录流程、令牌生成与校验逻辑、对外 API 与线格式。
- 不做类拆分、依赖注入改造、线程模型调整。
- 不在本批处理 login-server 以外的模块。
- 不为本批放宽任何既有规范，也不新增规范口径。

## Decisions

**决策 1：完全沿用四段式 commit 结构与现有脚本**

自动项 → 人工项 → 半自动项 → 收尾，四段各自独立 commit 并标注 format-only；
脚本直接以 login-server/src 为参数调用。前三批已证明该结构与脚本组合可用，
本批不做任何流程调整——保持一致比「为小模块优化」更重要。

**决策 2：认证与令牌代码只做排版，改动后立即跑全模块测试**

login-server 承担登录与令牌职责，是安全相关路径。虽然纯排版改动理论上不会改变行为，
但本批仍把全模块测试列为强制验收项（而不是只跑 login-server 自己的测试——它没有独立测试类），
用既有认证相关用例确认行为等价。

**决策 3：proto 生成代码不纳入清理**

Spotless 的 includes 限定 src/main/java、src/test/java，
Checkstyle 已用 BeforeExecutionExclusionFileFilter 排除 generated-sources。本批不额外处理。

## Risks / Trade-offs

- **[格式化重排产生 diff]** → 单独 commit 并标注 format-only；本批仅 16 个文件，diff 规模可控。
- **[中文注释被折行破坏]** → formatter 已关闭 comment.format_*；本批同样做中文字符数守恒校验。
- **[误伤认证逻辑]** → 本批只做排版；以全模块测试作为行为等价的兜底；
  发现任何非排版类改动立即回退该 commit。
- **[logger 与非 Logger 变量同名]** → 沿用加固后的 format-utils-rename-logger.py：
  只处理含 static final Logger 声明的文件，遇到非 static 实例字段或同名形参整文件跳过。
- **[同名类冲突]** → 若 format-utils-shorten-fqn.py 触发类型歧义，按既有口径回退为折行，
  不强行生成 import。

## Migration Plan

1. 记录基线（已做：536 条，见 proposal 表格）。
2. 自动项：临时注释 root pom 的 ratchetFrom → mvn -pl login-server spotless:apply → 恢复 → 编译 → commit A。
3. 人工项：3 处通配符 import 展开 + 16 处 LOGGER 重命名 → 编译 → commit B。
4. 半自动项：mvn -pl login-server spotless:apply@format-full → 中文守恒校验 → 编译 → commit C。
5. 收尾：处理剩余行宽与空白（可折行则折，长字面量按例外保留）→ commit D。
6. 验收：mvn -pl login-server spotless:check 通过、checkstyle warning 为 0、
   编译通过、全模块 mvn test 通过。
7. 回滚：任一纯格式 commit 可单独 git revert。

## Open Questions

无。本批不涉及新的规范决策，流程与口径均沿用前三批。

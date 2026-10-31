## Context

前七批已验证这套清理模板（scene-server 约 6900 → 0、common 2387 → 0、gate-server 168 → 0、
login-server 536 → 0、central-server 2357 → 0、balance-server 196 → 0、robot-client 574 → 0）。
四段式 commit 结构与 4 个 scripts/format-utils-*.py 脚本全部固化。
本批是最后一批：all-in-one（10 个源文件、237 条违规）。

**开工前已澄清的前置疑问**（前七批 design 的 Open Questions）：

AllInOneApplication 用 @ComponentScan(basePackages = {...}) 覆盖 8 个包
（allinone / sceneserver / gateserver / loginserver / centralserver / balanceserver / common / robotclient），
并用 @Import 装配 5 个 NettyServer。实测确认它**不影响**本批范围：

1. Spotless 的 <includes> 是相对模块 basedir 的 src/main/java/**/*.java 与 src/test/java/**/*.java；
   临时禁用 ratchetFrom 后实测 mvn -pl all-in-one spotless:check 输出
   「keeping 10 files clean」，与 all-in-one/src/main/java 下的文件数完全一致。
2. all-in-one/pom.xml 没有 build-helper / add-source / sourceDirectory，
   不像 scene-server 那样把 ../common/target/generated-sources 挂成自己的源码根。
3. @ComponentScan 是运行时行为，扫描 classpath 上已编译的类，与源码目录无关。

因此本批不会重复处理其它模块的源码，批次边界清晰：只有 10 个文件。

all-in-one 的其它特点：

1. **只有 src/main，没有 src/test**：Spotless 的 includes 里 src/test/java 无匹配文件，不影响执行；
   Checkstyle 的 includeTestSourceDirectory 亦无实际作用。
2. **含单进程编排逻辑**：ServerDependencyGraph / ServerStateManager / ServerHealthChecker 负责
   五个服务的启动顺序与健康检查。本批只做排版，编排逻辑一行不动。
3. **违规构成简单**：行尾空格（169）与 import 顺序（37）占绝大多数，
   人工项只有 1 处通配符 import 与 6 处 LOGGER。

存量基线（10 个源文件，2026-10-31 实测 237 条）：行尾空格 169、import 顺序 37、连续空行 11、
末尾换行 7、LOGGER 命名 6、大括号位置 5、通配符 import 1、超 120 字符 1。

## Goals / Non-Goals

**Goals:**

- all-in-one 全量收敛到规范基线：mvn -pl all-in-one spotless:check 通过、Checkstyle warning 为 0。
- 全程零语义变更：编译通过、全模块测试通过，git diff 不含逻辑改动。
- 收口：规范文档的进度表更新为八个模块全部完成，说明此后只依赖增量门禁。

**Non-Goals:**

- 不改单进程编排、服务启动顺序、健康检查与 Netty 服务装配逻辑。
- 不做类拆分、依赖注入改造、线程模型调整。
- 不在本批处理 all-in-one 以外的模块（其它七个已完成）。
- 不为本批放宽任何既有规范，也不新增规范口径。

## Decisions

**决策 1：沿用四段式 commit 结构与现有脚本**

自动项 → 人工项 → 半自动项 → 收尾，各自独立 commit 并标注 format-only；
脚本以 all-in-one/src 为参数调用。若某段跑完后违规已归零（balance-server 批次出现过），
则该段不再硬凑 commit——以实际改动为准。

**决策 2：本模块无测试，验收用编译 + 全模块测试**

all-in-one 只有 src/main、无测试类，无法用「本模块测试通过」验收。
改为本模块编译通过 + 全模块 mvn test 通过，与 robot-client 批次同一口径。

**决策 3：收口动作并入本 change**

存量清理的最后一批顺带把规范文档的进度表更新为全部完成，并写明此后门禁的工作方式
（ratchetFrom=origin/main 只覆盖新改动）。这个动作留在本 change 内，
避免单独为文档开一个 change。

**决策 4：proto 生成代码不纳入清理**

Spotless 的 includes 限定 src/main/java、src/test/java，
Checkstyle 已用 BeforeExecutionExclusionFileFilter 排除 generated-sources。本批不额外处理。

## Risks / Trade-offs

- **[格式化重排产生 diff]** → 单独 commit 并标注 format-only；本批仅 10 个文件，diff 规模很小。
- **[中文注释被折行破坏]** → formatter 已关闭 comment.format_*；本批同样做中文字符数守恒校验。
- **[误伤单进程编排逻辑]** → 本批只做排版；以编译与全模块测试兜底；
  发现任何非排版类改动立即回退该 commit。
- **[logger 与非 Logger 变量同名]** → 沿用加固后的 format-utils-rename-logger.py：
  只处理含 static final Logger 声明的文件，遇到非 static 实例字段或同名形参整文件跳过。
- **[all-in-one 聚合全部模块，改动影响面看似很大]** → 已实测确认清理范围只有自身 10 个文件；
  编排逻辑不动，风险与单模块批次相同。

## Migration Plan

1. 记录基线（已做：237 条，见 proposal 表格）；前置疑问已澄清（ComponentScan 不影响范围）。
2. 自动项：临时注释 root pom 的 ratchetFrom → mvn -pl all-in-one spotless:apply → 恢复 → 编译 → commit A。
3. 人工项：1 处通配符 import 展开 + 6 处 LOGGER 重命名 → 编译 → commit B。
4. 半自动项：mvn -pl all-in-one spotless:apply@format-full → 中文守恒校验 → 编译 → commit C。
5. 收尾：处理剩余 1 条超长行 → commit D（若重排后已归零则跳过）。
6. 收口：更新规范文档进度表为全部完成。
7. 验收：mvn -pl all-in-one spotless:check 通过、checkstyle warning 为 0、
   编译通过、全模块 mvn test 通过。
8. 回滚：任一纯格式 commit 可单独 git revert。

## Open Questions

无。本批是最后一批，流程与口径均沿用前七批；此后不再有存量批次，
格式维护只依赖增量门禁（ratchetFrom=origin/main）。

## Context

前六批已验证这套清理模板：scene-server 约 6900 → 0、common 2387 → 0、gate-server 168 → 0、
login-server 536 → 0、central-server 2357 → 0、balance-server 196 → 0。
四段式 commit 结构与 4 个 scripts/format-utils-*.py 脚本全部固化。
本批应用到 robot-client（40 个源文件、574 条违规）。

robot-client 与前六批的差异：

1. **是压测客户端而非生产服务**：robot-client 用 NettyRobotClient 连 Gate，
   走完整链路的固定消息 ID 序列（LS 登录 40961 → BS 32770 → GS 8193 → 补全 8195 → 组队 8280 →
   匹配 8284 → SS 进战斗 16386 → 选英雄 16505/16506 → 加载完成 16520 → 移动 16409 / 技能 16395），
   并用虚拟线程池批量起机器人。改动风险在八个模块中最低，但链路本身不能动。
2. **本模块无独立测试类**：CODEBUDDY.md 记录 robot-client 测试数为 0。
   因此「本模块测试通过」这一验收项不适用，改为「编译通过 + 全模块 mvn test 通过」，
   由下游与 all-in-one 的聚合启动来兜底。
3. **违规构成为典型的客户端代码形态**：行尾空格（330）与 import 顺序（138）占绝大多数，
   另有 3 处重复 import（RedundantImport）——这是前几批没有出现过的新类型，
   但 Spotless 的 removeUnusedImports 与 importOrder 能一并处理。
4. **日志字段以 log 为主**：25 处 log vs 4 处 logger，与其他模块以 logger 为主不同，
   但对 format-utils-rename-logger.py 而言没有区别。

存量基线（40 个源文件，2026-10-31 实测 574 条）：行尾空格 330、import 顺序 138、超 120 字符 36、
LOGGER 命名 29、末尾换行 15、大括号位置 10、连续空行 7、重复 import 3、未使用 import 2、
单句未加括号 2、运算符空白 1、通配符 import 1。

## Goals / Non-Goals

**Goals:**

- robot-client 全量收敛到规范基线：mvn -pl robot-client spotless:check 通过、Checkstyle warning 为 0。
- 全程零语义变更：编译通过、全模块测试通过，git diff 不含逻辑改动。
- 机器人状态机与消息序列保持行为等价。

**Non-Goals:**

- 不改机器人状态机、消息序列、Netty 连接逻辑与虚拟线程池的创建方式
  （虚拟线程必须走 VirtualExecutors，本批不动该约束）。
- 不做类拆分、依赖注入改造、线程模型调整。
- 不在本批处理 robot-client 以外的模块。
- 不为本批放宽任何既有规范，也不新增规范口径。

## Decisions

**决策 1：沿用四段式 commit 结构与现有脚本**

自动项 → 人工项 → 半自动项 → 收尾，四段各自独立 commit 并标注 format-only；
脚本以 robot-client/src 为参数调用。若某一段跑完后违规已归零（balance-server 批次出现过），
则该段不再硬凑 commit——以实际改动为准。

**决策 2：本模块无测试，验收改用编译 + 全模块测试**

robot-client 没有独立测试类，无法用「本模块测试通过」验收。
改为：本模块编译通过 + 全模块 mvn test 通过（覆盖依赖它的 all-in-one 聚合启动路径）。
这与「被依赖模块的验收强度」口径一致：不因为自身没有测试就降低验收标准。

**决策 3：重复 import 交给 Spotless，不手工处理**

RedundantImport（3 处）指同一包的重复导入，Spotless 的 importOrder 与 removeUnusedImports
在重写 import 区时自然消除，不需要单独步骤。

**决策 4：proto 生成代码不纳入清理**

Spotless 的 includes 限定 src/main/java、src/test/java，
Checkstyle 已用 BeforeExecutionExclusionFileFilter 排除 generated-sources。本批不额外处理。

## Risks / Trade-offs

- **[格式化重排产生 diff]** → 单独 commit 并标注 format-only；本批 40 个文件，diff 规模中等。
- **[中文注释被折行破坏]** → formatter 已关闭 comment.format_*；本批同样做中文字符数守恒校验。
- **[误伤机器人状态机或消息序列]** → 本批只做排版；以编译与全模块测试兜底；
  发现任何非排版类改动立即回退该 commit。
- **[logger 与非 Logger 变量同名]** → 沿用加固后的 format-utils-rename-logger.py：
  只处理含 static final Logger 声明的文件，遇到非 static 实例字段或同名形参整文件跳过。
- **[io.netty.channel.* 展开候选不全]** → common 批次已把 EventLoopGroup、
  SimpleChannelInboundHandler 等补进脚本候选表；若仍有遗漏，按既有做法以编译反馈补齐。

## Migration Plan

1. 记录基线（已做：574 条，见 proposal 表格）。
2. 自动项：临时注释 root pom 的 ratchetFrom → mvn -pl robot-client spotless:apply → 恢复 → 编译 → commit A。
3. 人工项：1 处通配符 import 展开 + 29 处 LOGGER 重命名 → 编译 → commit B。
4. 半自动项：mvn -pl robot-client spotless:apply@format-full → 中文守恒校验 → 编译 → commit C。
5. 收尾：补单句大括号、处理剩余行宽（可折行则折，长字面量按例外保留）→ commit D。
6. 验收：mvn -pl robot-client spotless:check 通过、checkstyle warning 为 0、
   编译通过、全模块 mvn test 通过。
7. 回滚：任一纯格式 commit 可单独 git revert。

## Open Questions

无。本批不涉及新的规范决策，流程与口径均沿用前六批。

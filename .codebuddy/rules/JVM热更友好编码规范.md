# JVM 热更友好编码规范（长期执行）

> 说明：本文件位于项目 `.codebuddy/rules/`，**随项目 Git 分发**。
> 在任何机器上 `git pull` 后都会自动加载，用于保证 Java 代码可被 JVM 热更新（patch）安全地替换。
> 本规范消化自只读参考 `C:/gzc_work/root/openspec/agents/cr/热更代码审查规则.md`（P1~P7）
> 与 `agents/cr/审查规则.md` §590「Patch 友好编码规范」，并叠加本项目的「一文件一主体」要求。

## 1. 目标与适用范围

- **目标**：让所有 Java 源码在结构上都对 JVM 热更新友好——单个 `.java` 对应单个
  class 文件、不依赖编译器生成的隐藏合成方法与序号化内部类，且修改代码时不引入
  retransform 不允许的结构性变更。
- **适用范围**：`common / scene-server / gate-server / login-server / central-server /
  balance-server / robot-client / all-in-one` 中 `src/main/java` 下的全部 `.java`。
  `src/test/java` 暂豁免（测试代码不进线上 JVM，Mockito 等大量依赖 lambda），
  可用 `scripts/ci/check_hotswap_shape.py --include-test` 主动纳入。
- **不适用**：`target/`、`generated-sources/` 下由 protobuf 生成的 Java 文件（生成产物例外）。
- **与其它规则的分工**：本规则管**字节码结构**；注释/日志语言、编码、排版、
  四层契约分别由各自的规则文件管，冲突时以语义与架构规则优先。

## 2. 依据（Arthas retransform 的硬限制）

本项目按 `Instrumentation.retransformClasses` / Arthas `retransform` 的语义约束编码：
**只能替换已有方法的方法体、常量池与属性，不能增删方法、字段、接口，不能修改方法签名
与类继承结构**。违反后 patch 会抛 `UnsupportedOperationException`，或 patch 后运行时行为静默异常。

Java 编译器会为语法糖生成隐藏结构，源码层面看似微小的改动在字节码层面就是结构变更：

| 语法 | 编译器生成物 | 热更风险 |
|---|---|---|
| lambda / 方法引用 | `lambda$<方法名>$<序号>` 合成方法 | 增删或插入 lambda 导致方法表变化、序号漂移 |
| `switch` 语法（含 enum/int/String、箭头/冒号） | `Outer$1` + `$SwitchMap$`（enum）/ `tableswitch`·`lookupswitch`（int/String） | enum 分支的 `<clinit>` 只执行一次，patch 后新增 case 永远匹配不到；统一禁最彻底 |
| 匿名内部类 | `Outer$1`、`Outer$2`… 按出现顺序编号 | 增删/重排导致编号错位 |
| 嵌套类/枚举/接口 | `Outer$Inner` 类文件 | 与外层类绑定，改动牵连外层；且违反本规范 S1 |

**两层口径（照搬外部成熟实践，不做全套常态化）**：外部项目把 P1~P7 明确分成
「日常开发始终遵守的编码规范」与「仅现网 hotfix/patch 分支需关注」两层。本规范照此分层：
第一层是常态硬门禁（新写代码即合规），第二层只在 patch 发布前审查。

## 3. 规则（强制）

### 3.1 第一层：日常常态硬约束（新写代码即合规，CI 阻断）

**H1 · 一文件一主体**（本项目新增要求，优先级最高）
- 每个 `.java` 文件 SHALL **恰好声明一个顶层类型**（`class` / `interface` / `enum` /
  `record` / `@interface`）。`package-info.java` 等无类型声明的文件不受此条约束。
- 顶层类型内部 SHALL NOT 声明任何其它语法主体：成员内部类、静态嵌套类、局部类、
  内部枚举、内部接口、内部注解、**匿名内部类**一律禁止。
- 需要多个类型时 SHALL 拆成多个独立的 `.java` 源文件，每个文件一个主体。
- 匿名内部类无法原样搬进独立文件，SHALL 改写为具名的顶层类（单独文件）后引用。
- **框架契约例外（按 §3.3 误报补例外，精确且唯一）**：Dagger `@Component.Builder` /
  `@Subcomponent.Factory` 标注的嵌套 `Builder` / `Factory` 接口是编译期契约，Dagger 要求它们
  必须是所属 `@Component` / `@Subcomponent` 的嵌套类型，无法外移为顶层接口；它们由注解处理器
  生成实现、不是运行时 retransform 的业务类，不产生 `$SwitchMap$` / `lambda$N` 等热更敏感结构。
  启动壳依赖 `DaggerXxxRootComponent.builder()`，其上的 `@BindsInstance` 绑定（含
  `@Subcomponent.Factory` 的 `create(@BindsInstance BattleSeed seed)`）也只能声明在该嵌套接口里。
  CI 仅精确跳过「`@Component.Builder` / `@Subcomponent.Factory` 紧邻的嵌套接口」，其余嵌套类型
  一律仍按 H1 拦截；该例外已同步 `check_hotswap_shape.py`。

**H2 · 禁止 lambda 与方法引用**（外部 P2 / P3）
- SHALL NOT 出现 `->` lambda 表达式与方法引用 `Xxx::method` / `Xxx::new`
  （Java 14+ 的 `case X ->` 属于 switch 语法，不算 lambda，但见 H3）。
- 替代写法：具名顶层类（单独文件）、显式 `for` 循环、具名方法调用。
- 禁止 lambda 后，同一方法内不再存在多个 lambda，P3「序号漂移」自然消解。
- **精确判定例外（按 §3.3 误报补例外）**：箭头 switch 语法（`case X ->` 与
  `default ->`，含跨行的多常量 case 标签续行）编译后是 `tableswitch` / `lookupswitch`
  或普通 switch，不生成 `lambda$xxx$N` 合成方法，不属于 H2。CI 先收集每个 switch 块内
  「case / default 标签到其后第一个 `->`」的位置并跳过（覆盖同行 `case X ->`、
  `default ->` 与跨行续行），case 分支体内真正的 lambda 箭头仍按 H2 拦截；
  箭头 switch 本身由 H3 无条件拦截（见 H3）。该精确化已同步
  `check_hotswap_shape.py`。

**H3 · 禁止任何 `switch` 语法**（2026-11-28 整改，外部 P4 扩展）
- SHALL NOT 使用 `switch` 语句或 `switch` 表达式：不论 switch 的是 enum / int / String，
  不论 `case X:` 冒号语法还是 `case X ->` 箭头语法，不论是否带 `default`，一律禁止。
- 替代写法：`if-else` / `==` 等值比较 / 策略类（各自独立文件）；fall-through 合并为 `||`，
  `default` 落到末尾 `else`，箭头 switch 表达式先声明结果变量再逐分支赋值。
- 禁止匿名内部类后，P7「匿名类重排」自然消解；禁止全部 switch 后 `$SwitchMap$` 与
  `tableswitch`/`lookupswitch` 的结构变更风险一并消解。
- **不再做枚举类型推断（原「精确判定例外」已删除）**：旧判据用「case 标签全大写且全部命中
  本仓库枚举常量集合」识别 enum-switch，但 C++ 移植的驼峰枚举（`EBattleMatchType`）与带
  构造器/方法体的 enum 让集合残缺，实测全库 38 文件 / 59 switch 的 H3 报出 0 个。统一禁
  最简单彻底；`src/test` 不进线上 JVM 保持豁免，`--include-test` 会牵连 lambda 存量故不开。
- 存量由 `hotswap_shape_allowlist.txt` 临时登记且**只豁免 H3**（H1/H2 仍拦），逐批收口后
  `STALE` 销项到 0；`check_hotswap_shape.py --self-test` 七类真红锁定判据不被改空。

### 3.2 第二层：仅 patch/hotfix 发布前审查（日常停服更新不受限）

以下结构变更在日常开发中允许（跟随停服更新、重启 JVM），但**若本次发布要走热更 patch，
SHALL 全部阻断并改为停服更新或拆分发布**：

| 规则 | 内容 | 依据 |
|---|---|---|
| P1 | 新增/删除/重命名方法，新增/删除字段，修改方法签名或访问修饰符，新增重载 | retransform 禁止增删方法/字段 |
| P5 | 枚举值增删 | 新增字段 + `<clinit>` + `values()` 变更 |
| P6 | 修改 `extends` / `implements`、泛型参数导致桥接方法变化 | 类层次结构变更 |
| P3 | 同方法多个 lambda 的插入/删除/重排 | 第一层禁 lambda 后已不发生，保留作为审查项 |
| P7 | 匿名内部类增删或重排 | 第一层禁匿名类后已不发生，保留作为审查项 |

- **全新文件**（基线不存在）不受 P1~P7 约束：它是新类加载而非 retransform。
- 若变更同时含结构性变更与方法体修改，SHALL **拆分为两次发布**：结构性变更走停服更新，
  方法体修改走 patch。

### 3.3 判定口径与保守性

- CI 的静态形态检查与结构 diff 审查都是**保守检测**：基于词法清理后的源码形态，
  不是完整 Java 解析器。方法签名跨行折行、深层嵌套泛型等可能漏报。
- 因此 patch 发布前 SHALL 额外跑 `.codebuddy/agents/hotswap-reviewer.md` 做人工/agent 复核，
  **不得**把 CI 全绿当成可以无条件 patch 的证明。
- 误报处理：确认属于误报的形态 SHALL 在规则里补例外并同步 CI 脚本，SHALL NOT 直接放宽门禁。

## 4. Why

1. **热更失败是线上事故**：retransform 对结构变更零容忍，一旦 patch 失败或 `$SwitchMap$`
   未重跑，表现为 `UnsupportedOperationException` 或"新增分支永远不生效"这类静默错误，
   排查成本高。
2. **语法糖是隐藏的结构**：源码里加一个 lambda、一个匿名类、一个 enum case，
   字节码里就是新增合成方法/类文件，开发者不看字节码根本意识不到。
3. **一文件一主体把热更粒度降到最小**：单文件单主体意味着改一个类型只 retransform 一个
   class，不会牵连 `Outer$Inner` 系列；也让「哪些类能被 patch」一眼可判。
4. **两层口径是外部项目验证过的平衡**：把 P1/P5/P6 全套常态化会让"新增方法"这种日常
   操作都无法进行；只在 patch 前审查，既保住热更能力，又不牺牲日常开发效率。
5. **规范必须有强制执行点**：本仓库此前多次出现"文档写了但没人执行"。因此本规范强制
   配套 CI 脚本、subagent 评审与 openspec 产物注入（见第 6 节），而不是只留一份文档。

## 5. How to apply

- **新写代码**：直接按 H1/H2/H3 写——一个文件一个类型，不写 lambda、方法引用、
  匿名内部类与任何 `switch` 语法；需要回调/比较器/分支时，先建独立的具名顶层类文件
  或用 if-else / 等值比较。
- **修改已有代码**：只改方法体内部逻辑是热更安全的；一旦要加方法/字段/改 implements，
  确认本次发布方式；走 patch 则先按 3.2 拆分。
- **全量硬门禁**：`check_all.py` 第 5 步以 `--all` 扫描全部 `src/main/java`；
  不带 `--all` 时才按相对 `origin/main` 增量检查。新增代码即被拦住。
- **patch 发布**：设置 `HOTSWAP_PATCH_MODE=1` 跑 `check_all.py`（或单独跑
  `check_hotswap_structural_diff.py --patch-mode`），并派 `hotswap-reviewer` 复核。
- **临时基线（change enforce-no-switch-syntax）**：禁所有 switch 后，
  `scripts/ci/hotswap_shape_allowlist.txt` 临时登记 38 个存量文件让门禁保持绿；脚本
  **只豁免 H3**（H1/H2 仍拦），文件已无 switch 即报 `STALE` 强制销项，条目只减不增。
  本轮按模块分 4 批改成 if-else 并逐批销项，最终清空为 0、全库零 switch。
- **存量整理（两轮）**：2026-11-21 全量扫描曾实测 1007 条 H1/H2/H3 违规、集中 209 个文件，
  已分多批拆分改写清零（`src/test/java` 保持豁免），`check_all.py` 第 5 步切 `--all` 全量硬门禁。
  2026-11-28 复核实测 H3 判据漏报（全库 38 文件 / 59 switch 报出 0 个），改为禁所有 switch
  并临时登记基线，本轮分 4 批逐批销项到 0；每批编译 + 11 步门禁验证 + 本地提交。

## 6. 执行点（四处，全部随仓库分发）

| 执行点 | 位置 | 作用 |
|---|---|---|
| CI 静态形态门禁 | `scripts/ci/check_hotswap_shape.py`（`check_all.py` 第 5 步） | H1/H2/H3 硬阻断；禁所有 switch、`--all` 全量扫描 + `--self-test` 七类真红 |
| 临时基线 | `scripts/ci/hotswap_shape_allowlist.txt` | 禁 switch 后临时登记 38 文件，只豁免 H3 + STALE 销项，逐批收缩到 0 |
| CI 结构 diff 审查 | `scripts/ci/check_hotswap_structural_diff.py`（第 6 步） | 对比 `origin/main` 检出 P1/P5/P6；默认报告，`HOTSWAP_PATCH_MODE=1` 阻断 |
| CI 总入口 / 工作流 | `scripts/ci/check_all.py`（11 步）、`.github/workflows/ci.yml` | 本地与 GitHub Actions 跑同一套 |
| subagent 评审 | `.codebuddy/agents/hotswap-reviewer.md`、`.codebuddy/workflows/change-review.js` 的 `hotswap` 维度 | 只读复核：形态 + diff 基线对比 + patch 发布建议 |
| 实施/合规/架构 agent | `.codebuddy/agents/java-implementer.md`、`rule-compliance-reviewer.md`、`architecture-reviewer.md` | 写代码前与提交前的检查项 |
| 架构原则与产物注入 | `openspec/architecture-principles.md` A10 + 检查项 17/18、`openspec/config.yaml` 的 context 与 design/tasks rules | propose/apply 生成 design 与 tasks 时自动带入约束 |

## 7. 与现有文档关系

- `.codebuddy/rules/Java代码格式规范.md`：管排版与命名；本规则管字节码结构，
  两者同时适用于同一文件（例如拆分出的新文件仍须符合 import 分组与 120 行宽）。
- `.codebuddy/rules/BattleSession拆分开发规则.md`：管四层契约与职责边界；
  本规则要求"新类型拆到独立文件"时，落点仍按四层契约的目录规则判定。
- 本规则的存量整理已由 2026-11-21 专项 change 承载完成，形态门禁现为全量硬门禁。

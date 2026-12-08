---
name: scene-server-cpp-java-migration
description: (ss instance) Migrate C++ SceneServer combat logic to Java scene-server using SceneServerAnalysis docs (gap analysis, phased implementation, test backfill, doc sync). The ss navigation entry is docs/cppToJava/servers/scene/00-索引.md; the 82 source docs now live at servers/scene/ (physically migrated 2026-12-08, see MIGRATION.md). Other servers: see docs/cppToJava/servers/00-服务器知识库索引与写作约定.md and .codebuddy/rules/移植文档沉淀规则.md.
---

# Scene Server C++→Java Migration Skill

## Overview

将 `java_last-war/docs/cppToJava/servers/scene/` 作为场景服的迁移蓝图，按“先对照、后实现、再回归、最后文档同步”的固定节奏推进 C++ 场景服逻辑向 Java 场景服迁移。确保每轮改动均包含：语义对齐说明、最小可回归测试、对照文档更新。

**本技能是 `ss` 专用实例**：`servers/scene/` 只是场景服的迁移蓝图，不是全服唯一蓝图；82 篇事实来源已于 2026-12-08 物理归位到 `servers/scene/`，`ss` 的单一导航入口是 `docs/cppToJava/servers/scene/00-索引.md`，旧路径留 `MIGRATION.md` 提示页。其它服务器按 `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` 的 token→目录映射定位各自知识库，收尾规则见 `.codebuddy/rules/移植文档沉淀规则.md`。下面的 SOP 步骤（先对照 → 实现 → 回归 → 文档同步）对其它服同样适用，只是文档落点不同。

## When To Use

在以下场景触发此技能：

- 需要把 C++ `SceneServer` 某模块逻辑迁移到 Java `scene-server`。
- 需要继续推进 `SceneServerAnalysis` 文档中的未完成迁移项。
- 需要对“已迁移但边界未补齐”的模块做长尾语义补完。
- 需要把迁移进度以“代码 + 测试 + 文档”三位一体方式沉淀。

## Required Inputs

开始迁移前，先确认并收集：

- 目标模块与范围（例如：AI、技能、移动、视野）。
- 对应文档章节（`00`~`08`）。
- 当前 Java 承载点（类、函数、测试文件）。
- 验收口径（通过哪些测试、对齐哪些语义）。

## Migration Workflow (SOP)

### Step 1: 建立迁移上下文

1. 读取 `00-索引与术语对照.md`，确认术语与整体边界。
2. 读取目标模块章节（`01`~`07`），提取 C++ 关键调用链与状态语义。
3. 读取 `08-Java迁移代码对照表.md`，确认 Java 现状为“已对齐/部分对齐/未覆盖”。
4. 明确本轮只做一个可闭环的小步目标，避免跨模块扩散。

### Step 2: 生成差异清单

1. 按“入口、状态、时序、边界、配置、下行消息、异常收敛”六个维度比对 C++ 与 Java。
2. 给出差异优先级：
   - P0：会导致行为错误或回归失败。
   - P1：语义不完整但可运行。
   - P2：长尾一致性与工程化收口。
3. 选择“高收益、低风险”项先落地。

### Step 3: 在 Java 最小面实现语义

1. 优先改动现有承载点，不平移复制 C++ 结构。
2. 只实现文档明确描述的语义，不做超范围推断。
3. 对关键边界做“代码级兜底”（防配置漂移）。
4. 保持 battle 线程内串行语义，不引入跨线程副作用。

### Step 4: 补齐定向测试

1. 每个语义改动至少补 1 条定向回归测试。
2. 测试命名遵循“行为 + 条件 + 预期”格式。
3. 覆盖三类断言：
   - 状态机结果（state / guid / flag）。
   - 位置或数值结果（坐标/伤害/计时）。
   - 关键副作用（消息下行、目标清理、可见性变化）。

### Step 5: 运行回归并处理环境噪声

1. 优先运行模块定向测试（例如 `-Dtest=...`）。
2. 若命令行环境存在无输出超时，优先采用日志落盘或模块内直跑方式拿真实结果。
3. 将“壳层/超时问题”与“代码逻辑失败”分离判断。

### Step 6: 同步迁移文档

1. 更新 `06-C++AI系统.md` 或对应模块文档，记录本轮“已补齐”语义。
2. 更新 `08-Java迁移代码对照表.md` 的对齐状态与关键落点。
3. 更新 `00-索引与术语对照.md` 的“现状快照/下一步计划”，避免已完成项重复挂在缺口中。

### Step 7: 交付与下一轮计划

1. 输出本轮闭环：改了什么、验证了什么、还剩什么。
2. 下一轮仅承接同模块最相关的 1~2 个长尾点。
3. 保持“可编译、可测试、可追溯”的持续迁移节奏。

## Acceptance Checklist

每次迁移完成后，必须满足：

- 已明确引用 `servers/scene/` 对应章节。
- 代码改动与文档语义一一对应。
- 至少一条定向测试新增或补强，并可复现验证。
- `08-Java迁移代码对照表.md` 已更新对齐状态。
- 未引入新的明显 lint/编译错误。

## Guardrails

- 所有环境保持 Nacos 发现链路，不回退到静态配置启动。
- 不把“文档未定义行为”伪装为“已对齐语义”。
- 不在单轮中同时推进多个高风险模块。
- 不以“测试未执行”作为“迁移完成”依据。

## 适用范围与其它服务器

- 本技能描述的 “00~08 章节 / 08-Java迁移代码对照表.md” 是 `ss` 的文档编号；其它服按各自 `00-索引.md` 登记，SHALL NOT 套用 `08` 编号。
- 涉及 C++ 语义的改动一律按 `.codebuddy/rules/移植文档沉淀规则.md` 确定 server token 并落到对应知识库；跨多服改动分别落各自知识库。
- CI 与语言 / 编码 / 分层规则不属于本技能范围。

## References

加载详细操作细则：`references/migration-playbook.md`。

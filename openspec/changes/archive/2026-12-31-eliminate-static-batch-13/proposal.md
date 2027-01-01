# Proposal

## Why

里程碑 S-13 第十三批：收口 `MessageDeserializerRegistry`(8)，销 1 条基线
（40 → 39，614 → 606 方法）。该目标唯一外部静态调用面在
`MessageDeserializerFactory`（无契约族的 `ServiceLoader` provider），
无法经 `@Inject` 构造注入（会破坏 ServiceLoader 无参构造），
改用方法参数接收 registry 实例这一非四层调用方形态。

## What Changes

- `MessageDeserializerRegistry` 的 8 个 static 方法改实例方法，
  `static final` 注册表常量保留（J1 集合容器豁免）；类内互相调用
  由静态上下文改为实例上下文。
- `MessageDeserializerFactory` 的 3 个实例方法加
  `MessageDeserializerRegistry registry` 参数并改实例形式调用；
  这 3 个方法在 main / test 均零调用点，改签名不影响运行链路，
  且保持 ServiceLoader 要求的无参构造。
- 语义锁 `CommonStartupRegistryDemotionContractTest` 的 HashMap 与
  建表断言不受 static 去留影响，保持原形态。

## Impact

- 第 19 步 `files=39 methods=606 allowlist=39 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：方法签名变化属 P1 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-13：非四层调用方（ServiceLoader provider）的收口形态定型——
  SHALL NOT 为注入而破坏框架要求的无参构造，改由方法参数传递
  由图构造的 registry 实例；第 14 步按调用方契约族判定，无族调用方
  不产生跨族引用，第 18 步无新增构造边。
- 剩余 39 类多数仍需处理三类阻塞：基线 service 作为中间调用方、
  非只读跨族目标、main 里手写 new 三族实例，对应专门子批逐个论证。

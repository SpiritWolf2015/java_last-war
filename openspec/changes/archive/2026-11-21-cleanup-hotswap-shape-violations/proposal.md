# Cleanup Hotswap Shape Violations

## Why

`.codebuddy/rules/JVM热更友好编码规范.md` 的 H1/H2/H3 要求 Java 源码一文件一主体、
禁止 lambda / 方法引用 / 匿名内部类 / `switch(enum)`——这些语法糖会生成
`Outer$Inner` / `lambda$xxx$N` / `$SwitchMap$`，使 JVM retransform 失败或静默错乱。
规范落地时全库 `src/main/java` 实测 1007 条存量形态违规（209 个文件），靠
「增量 ratchet + `hotswap_shape_allowlist.txt` 豁免清单」过渡，保证新写代码即合规。

用户要求把存量 1007 条一次清完；按用户裁定，`src/test/java` 的 927 条保持规范默认
豁免、不纳入本轮；疑问一次性问完后连续执行、不再中途打断，可拆多个本地 commit。

## What Changes

- 按模块分批把 H1b 嵌套类型拆到同包顶层 `.java`、H1c 匿名类改具名顶层类、
  H2 lambda / 方法引用改具名类或显式循环、H3 真 `switch(enum)` 改 `if/else` 等值链。
- 拆分中处理同名冲突改名、继承作用域裸名引用、record 访问器、宿主私有成员
  `owner` 回调、全库 `Outer.Inner` 限定引用替换等编译期契约。
- 精确化门禁检测（H3 `int/String` 常量 switch、H2 箭头 switch 与跨行 case 标签续行误报），
  并补 Dagger `@Component.Builder` / `@Subcomponent.Factory` 框架契约例外。
- 豁免清单逐批销项 209 → 0；`check_all.py` 第 4 步由增量切为 `--all` 全量硬门禁；
  同步规则文档 §5/§6/§7、ci.yml、架构原则 A10 与门禁脚本文档的存量数字与描述。

## Impact

- 纯结构重构，零行为变更；每批 `mvn -pl scene-server -am clean test-compile` +
  `check_all.py` 8 步门禁通过，最终全量 `mvn clean test` 与全量硬门禁通过。
- 所有 `src/main/java` 现均受形态硬门禁，不再有存量豁免；`src/test/java` 按规范默认豁免。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节**不同步对应服务器知识库**。
- 无新增可观察行为，不写 delta spec。

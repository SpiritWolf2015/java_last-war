# Tasks: Convert Static Service Classes to Utils

## 1. 实施

- [x] 1.1 全库实测 41 个静态 Service 类、276 个 `public static` 方法、调用点规模与
      改名冲突（结论：零冲突，单个 `implements InBattleService`）。
- [x] 1.2 41 个类改名为 `XxxUtils`、去掉 `implements InBattleService` 与对应 import，
      方法体不动；文件同步重命名。
- [x] 1.3 全库 `src/main/java` + `src/test/java` 字节级替换类名 token
      （267 文件 / 3042 处，单词边界保持 `XxxServiceTest` 等类名）。
- [x] 1.4 `mvn -pl scene-server -am spotless:apply` 修正 import 排序。
- [x] 1.5 撤销 `BattleGoodsRuleUtils` 嵌套结果类静态工厂的误改，恢复 `static`。
- [x] 1.6 `hotswap_shape_allowlist.txt` 13 条改名路径替换为新路径（条目数 209 不变）。

## 2. 验证

- [x] 2.1 编译主代码与测试代码
  `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -pl scene-server -am clean test-compile`
  — 退出码 0；common 137 主源码 / 18 测试源码，scene-server 447 主源码 / 219 测试源码编译成功。
  必须用 `clean`：未清理的 `target/generated-sources/annotations` 旧 Dagger 生成代码会引用旧类名导致 8 处编译错误。
- [x] 2.2 契约测试 `mvn -pl scene-server -Dtest=BattleLayerContractTest test`
  — 退出码 0，Tests run: 40, Failures: 0, Errors: 0。
- [x] 2.3 形态门禁 `python scripts/ci/check_hotswap_shape.py`
  — 退出码 0，`scanned=182 allowlist=209 skipped=66 violations=0 stale=0`。
- [x] 2.4 scene-server 全量测试 `mvn -pl scene-server test`
  — 退出码 0，Tests run: 1148, Failures: 0, Errors: 0, Skipped: 0。
- [x] 2.5 全库全量 `mvn test` 与 `python scripts/ci/check_all.py` 在阶段 2 完成后统一执行，
      记录在 `remove-java-serializable` change 的验证任务中（两批改动位于同一提交序列，
      最终以同一棵树验证）。

## 3. 收尾

- [x] 3.1 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节注明不同步对应服务器知识库。
- [x] 3.2 无新增可观察行为，不写 delta spec。

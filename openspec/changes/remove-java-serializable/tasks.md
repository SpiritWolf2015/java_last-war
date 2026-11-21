# Tasks: Remove Java Serializable

## 1. 实施

- [x] 1.1 全库实测 `Serializable` 使用点：scene-server / robot-client 零
      `ObjectOutputStream` / `writeObject` / `readObject`；common 为 JPA 框架契约。
- [x] 1.2 7 个类字节级删除 `implements Serializable`、`import java.io.Serializable`、
      `serialVersionUID`，保持各文件行尾。
- [x] 1.3 确认 scene-server / robot-client 残留 `Serializable|serialVersionUID` 计数为 0。
- [x] 1.4 修复 25 个文件的连续空行与 `RangeEffect.java:296` 超长行。
- [x] 1.5 `check_battle_no_lock.py` 白名单路径 `DamageCalculator.java -> DamageUtils.java`
      与 `战斗内线程安全与零额外加锁规则.md` 对应条目同步。

## 2. 验证

- [x] 2.1 形态门禁 `python scripts/ci/check_hotswap_shape.py`
  — 退出码 0，`scanned=187 allowlist=209 skipped=68 violations=0 stale=0`。
- [x] 2.2 全库编译与测试
  `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && mvn clean test`
  — 退出码 0，Reactor Summary 全模块 SUCCESS，BUILD SUCCESS；
  scene-server 1148 例、central-server 172 例、balance-server 14 例、
  robot-client 18 例等均为 0 Failures / 0 Errors（日志中的 ERROR 行为测试内预期的
  降级与 SQLite 迁移告警，不影响断言）。
- [x] 2.3 完整 8 步门禁 `python scripts/ci/check_all.py`
  — 退出码 0，`===== ALL CHECKS PASSED =====`；
  编码 2360 文件 0 违规、语言 1072 文件 0 违规、战斗零锁 0 违规、
  形态门禁 0 违规 0 stale、结构 diff report 37 条 P1/P6（不阻断）、
  spotless / checkstyle / 契约测试全部通过。
- [x] 2.4 上述 2.2 / 2.3 同时作为 `convert-static-services-to-utils` change
      任务 2.5 的最终验证证据（两批改动位于同一提交序列、同一棵树）。

## 3. 收尾

- [x] 3.1 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节注明不同步对应服务器知识库。
- [x] 3.2 无新增可观察行为，不写 delta spec。

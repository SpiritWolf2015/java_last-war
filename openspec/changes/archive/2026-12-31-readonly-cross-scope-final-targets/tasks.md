# Tasks（里程碑 J10 / J10-1 第一子批）

- [x] 1.1 按 design Context 实证 11 个只差 `final` 目标的只读缺口、
  Mockito / 继承 / Dagger 兼容性与第 3、4、11、14、18 步门禁约束。
- [x] 1.2 11 个类声明补 `final`，第 14 步 `READONLY_TARGET_REGISTERED` 11 条如预期。
- [x] 1.3 销 11 条基线（45 → 34），`refs=159 / targets=55` 零变化；
  主 spec 新增 S14 Requirement 与 Scenario，里程碑 tasks 1.1 勾选。
- [x] 1.4 全 18 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后归档并本地 commit（未 push）。

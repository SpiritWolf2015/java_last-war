# Tasks: Cleanup Hotswap Shape Violations

## 1. 基础设施与门禁精确化

- [x] 1.1 建 JVM 热更 rule / CI 门禁 / subagent 评审 / openspec 注入（前序 change 已完成）。
- [x] 1.2 加 `hotswap_shape_allowlist.txt` 存量豁免清单 + STALE 销项，解决整改触碰存量违规文件
      与增量 ratchet 门禁的冲突。
- [x] 1.3 H3 精确化（`int/String` 常量 switch 不生成 `$SwitchMap$`）、H2 箭头 switch
      `case X ->` / `default ->` 与跨行多常量 case 标签续行精确化，并同步规则文档与 CI 脚本。
- [x] 1.4 Dagger `@Component.Builder` 框架契约例外；收尾批追加 `@Subcomponent.Factory`
      例外（同步 `check_hotswap_shape.py` 与规则文档）。

## 2. 全库存量清理（src/main/java）

- [x] 2.1 balance / gate / login / all-in-one / robot-client 小模块 H1b / H2 / H3 清零。
- [x] 2.2 central-server / common（G1 / C1 / C2-A~D / D2-A~C 等批次）清零。
- [x] 2.3 scene-server S1~S4：enum-switch、嵌套类型、Runnable / Command / Bridge 组。
- [x] 2.4 scene-server S5~S7：机械 H2、大 lambda「宿主 runXxx + 具名回调类」范式、
      零引用 H1b 拆分、config 嵌套 record。
- [x] 2.5 scene-server S8~S10：BattleSession 重入 lambda、config 形态违规、机械 computeIfAbsent。
- [x] 2.6 scene-server S11：13 个嵌套类型拆顶层 + Result 继承作用域引用修复（119 → 106）。
- [x] 2.7 scene-server S12：config 27 个嵌套类型拆顶层 + 3 个改名 + FP_INDEX 常量放宽（106 → 79）。
- [x] 2.8 scene-server S13：SkillEffectFactory 6 个匿名 SkillEffect 拆顶层、
      `switch(enum)` 改 `if/else`（79 → 58，H3 全清）。
- [x] 2.9 scene-server S14-A：20 个 H1b 嵌套类型拆顶层（58 → 38）。
- [x] 2.10 scene-server S14-B1a：26 条 H2 + 1 条 H1c 改具名类 / 显式循环（38 → 11）。
- [x] 2.11 scene-server S14-C：SightSystem 3 个匿名 Source/Sink + 5 条 H2、
      UnitBroadcastListener、BattleNpc、BattleComponent 例外（11 → 0）。

## 3. 验证

- [x] 3.1 每批 `mvn -q -pl scene-server -am clean test-compile` 通过；每批
      `python scripts/ci/check_all.py` 8 步 `ALL CHECKS PASSED`（结构 diff 默认 report 不阻断）。
- [x] 3.2 全量真实度量 `python _hotswap_verify.py ''` — `violations=0`（H1b / H1c / H2 / H3 全清）；
      豁免清单销项至 0 条。
- [x] 3.3 全量硬门禁 `python scripts/ci/check_hotswap_shape.py --all` —
      `mode=all scanned=1182 allowlist=0 skipped=0 violations=0 stale=0`，退出码 0。
- [x] 3.4 切 `--all` 后的 `python scripts/ci/check_all.py` 8 步 `ALL CHECKS PASSED`。
- [x] 3.5 全库 `mvn clean test` — BUILD SUCCESS，10 模块全绿；7 个含测试模块汇总
      `Tests run: 1477, Failures: 0, Errors: 0, Skipped: 0`。

## 4. 门禁切换与收尾

- [x] 4.1 `check_all.py` 第 4 步加 `--all` 切全量硬门禁，注释同步说明存量清零。
- [x] 4.2 同步 `JVM热更友好编码规范.md` §5/§6/§7、`.github/workflows/ci.yml`、
      `openspec/architecture-principles.md` A10、`check_hotswap_shape.py` docstring/help、
      `hotswap_common.py` 注释、`hotswap_shape_allowlist.txt` 文件头（空清单备追溯）。
- [x] 4.3 `src/test/java` 保持规范默认豁免；本轮仅在主源码拆分改动其引用时为保编译同步修改测试。
- [x] 4.4 无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节注明**不同步对应服务器知识库**；
      无新增可观察行为，不写 delta spec。
- [x] 4.5 清理临时 `_hotswap_*.py` 脚本与上下文文本；多批本地 commit，均不 push。

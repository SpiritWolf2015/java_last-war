# Design: Cleanup Hotswap Shape Violations

## 1. 范围与决策

- 范围：`src/main/java` 全量 1007 条 / 209 文件；`src/test/java` 927 条按规范默认豁免，
  仅在主源码拆分改动其引用时为保编译同步修改测试。
- 用户裁定：一次清完、疑问一次性问完后连续执行、不再中途打断；可拆多个本地 commit。
- 门禁冲突：整改会触碰大量存量违规文件 → 先加 `hotswap_shape_allowlist.txt` 存量豁免
  清单 + `STALE` 销项，逐批把文件清到零违规再销项。
- H3 判定采用「精确化检测」而非把 `int/String` 常量 switch 全量改写成 if/else；
  H2 箭头 switch 按 §3.3「误报补例外」精确化，不按 lambda 处理。

## 2. 四类违规改写范式

| 规则 | 形态 | 改写 |
|---|---|---|
| H1b | 嵌套 class / enum / interface / record | 拆成同包顶层 `.java`；`Outer.Inner` 限定引用经 `replace_refs` 改裸名并按需补 import |
| H1c | 匿名内部类 | 拆成具名顶层类，持有 `owner` + 捕获参数，回调宿主包级 `runXxx` 方法 |
| H2 | lambda / 方法引用 / Comparator 链 / computeIfAbsent | 具名 `Runnable` / `Consumer<BattleSession>` / `LongFunction` / `LongSupplier` / `Comparator` / `BattleCommand` 顶层类；`compute` / `removeIf` / stream 改显式循环 |
| H3 | 真 `switch(enum)` | 改 `if/else` 等值链；箭头 switch 表达式改 `if` / `return` 链 |

大 lambda 块统一范式：lambda 体提为宿主包级 `runXxx` 方法，具名回调类只持有
`owner + 捕获参数` 并回调宿主，保证 lambda 体仍可访问宿主私有字段/方法，改动最小。

## 3. 关键坑与处理

- **同名顶层类冲突**：`AttributeUtils.AttributeModifier` → `AttributeModifierSpec`、
  `EffectConfig.AttributeModifier` → `EffectAttributeModifier`、
  `EffectConfig.DamageType` → `EffectDamageType`、`EffectConfig.AttributeType` →
  `EffectAttributeType`；宿主裸名引用与块内 4 个构造器名同步改名。
- **继承 / 宿主作用域裸名引用**：`ai/robot` 行为树节点靠 `extends BehaviorNodeUtils`
  用裸名 `Result`，拆接口后补 58 个 main 文件的 import；`ConditionNode.Result` /
  `ActionNode.Result` 改裸名并补 6 个 test 的 import。接口内嵌套类型被实现类裸名
  引用时，拆顶层后实现类必须补 import。
- **嵌套类互访 private 成员**：`CircleDynamicBlockProvider` 改用 `CircleObstacle` 的
  `x() / z() / radius()` 访问器；`UnitConfig` 改 `UnitConfigManager.FP_INDEX_*` 限定
  （5 个 `private static final` 常量放宽为包级）。
- **非 static 内部类 / 宿主字段依赖**：`UnitBroadcastListener`（256 行）拆顶层，宿主
  12 个字段/常量放宽为包级、经 `owner.xxx` 回调；`SightSystem` 3 个匿名
  `WatcherSource` / `ObjectSource` / `EventSink` 同理，宿主 15 个字段/方法放宽，
  `SightSystem.this.xxx` 先改 `owner.xxx` 再统一补前缀。
- **Dagger 框架契约**：`@Component.Builder` / `@Subcomponent.Factory` 必须是所属组件的
  嵌套类型，属编译期契约；CI 精确跳过「注解紧邻的嵌套接口」，其余嵌套类型仍拦 H1。
- **门禁精确化**：`$SwitchMap$` 只由 `switch(enum)` 生成，`int/String` 常量 switch 编译为
  `tableswitch/lookupswitch`（H3 只报全部大写 case 命中枚举常量集合的块）；箭头 switch
  `case X ->` / `default ->` 与跨行多常量 case 标签续行的 `->` 不生成 `lambda$N`
  （H2 按「case/default 标签到其后第一个 `->`」的位置集合跳过）。
- **行尾 / 格式**：新 `.java` 统一写 CRLF；`spotless:apply` 清未用 import 后二次压缩
  连续空行（checkstyle `RegexpMultiline`）；类级 Javadoc 置于 `@FunctionalInterface`
  等注解之前。Maven 输出的 GBK 文本不落仓库根 `.txt`，避免 encoding 门禁误报。
- **结构 diff**：默认 report 模式，日常停服更新允许 P1/P5/P6；`HOTSWAP_PATCH_MODE=1`
  才阻断，本轮批次均按此口径不阻断。

## 4. 批次与验证

按模块分批：balance / gate / login / all-in-one / robot-client → central-server /
common（G1 / C1 / C2 / D2）→ scene-server（S1 ~ S14-C）。每批固定流程：

```
python _hotswap_scene_sXX.py            # 改写脚本
mvn -q spotless:apply
python _hotswap_fixblank_all.py         # 二次压缩空行
mvn -q -pl scene-server -am clean test-compile
python _hotswap_verify.py ''           # 全量真实度量（忽略 allowlist）
python _hotswap_sell_stale.py          # 销项
python scripts/ci/check_all.py         # 8 步门禁
git add -A ... && git commit           # 本地提交，不 push
```

`check_all.py` 是增量门禁、`_hotswap_verify.py` 是全量真实度量，二者不可互相替代；
基线缺失时增量门禁绿不代表全量清零。`origin/main` 基线以工具实测为准。

## 5. 收尾

- 全量真实违规 1007 → 0（H3 全清、H1c 全清、H1b 全拆、H2 全改），豁免清单 209 → 0。
- `check_all.py` 第 4 步加 `--all` 切全量硬门禁；`check_hotswap_shape.py --all` 实测
  `scanned=1182 allowlist=0 skipped=0 violations=0 stale=0`。
- 同步规则文档 §5/§6/§7、`.github/workflows/ci.yml`、`openspec/architecture-principles.md`
  A10、`check_hotswap_shape.py` docstring/help、`hotswap_common.py` 注释、allowlist 文件头。
- `src/test/java` 保持默认豁免；全库 `mvn clean test` 与 `check_all.py` 8 步全绿。
- 无 C++ 语义变更，不写 delta spec、不同步服务器知识库；本地提交不 push。

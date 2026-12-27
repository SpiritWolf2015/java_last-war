# Tasks（里程碑纲要）

本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档；每个子 change 归档后勾选对应项。

## 0. 实施前实证复核

- [x] 0.1 实测三族 363 个实现类、X1 28 处 / 17 文件、X2 152 处 / 38 文件、
  X3 841 处 / 22 文件，确认 6 道既有判据全部按族内或字段判定，记录到 design.md Context。
- [x] 0.2 复核 `scope_of()` / 契约作用域基线 / 第 14 步 refs=155，
  裁定 SHALL NOT 靠改契约声明或移包绕过。

## 1. 子 change 清单

- [x] 1.1 M1-1 `enforce-cross-family-pojo-access`：X1/X2/X3 判据 + 只减不增基线 +
  `check_all.py` 第 17 步 + `CrossFamilyPojoAccessContractTest` + 六处执行点注入。
- [x] 1.2 M1-2 `close-dao-pojo-return`：X1 17 文件 28 处收口为具名入口 / 不可变快照。
- [x] 1.3 M1-3 `close-upper-layer-pojo-write`：X2 38 文件 152 处收口到 dao 具名入口。
- [x] 1.3b M1-3b `close-upper-layer-pojo-field`：X2 类级字段判据按 FQN 解析并豁免 enum，
  按 A9 删除 3 个零生产引用行为类，存量 19 处降至 7 处。
- [x] 1.3c M1-3c `close-battle-scope-state-field`：X2 最后 7 处 @BattleScope 图注入运行态，
  收口到 dao 具名入口（需先论证图入参形态）。
- [x] 1.4 M1-4 `close-cross-family-pojo-batch-a`：X3 前 3 个大文件。
- [ ] 1.5 M1-5 `close-cross-family-pojo-batch-b`：X3 后 4 个大文件。
- [ ] 1.6 M1-6 `close-cross-family-pojo-batch-c`：X3 其余 15 文件。
- [ ] 1.7 M1-7 `finalize-cross-family-pojo-access`：基线清零、删除基线、
  转纯全量硬门禁、同步 `cross-family-pojo-ownership` 主 spec、归档本里程碑。

## 2. 验收判据

- [ ] 2.1 全库 X1/X2/X3 违规数为 0，第 17 步为纯全量硬门禁（`mode=full`、
  无基线文件、无基线读取、无销项分支）。
- [ ] 2.2 `check_all.py` 全 17 步 exit=0、`./mvnw -q test` 全库通过、
  `openspec validate --strict` 与 `openspec validate --specs` 通过。
- [ ] 2.3 5 个 `.proto` 与只读外部源码零改动；第 3 步 16 条 / 第 4 步 283 点 /
  第 13 步 8 条 calls=10 / 第 14 步 refs=155 / 第 15、16 步 mode=full 不变。
- [ ] 2.4 本里程碑 change 目录移至 `openspec/changes/archive/` 并本地提交（未 push）。

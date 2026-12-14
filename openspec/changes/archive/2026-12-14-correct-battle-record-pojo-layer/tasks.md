# Tasks

> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`（默认 JDK 11 无法编译本工程）。

## 1. 全库实测与方案裁定

- [x] 1.1 实测 `BattleRecord.java` 形态（注解 / 字段 / 6 个手写方法）与 C++
  `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:49` 的
  `SBattleResult`（10 个 `UINT32` 纯结构体、零方法）；确认 `battle/model/` 属 pojo 落点。
- [x] 1.2 实证错标来源：归档 `2026-11-08-complete-battle-layer-coverage/design.md:590`
  「建议归 service 免扩清单」；确认 `KNOWN_POJO_HANDWRITTEN_CLASSES` 已清成 `Set.of()`。
- [x] 1.3 `grep -rn BattleRecord` + 全库 `addWinnerPlayer` 等 6 个方法名 + `git status --short`，
  确认类与 6 个方法均零调用点、零使用点；核门禁基线：
  `check_layer_hygiene.py` 全量 `scanned=1307 violations=0`、
  `scope_of()` 对 `battle/model` 判 battle、无 DI 构造点。
- [x] 1.4 用户裁定 6 个方法的去向为「直接删除（推荐）」，不新建零调用 service。

## 2. 代码改动

- [x] 2.1 `BattleRecord.java`：`import ...layer.InBattleService` → `InBattlePojo`，
  `implements InBattleService` → `implements InBattlePojo`。
- [x] 2.2 删除 `addWinnerPlayer` / `addLoserPlayer` / `addKill` / `addDeath` /
  `addDamage` / `addHealing` 6 个方法，源码只留字段、构造器与 Lombok 注解。
- [x] 2.3 复核纯 CRLF 行尾（`CR == LF == 80`）、UTF-8 无 BOM、末尾单换行、
  `git diff --check` CLEAN；`git diff --stat` 为 1 文件 2 增 50 删。

## 3. 语义锁定测试

- [x] 3.1 `BattleLayerContractTest` 补 `battleRecordShallBeCleanPojoAndUnregistered`：
  断言该类被 `layerClasses(InBattlePojo.class)` 扫到、不在
  `KNOWN_POJO_HANDWRITTEN_CLASSES`、不再 `isAssignableFrom(InBattleService)`、
  `handwrittenMethodNames(pojo)` 为空。
- [x] 3.2 不改任何判据代码、`KNOWN_*` 清单或 CI 基线文件；测试文件保持纯 CRLF。

## 4. 回归与收尾

- [x] 4.1 `./mvnw.cmd -q -pl scene-server -Dtest=BattleLayerContractTest test` → exit 0。
- [x] 4.2 `python scripts/ci/check_all.py` 12 步 → `ALL CHECKS PASSED`（含第 9 步
  `-Dtest=*ContractTest` 覆盖新增语义锁定测试、第 11 步 J1–J8 全量、第 12 步 java size）。
- [x] 4.3 `openspec validate --changes` / `--specs` 与 `openspec status --change` → 通过。
- [x] 4.4 本地 `git commit`（不 push），change 产物与代码同批提交；
  归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

## Workflow follow-up

- `openspec archive`：本 change 声明 `skip_specs: true`，无 delta spec 需同步主 spec；
  归档后按 `.codebuddy/rules/Git操作边界规则.md` 只做本地 commit，push 由用户手动执行。

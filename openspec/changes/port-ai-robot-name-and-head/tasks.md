# Tasks（AI 中文名字与随机头像）

> 用户 2026-12-05 裁定：3 个独立 change、连续做完、不中途打断，可拆多个本地 commit，
> 最后各自归档；仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实测 C++ `CSBattle.cpp` / `CSCfgMgr.cpp` / `AiRobotName.txt` / `HeadSelect.xml`
      与 Java `MatchmakingService` / 装配链现状（见 design 立项实测表）。
- [x] 0.2 用户裁定本轮拆分与 proto 范围。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 配置资源与加载器

- [x] 1.1 复制 `AiRobotName.txt`（GB2312 → UTF-8 无 BOM）与 `HeadSelect.xml` 到
      `central-server/src/main/resources` 同构路径。
- [x] 1.2 新增 `AiRobotNameCfgManager implements ProcessDao`，`init()` 加载两份配置，
      提供名字表 / 去重集 / 头像表访问与 ≤10 告警、缺失即失败。
- [x] 1.3 启动壳 `CentralRuntimeBootstrap` 显式 `new` + `init()` 并注入
      `MatchmakingService.configure(...)`；更新相关装配测试。

## 2. 随机分配与两处下发

- [x] 2.1 新增 `AiRobotIdentity` POJO 与 `AiRobotIdentityService`，复刻
      `CSBattle.cpp:60-100` 的随机头像 / 中文名 / 32 次去重 / `_座位号` 后缀 / `"AI"` 兜底。
- [x] 2.2 `MatchmakingService` 匹配达成回调内一次生成身份，传给
      `buildBattleSeatPosInfo` 与 `sendCreateBattleToScene`；删除
      `CentralMatchConsts.AI_ROBOT_NAME_PREFIX` 写死用法（无调用点即删常量）。
- [x] 2.3 补配置加载 / 去重 / 两处下发一致的定向测试与源码锁。

## 3. 收尾与归档

- [x] 3.1 `mvn -pl central-server test`、8 模块 `mvn test`、
      `python scripts/ci/check_all.py` 12 步、`openspec validate --changes` 全绿。
- [x] 3.2 按 `cs` token 派 `doc-syncer` 回写 `docs/cppToJava/servers/central/`，
      主 agent 复核后提交；据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [ ] 3.3 `openspec archive port-ai-robot-name-and-head -y` 同步主 spec，
      归档产物本地 commit（不 push）。

# Tasks（修复 CS 配置下发启动时序竞争）

> 用户 2026-12-05 裁定：本轮修 CS 配置路由丢弃（22 条 No server owns message）。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 运行日志实证 22 条丢弃、时序竞争与 22 个 msgId（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `SceneRuntimeBootstrap.start()` 把 `cfgSyncService.init()` 移到
      `nettyServer.start()` 之后；构造位置不变。
- [x] 1.2 新增源码锁测试，锁定两处调用顺序，顺序回退即真红。

## 2. 验证

- [x] 2.1 `python scripts/lastwar.py build` 重新生成 exec jar，跑定向测试与真红验证。
- [x] 2.2 带超时启动 `all-in-one` 并轮询：5 个业务端口全 OPEN、
      无 `No server owns message`、有 `sent AskAllCfgList`；按精确 pid 停止、无残留。
- [x] 2.3 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-scene-cfg-handshake-order -y` 同步主 spec，
      归档产物本地 commit（不 push）。

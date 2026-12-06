# Tasks（消除健康巡检探活日志刷屏）

> 用户 2026-12-06 要求：新建 change 消除探活日志刷屏，把健康巡检的日志改成 debug 级别日志。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 运行日志实证 788/1745 行刷屏来源、log4j2 配置与探活机制（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `ServerSession`
      的 8 处会话生命周期 `LOGGER.info` 改 `LOGGER.debug`，消息模板不变。
- [x] 1.2 `all-in-one/src/main/resources/log4j2.xml` 的 `Console` 加
      `ThresholdFilter level="info"`，保持行尾与编码。
- [x] 1.3 新增源码锁测试，锁定 8 处 DEBUG 与 Console 阈值，回退即真红。

## 2. 验证

- [x] 2.1 `python scripts/lastwar.py build` 重新生成 exec jar，跑定向测试与真红验证。
- [x] 2.2 带超时启动 `all-in-one`：控制台无探活会话日志、文件中这些行为 DEBUG、
      5 个业务端口全 OPEN；按精确 pid 停止、无残留。
- [x] 2.3 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-health-check-log-noise -y` 同步主 spec，
      归档产物本地 commit（不 push）。

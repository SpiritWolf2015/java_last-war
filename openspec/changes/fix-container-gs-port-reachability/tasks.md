# Tasks（compose 形态 GS 端口可达性）

> 由 `fix-container-instance-loopback-address` 的 4.2 显式留白登记，**只登记不实施**，任务留待后续轮次。
> 仅本地 commit，SHALL NOT `git push`；所有 `mvn` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 方案定稿

- [ ] 1.1 【G1.1】全库实证 5 个启动壳的 `VirtualThreadNettyServer.configure` 调用点与 `*.server.host` 读取链，定稿 D1 的绑定地址覆盖方案；记录 grep 与结论。

## 2. 实施

- [ ] 2.1 【G1.1】按定稿方案收敛绑定地址读取到单点方法，容器形态用环境变量覆盖为 `0.0.0.0`，未注入时回落 `ServerConfig.xml` 的 `127.0.0.1`；补语义锁测试与真红验证。
- [ ] 2.2 【G2.1】`scripts/docker/docker-compose.yml` 的 `central-server` 补 `- "60002:60002"`，同步生成器；再生成后忽略行尾内容一致、恢复 CRLF、`git diff --check` 通过。
- [ ] 2.3 【G3.1】复核 `NACOS_*` 注入、SQLite 数据卷、其它 4 服端口映射与 `command` 不变，SHALL NOT 引入静态兜底或 Java 侧硬编码地址。

## 3. 本机回归

- [ ] 3.1 【G3.1】重建 `-exec.jar`（`mvn clean install -DskipTests`）并跑定向测试；`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录退出码与 commit hash。

## 4. 虚拟机 compose 验证

- [ ] 4.1 【G2.1】【G3.1】重新同步到 `/srv/java_last-war`（含重建的 `-exec.jar`），`docker compose config` 核对 60002 映射，`docker compose ... build` 后 `up -d`。
- [ ] 4.2 【G3.1】验证 5 端口 LISTENING、6 容器 Up，日志 `Successfully connected to` 非零、`Failed to connect to` 归零，且版本类 / 依赖缺失 / OOM / SQLite 路径错误与注册失败均为 0。
- [ ] 4.3 【G3.1】`docker compose ... down` 一并清理 6 容器与网络，复核端口释放与内存恢复；SHALL NOT 批量 kill 进程。

## 5. 收尾

- [ ] 5.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。
- [ ] 5.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| G1.1 | 绑定地址覆盖与回落 | 1.1、2.1 | 启动壳 grep 结论与语义锁测试真红 `[G1.1]` |
| G2.1 | 端口映射与生成器同源 | 2.2、4.1 | `docker compose config` 与生成器一致性 `[G2.1]` |
| G3.1 | 互联成功与回归 | 2.3、3.1、4.1、4.2、4.3 | `docker compose logs` 扫描、`ss -lntp`、`check_all.py` 12 步 `[G3.1]` |

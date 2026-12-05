# Tasks（修复统一运维入口的 JDK 解析）

> 用户 2026-12-05 第二次踩到裸 `java` 解析到 JDK 11 的坑；按 openspec 流程落地修掉。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。

## 0. 立项与基线

- [x] 0.1 实测 Windows CreateProcess 的 PATH 解析行为与两处裸 `java`（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `scripts/lastwar.py` 新增 `java_executable(env)`，`spawn_service` 与
      `cmd_run` 的 argv 首元素改用绝对路径。
- [x] 1.2 新增 `scripts/ci/check_lastwar_java_path.py` 独立检查点，
      静态锁定两处调用点与 helper，带 `--self-test` 真红。

## 2. 验证

- [x] 2.1 跑检查脚本全绿（含 `--self-test`）；不改父进程 PATH 直接
      `python scripts/lastwar.py run` 带超时启动，5 个业务端口全 OPEN、
      无 `UnsupportedClassVersionError`；按精确 pid 停止、无残留。
- [x] 2.2 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-lastwar-java-executable -y` 同步主 spec，
      归档产物本地 commit（不 push）。

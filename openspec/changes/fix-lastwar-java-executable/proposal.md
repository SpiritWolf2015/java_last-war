# Proposal（修复统一运维入口的 JDK 解析）

## Why

`python scripts/lastwar.py run` 在 `JAVA_HOME`/`LASTWAR_JAVA_HOME`/`--java-home` 已指向 JDK 21
的情况下仍报：

```
UnsupportedClassVersionError: ... has been compiled by a more recent version of the Java Runtime
(class file version 65.0), this version of the Java Runtime only recognizes class file versions up to 55.0
```

根因：`require_jdk21` → `build_env` 只把 JDK21/bin 前置到**子进程环境变量**的 PATH，
而 `cmd_run`（`scripts/lastwar.py:396`）与 `spawn_service`（`:226`）用裸 `java` 启动。
Windows 上 `subprocess` 走 `CreateProcess`，可执行文件按**调用进程**的 PATH 解析，
不读传给子进程的 env；用户终端 PATH 里第一个 java 是
`D:\soft\green\jdk\konaJdk\11\bin\java.EXE`，于是用 JDK 11 去加载 JDK 21 编译的类。
实测把 JDK21/bin 放进 `env["PATH"]` 后 `java -version` 仍是 11，用绝对路径才是 21。

这是脚本的跨平台缺陷，用户已两次踩到；每次都需要手工 `export PATH` 才能启动。

## What Changes

- 新增 `java_executable(env)`，从 `env["JAVA_HOME"]` 拼出 JDK 21 的 `java`/`java.exe` 绝对路径。
- `cmd_run` 与 `spawn_service` 用该绝对路径替换裸 `java`；`build` 走
  `shutil.which("mvn")` 的绝对路径，不受影响。
- 新增独立静态检查脚本（带 `--self-test` 真红），锁定两处调用点与 helper，
  回退到裸 `java` 即失败。
- 不改 `require_jdk21` 的 JDK 21 校验、不改子命令与参数、不改任何 Java 代码或 proto。

## Capabilities

### New Capabilities
- `lastwar-java-executable`：统一运维入口启动 Java SHALL 使用已校验的 JDK 21 绝对路径，
  SHALL NOT 依赖调用进程 PATH。

## Impact

- 改动面：`scripts/lastwar.py`、1 个新增 `scripts/ci/` 检查脚本，以及 openspec 产物。
- 验收口径：故意不设父进程 PATH，直接 `python scripts/lastwar.py run` 起齐 5 个服。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。

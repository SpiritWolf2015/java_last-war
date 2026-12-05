# Design（2026-12-05 · 修复统一运维入口的 JDK 解析）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 现状 | `scripts/lastwar.py:226` 的 `spawn_service` 与 `:396` 的 `cmd_run` 用裸 `java`；全脚本仅这两处 |
| JDK 校验 | `require_jdk21(explicit)`（`:138`）→ `resolve_java_home`（`:101`）从 `--java-home` / `LASTWAR_JAVA_HOME` / `JAVA_HOME` 找 major==21 的 home，非 21 直接报错；`build_env`（`:119`）设 `env["JAVA_HOME"]` 并把 `bin` 前置到 `env["PATH"]` |
| Windows 陷阱 | 实测 `which java = D:\soft\green\jdk\konaJdk\11\bin\java.EXE`；`subprocess.run(["java","-version"], env=前置JDK21/bin的env)` 仍输出 `openjdk version "11.0.32"`；用 `D:/soft/green/jdk/konaJdk/21/bin/java.exe` 输出 `openjdk version "21.0.12"`。即 CreateProcess 的 exe 搜索用调用进程 PATH，不读子进程 env |
| 不受影响面 | `cmd_build` 用 `mvn_executable()` = `shutil.which("mvn")` 的绝对路径（`:149-151`、`:347`），所以 `build` 正常 |
| 关闭路径 | `spawn_service` 写 pid 文件、`cmd_run` 前台阻塞；`shutdownBsAddrExecutor` 等由各服 shutdown hook 收尾，改 argv 不影响关闭语义 |
| 门禁现状 | `scripts/ci/check_all.py` 12 步，步数写死在每步名称里；新增独立检查点不接入门禁，避免步数与现行文档口径变动 |
| 启动方式 | `python scripts/lastwar.py run` → `java -jar all-in-one-1.0.0-exec.jar --mode=ALL_IN_ONE`；需 Nacos 8848；5 个端口 31001/40001/50001/60001/7001 |

## 决策

### D1 · 用绝对路径 java

新增 helper：

```python
def java_executable(env: dict) -> str:
    """返回已校验 JDK 21 的 java 绝对路径（Windows 下 CreateProcess 不读子进程 env 的 PATH）。"""
    return str(Path(env["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java"))
```

`cmd_run` 与 `spawn_service` 的 argv 首元素改为 `java_executable(env)`。
SHALL NOT 改 `require_jdk21` 的候选优先级与校验语义，SHALL NOT 用 `shutil.which("java")`
（会重新依赖调用进程 PATH）。

### D2 · 静态检查点

新增 `scripts/ci/check_lastwar_java_path.py`：读 `scripts/lastwar.py`，
断言存在 `java_executable`、两处启动 argv 首元素为 `java_executable(env)`、
且不含 `["java", "-jar"` 形态；带 `--self-test` 用临时构造的源码验证真红。
作为独立检查点手动/CI 可选执行，SHALL NOT 改 12 步门禁的步数。

### D3 · 验收口径

1. `python scripts/ci/check_lastwar_java_path.py` 全绿（含 `--self-test` 真红）。
2. **故意不改父进程 PATH**，直接 `python scripts/lastwar.py run` 带超时启动，
   轮询 5 个端口 SHALL 全部 OPEN，SHALL NOT 出现 `UnsupportedClassVersionError`、
   `[CONFIG ERROR]`、`NoClassDefFoundError`；按精确 pid 停止、无残留进程与端口。
3. `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
   `openspec validate` 全绿。

## Risks / Trade-offs

- **[路径可移植性]** `Path` 在 Windows/Linux 都按各自分隔符拼接，`os.name` 区分
  `java.exe`/`java`，符合脚本既有跨平台写法。
- **[范围]** 只改脚本启动逻辑，不动业务代码、构建配置、proto 与线格式。

## 实施复核（2026-12-05 · 收尾前）

- `scripts/lastwar.py` 新增 `java_executable(env)`（按 `os.name` 选 `java.exe`/`java`），
  `spawn_service` 与 `cmd_run` 的 argv 首元素改为 `java_executable(env)`；
  `require_jdk21` / `build_env` / `mvn_executable` 未动。
- 新增 `scripts/ci/check_lastwar_java_path.py`：静态锁定 helper、两处调用点、
  `Path(env["JAVA_HOME"])`、平台分支，并禁止 `["java", "-jar"` 与按 PATH 查 java；
  `--self-test` 7 例（含 GREEN）全绿，回退到裸 java 等形态均真红。
  首次运行因 helper 注释里出现 `shutil.which("java")` 字面量误报，改为中文表述后清零。
- 端到端验收（故意不改父进程 PATH）：`which java` 仍是 JDK 11，只设
  `LASTWAR_JAVA_HOME=D:/soft/green/jdk/konaJdk/21` 后直接
  `python scripts/lastwar.py run`，`RUN:` 打印
  `D:\soft\green\jdk\konaJdk\21\bin\java.exe`，**5 个业务端口全部 OPEN**；
  `UnsupportedClassVersionError` / `[CONFIG ERROR]` / `Missing deserializers` /
  `NoClassDefFoundError` / `Exception in thread` / `Unrecognized format specifier` 均为 0；
  按 `taskkill /PID <script_pid> /T /F` 精确停止进程树后端口全释放。
- 验证：`mvn test`（8 模块）exit=0、`check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` 155 passed 0 failed。

## 架构原则对照

- 脚本优先跨平台语言：沿用 Python；`os.name` 分支是既有的跨平台惯例。
- 冻结线格式 / C++ 语义：无涉。

#!/usr/bin/env python3
"""Last War 项目唯一运维入口（跨平台，Python 3，无第三方依赖）。

取代历史上按操作系统分裂的 .bat / .ps1 / .sh 脚本。全部运维动作以 argparse
子命令提供，运行 `python scripts/lastwar.py --help` 查看完整清单。

约定：
- 运行时输出一律英文；源码注释用中文。
- 调用外部命令一律用列表形式的 subprocess 参数，SHALL NOT 经过 shell 解释。
- 清理动作分级并支持 --dry-run；停服只按 pid 文件逐个停止，
  SHALL NOT 按命令行模式或进程名批量终止（会误杀同机 Nacos 等其它进程）。
- 可用环境变量覆盖路径，便于隔离测试：
  LASTWAR_DATA_DIR / LASTWAR_LOG_DIR / LASTWAR_PID_DIR / LASTWAR_JAVA_HOME。
"""

from __future__ import annotations

import argparse
import os
import shutil
import signal
import socket
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VERSION = "Last War dev CLI 1.0.0"

# 真实 TCP 端口，来自 common/src/main/resources/ServerConfig.xml 的 Xxx.server.port 键。
# 2026-11-25 批次 6：balance 统一为 7001，Docker 宿主映射与进程监听是同一口径，
# SHALL NOT 再维护第二套历史宿主端口表。
PORTS = {
    "login-server": 31001,
    "gate-server": 40001,
    "scene-server": 50001,
    "central-server": 60001,
    "balance-server": 7001,
}
CLUSTER_MODULES = [
    "login-server", "balance-server", "central-server", "scene-server", "gate-server",
]

# SQLite 库文件名以 ServerConfig.xml 的 sqlite.database.path=./data/dev.db 为单一来源；
# -wal / -shm 是 SQLite WAL 模式的伴随文件，clean-db SHALL 一并覆盖。
DB_BASENAMES = ("dev.db",)
DB_SUFFIXES = ("", "-wal", "-shm")
DB_CANDIDATES = tuple(
    name + suffix for name in DB_BASENAMES for suffix in DB_SUFFIXES
)


def emit(message: str) -> None:
    """打印一条英文运行时输出。"""
    print(message, flush=True)


def data_dir() -> Path:
    """返回数据目录（可被 LASTWAR_DATA_DIR 覆盖）。"""
    return Path(os.environ.get("LASTWAR_DATA_DIR", str(ROOT / "data")))


def log_dir() -> Path:
    """返回日志目录（可被 LASTWAR_LOG_DIR 覆盖）。"""
    return Path(os.environ.get("LASTWAR_LOG_DIR", str(ROOT / "logs")))


def pid_dir() -> Path:
    """返回 pid 文件目录（可被 LASTWAR_PID_DIR 覆盖）。"""
    return Path(os.environ.get("LASTWAR_PID_DIR", str(ROOT / "data" / "pids")))


def exec_jar(module: str) -> Path:
    """返回某模块的 -exec.jar 路径（maven-shade-plugin 产物）。"""
    return ROOT / module / "target" / (module + "-1.0.0-exec.jar")


# ---------------------------------------------------------------------------
# 环境与子进程
# ---------------------------------------------------------------------------

def java_major(java_home: str) -> int | None:
    """探测给定 JAVA_HOME 的 JDK 主版本；无法探测时返回 None。"""
    java_bin = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")
    if not java_bin.is_file():
        return None
    try:
        proc = subprocess.run(
            [str(java_bin), "-version"], capture_output=True, text=True, timeout=20
        )
    except (OSError, subprocess.SubprocessError):
        return None
    text = (proc.stderr or "") + (proc.stdout or "")
    for token in text.replace('"', " ").split():
        head = token.split(".")[0]
        if head.isdigit():
            return int(head)
    return None


def resolve_java_home(explicit: str | None = None):
    """返回 (java_home, warnings)。JDK 非 25 时给显式提示，SHALL NOT 静默沿用 JDK 11。"""
    candidates = []
    if explicit:
        candidates.append(explicit)
    if os.environ.get("LASTWAR_JAVA_HOME"):
        candidates.append(os.environ["LASTWAR_JAVA_HOME"])
    if os.environ.get("JAVA_HOME"):
        candidates.append(os.environ["JAVA_HOME"])
    for home in candidates:
        major = java_major(home)
        if major == 25:
            return home, []
        if major is not None:
            return None, ["JAVA_HOME points to JDK %s, expected 25" % major]
    return None, ["no JDK 25 detected; set LASTWAR_JAVA_HOME=<jdk25 home>"]


def build_env(java_home: str | None) -> dict:
    """构造子进程环境变量，把 JDK 25 的 bin 前置到 PATH。"""
    env = os.environ.copy()
    if java_home:
        env["JAVA_HOME"] = java_home
        env["PATH"] = str(Path(java_home) / "bin") + os.pathsep + env.get("PATH", "")
    return env


def java_executable(env: dict) -> str:
    """返回已校验 JDK 25 的 java 绝对路径。

    Windows 下 CreateProcess 的可执行文件搜索用调用进程的 PATH，不读子进程 env，
    故 SHALL NOT 依赖裸 java，也 SHALL NOT 按 PATH 查 java。
    """
    return str(Path(env["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java"))


def run_command(argv: list[str], env: dict | None = None) -> int:
    """以列表形式运行外部命令并返回退出码（SHALL NOT 经过 shell）。"""
    emit("RUN: " + " ".join(argv))
    try:
        return subprocess.run(argv, cwd=str(ROOT), env=env).returncode
    except FileNotFoundError:
        emit("ERROR: command not found: " + argv[0])
        return 127


def require_jdk25(explicit: str | None = None):
    """需要真正调用 Maven / Java 的命令 SHALL 先确认 JDK 25。"""
    java_home, warnings = resolve_java_home(explicit)
    if java_home is None:
        for warning in warnings:
            emit("ERROR: " + warning)
        emit("HINT: export JAVA_HOME=/path/to/jdk25 && export PATH=\"$JAVA_HOME/bin:$PATH\"")
        return None, 2
    return build_env(java_home), 0


def mvn_executable() -> str | None:
    """优先用项目 Maven Wrapper 锁定 3.9.16，缺失时回落 PATH 的 mvn.CMD。"""
    wrapper = ROOT / ("mvnw.cmd" if os.name == "nt" else "mvnw")
    if wrapper.is_file():
        return str(wrapper)
    return shutil.which("mvn")


# ---------------------------------------------------------------------------
# 清理动作（分级 + --dry-run）
# ---------------------------------------------------------------------------

def clean_targets() -> list[Path]:
    """clean：各模块 target 目录。"""
    return [ROOT / m / "target" for m in list(PORTS) + ["common", "robot-client", "all-in-one"]
            if (ROOT / m / "target").exists()]


def clean_db_targets() -> list[Path]:
    """clean-db：两种口径的 .db 及 -wal / -shm 伴随文件，外加目录内任意 .db*。"""
    base = data_dir()
    targets = []
    for candidate in DB_CANDIDATES:
        path = base / candidate
        if path.exists():
            targets.append(path)
    if base.is_dir():
        for path in sorted(base.glob("*.db*")):
            if path not in targets:
                targets.append(path)
    return targets


def clean_logs_targets() -> list[Path]:
    """clean-logs：日志目录下的 .log 及轮转文件。"""
    base = log_dir()
    if not base.is_dir():
        return []
    return sorted(p for p in base.rglob("*.log*") if p.is_file())


def apply_clean(targets: list[Path], dry_run: bool, label: str) -> int:
    """删除目标；--dry-run 时只列清单，SHALL NOT 删除任何文件。"""
    if not targets:
        emit("%s: nothing to clean" % label)
        return 0
    if dry_run:
        emit("DRY-RUN %s: %d item(s) would be removed:" % (label, len(targets)))
        for path in targets:
            emit("  would remove " + path.as_posix())
        return 0
    for path in targets:
        if path.is_dir():
            shutil.rmtree(path, ignore_errors=True)
        elif path.exists():
            path.unlink()
        emit("removed " + path.as_posix())
    emit("%s: removed %d item(s)" % (label, len(targets)))
    return 0


# ---------------------------------------------------------------------------
# 生命周期（pid 文件精确停服）
# ---------------------------------------------------------------------------

def pid_file(module: str) -> Path:
    """返回某服务的 pid 文件路径。"""
    return pid_dir() / (module + ".pid")


def spawn_service(module: str, env: dict) -> int | None:
    """后台启动一个服务并返回 pid；失败返回 None。"""
    jar = exec_jar(module)
    if not jar.is_file():
        emit("ERROR: missing executable jar: " + jar.as_posix())
        return None
    logs = log_dir()
    logs.mkdir(parents=True, exist_ok=True)
    pid_dir().mkdir(parents=True, exist_ok=True)
    handle = open(logs / (module + ".log"), "a", encoding="utf-8")
    argv = [java_executable(env), "-jar", str(jar), "--mode=ALL_IN_ONE"]
    kwargs = {
        "cwd": str(ROOT),
        "env": env,
        "stdout": handle,
        "stderr": subprocess.STDOUT,
    }
    if os.name == "nt":
        kwargs["creationflags"] = subprocess.CREATE_NEW_PROCESS_GROUP
    else:
        kwargs["start_new_session"] = True
    try:
        proc = subprocess.Popen(argv, **kwargs)
    except OSError as exc:
        emit("ERROR: failed to start " + module + ": " + str(exc))
        handle.close()
        return None
    pid_file(module).write_text(str(proc.pid), encoding="utf-8")
    emit("started " + module + " pid=" + str(proc.pid))
    return proc.pid


def stop_one(pid: int, module: str) -> bool:
    """按单个 pid 精确停止服务；SHALL NOT 按模式或进程名批量终止。"""
    if os.name == "nt":
        result = subprocess.run(
            ["taskkill", "/PID", str(pid), "/T", "/F"],
            capture_output=True, text=True,
        )
        return result.returncode == 0
    try:
        os.kill(pid, signal.SIGTERM)
        return True
    except ProcessLookupError:
        return True
    except OSError:
        return False


def stop_all() -> int:
    """逐个读取 pid 文件并精确停止。"""
    directory = pid_dir()
    if not directory.is_dir():
        emit("no pid directory, nothing to stop")
        return 0
    count = 0
    for path in sorted(directory.glob("*.pid")):
        try:
            pid = int(path.read_text(encoding="utf-8").strip())
        except (ValueError, OSError):
            emit("WARN: invalid pid file " + path.as_posix())
            continue
        ok = stop_one(pid, path.stem)
        emit(("stopped " if ok else "WARN: could not stop ") + path.stem + " pid=" + str(pid))
        path.unlink(missing_ok=True)
        count += 1
    emit("stop: processed %d pid file(s)" % count)
    return 0


def port_open(port: int) -> bool:
    """探测本机 TCP 端口是否已有服务监听。"""
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=0.3):
            return True
    except OSError:
        return False


def show_status() -> int:
    """打印各服务的 pid 与端口状态。"""
    for module in CLUSTER_MODULES:
        path = pid_file(module)
        pid_text = "none"
        if path.is_file():
            pid_text = path.read_text(encoding="utf-8").strip()
        state = "LISTENING" if port_open(PORTS[module]) else "down"
        emit("%-16s pid=%-8s port=%-6d %s" % (module, pid_text, PORTS[module], state))
    return 0


# ---------------------------------------------------------------------------
# 诊断
# ---------------------------------------------------------------------------

def report_environment() -> int:
    """env-check：报告 JDK / Maven / Docker，缺项以 WARN 标记但退出码为 0。"""
    java_home, warnings = resolve_java_home()
    if java_home:
        emit("JDK 25: OK (" + java_home + ")")
    else:
        for warning in warnings:
            emit("JDK 25: WARN " + warning)
    mvn = mvn_executable()
    emit("Maven: " + ("OK (" + mvn + ")" if mvn else "WARN not found on PATH"))
    docker = shutil.which("docker")
    emit("Docker: " + ("OK (" + docker + ")" if docker else "WARN not found on PATH"))
    return 0


def doctor() -> int:
    """doctor：环境 + 端口 + 产物 + 目录的只读自检，退出码为 0。"""
    report_environment()
    for module in CLUSTER_MODULES:
        jar = exec_jar(module)
        emit("jar %-16s %s" % (module, "OK" if jar.is_file() else "WARN missing"))
    for module in CLUSTER_MODULES:
        emit("port %-16s %s" % (module, "busy" if port_open(PORTS[module]) else "free"))
    emit("data dir: " + ("OK" if data_dir().is_dir() else "WARN missing") + " " + data_dir().as_posix())
    emit("log dir:  " + ("OK" if log_dir().is_dir() else "WARN missing") + " " + log_dir().as_posix())
    return 0


# ---------------------------------------------------------------------------
# 子命令入口
# ---------------------------------------------------------------------------

def cmd_build(args) -> int:
    env, err = require_jdk25(args.java_home)
    if err:
        return err
    mvn = mvn_executable()
    if not mvn:
        emit("ERROR: mvn not found on PATH")
        return 127
    argv = [mvn]
    if not args.skip_clean:
        argv.append("clean")
    if args.module:
        argv += ["-pl", args.module, "-am"]
    argv.append("test" if args.with_tests else "install")
    if not args.with_tests:
        argv.append("-DskipTests")
    return run_command(argv, env)


def cmd_clean(args) -> int:
    if args.dry_run:
        return apply_clean(clean_targets(), True, "clean")
    env, err = require_jdk25(args.java_home)
    if err:
        return err
    mvn = mvn_executable()
    if not mvn:
        emit("ERROR: mvn not found on PATH")
        return 127
    code = run_command([mvn, "clean"], env)
    if code:
        return code
    return apply_clean(clean_targets(), False, "clean")


def cmd_clean_db(args) -> int:
    return apply_clean(clean_db_targets(), args.dry_run, "clean-db")


def cmd_clean_logs(args) -> int:
    return apply_clean(clean_logs_targets(), args.dry_run, "clean-logs")


def cmd_run(args) -> int:
    """run：前台运行 all-in-one 单进程。"""
    env, err = require_jdk25(args.java_home)
    if err:
        return err
    jar = exec_jar("all-in-one")
    if not jar.is_file():
        emit("ERROR: missing executable jar: " + jar.as_posix())
        return 127
    mode = args.mode
    return run_command([java_executable(env), "-jar", str(jar), "--mode=" + mode], env)


def cmd_run_cluster(args) -> int:
    """run-cluster / start：按依赖顺序后台启动 5 个独立服务并记录 pid。"""
    env, err = require_jdk25(args.java_home)
    if err:
        return err
    for module in CLUSTER_MODULES:
        if spawn_service(module, env) is None:
            emit("ERROR: cluster start aborted at " + module)
            return 1
    emit("cluster started: " + ", ".join(CLUSTER_MODULES))
    return 0


def cmd_stop(args) -> int:
    return stop_all()


def cmd_restart(args) -> int:
    stop_all()
    return cmd_run_cluster(args)


def cmd_status(args) -> int:
    return show_status()


def cmd_logs(args) -> int:
    base = log_dir()
    files = sorted(p for p in base.rglob("*.log*") if p.is_file()) if base.is_dir() else []
    if not files:
        emit("no log files under " + base.as_posix())
        return 0
    if not args.follow:
        for path in files:
            emit("%s (%d bytes)" % (path.as_posix(), path.stat().st_size))
        emit("HINT: use --follow to tail the newest lines")
        return 0
    target = files[0]
    emit("following " + target.as_posix())
    with open(target, "r", encoding="utf-8", errors="replace") as handle:
        handle.seek(0, os.SEEK_END)
        while True:
            line = handle.readline()
            if line:
                emit(line.rstrip())
            else:
                try:
                    import time
                    time.sleep(0.5)
                except KeyboardInterrupt:
                    return 0


def cmd_test(args) -> int:
    env, err = require_jdk25(args.java_home)
    if err:
        return err
    mvn = mvn_executable()
    if not mvn:
        emit("ERROR: mvn not found on PATH")
        return 127
    argv = [mvn, "test"]
    if args.module:
        argv += ["-pl", args.module]
    if args.test:
        argv += ["-Dtest=" + args.test, "-Dsurefire.failIfNoSpecifiedTests=false"]
    return run_command(argv, env)


def cmd_check(args) -> int:
    script = ROOT / "scripts" / "ci" / "check_all.py"
    return run_command([sys.executable, str(script)], build_env(None))


def cmd_format(args) -> int:
    env, err = require_jdk25(args.java_home)
    if err:
        return err
    mvn = mvn_executable()
    if not mvn:
        emit("ERROR: mvn not found on PATH")
        return 127
    return run_command([mvn, "spotless:apply"], env)


def cmd_docker(args) -> int:
    docker = shutil.which("docker")
    if not docker:
        emit("ERROR: docker not found on PATH")
        return 127
    compose = ROOT / "scripts" / "docker" / "docker-compose.yml"
    return run_command([docker, "compose", "-f", str(compose), args.action])


def cmd_doctor(args) -> int:
    return doctor()


def cmd_env_check(args) -> int:
    return report_environment()


def cmd_bench(args) -> int:
    emit("JMH benchmarks live in scene-server/src/test/java/**/*Benchmark.java")
    emit("HINT: mvn -pl scene-server test-compile && java -cp <classpath> <Benchmark>")
    return 0


def cmd_version(args) -> int:
    emit(VERSION)
    return 0


def build_parser() -> argparse.ArgumentParser:
    """构造完整子命令集。"""
    parser = argparse.ArgumentParser(
        prog="lastwar.py",
        description="Last War unified dev/ops entry (cross-platform Python).",
    )
    parser.add_argument("--java-home", default=None, help="explicit JDK 25 home")
    sub = parser.add_subparsers(dest="command")

    p_build = sub.add_parser("build", help="compile and install all modules")
    p_build.add_argument("--module", default=None, help="restrict to one module (-pl/-am)")
    p_build.add_argument("--skip-clean", action="store_true", help="skip the clean phase")
    p_build.add_argument("--with-tests", action="store_true", help="run tests instead of -DskipTests")
    p_build.set_defaults(func=cmd_build)

    p_clean = sub.add_parser("clean", help="remove Maven target directories")
    p_clean.add_argument("--dry-run", action="store_true", help="list only, remove nothing")
    p_clean.set_defaults(func=cmd_clean)

    p_db = sub.add_parser("clean-db", help="remove SQLite db and -wal/-shm files")
    p_db.add_argument("--dry-run", action="store_true", help="list only, remove nothing")
    p_db.set_defaults(func=cmd_clean_db)

    p_logs_clean = sub.add_parser("clean-logs", help="remove rotated log files")
    p_logs_clean.add_argument("--dry-run", action="store_true", help="list only, remove nothing")
    p_logs_clean.set_defaults(func=cmd_clean_logs)

    p_run = sub.add_parser("run", help="run all-in-one single process in foreground")
    p_run.add_argument("--mode", default="ALL_IN_ONE", choices=["ALL_IN_ONE", "CLUSTER"])
    p_run.set_defaults(func=cmd_run)

    p_cluster = sub.add_parser("run-cluster", help="start five independent services in background")
    p_cluster.set_defaults(func=cmd_run_cluster)

    p_start = sub.add_parser("start", help="alias of run-cluster")
    p_start.set_defaults(func=cmd_run_cluster)

    p_stop = sub.add_parser("stop", help="stop services by recorded pid files")
    p_stop.set_defaults(func=cmd_stop)

    p_restart = sub.add_parser("restart", help="stop then start the cluster")
    p_restart.set_defaults(func=cmd_restart)

    p_status = sub.add_parser("status", help="show pid and port state per service")
    p_status.set_defaults(func=cmd_status)

    p_logs = sub.add_parser("logs", help="list or follow log files")
    p_logs.add_argument("--follow", action="store_true", help="tail the log file")
    p_logs.set_defaults(func=cmd_logs)

    p_test = sub.add_parser("test", help="run Maven tests")
    p_test.add_argument("--module", default=None, help="restrict to one module")
    p_test.add_argument("--test", default=None, help="one test class or Class#method")
    p_test.set_defaults(func=cmd_test)

    p_check = sub.add_parser("check", help="run scripts/ci/check_all.py gates")
    p_check.set_defaults(func=cmd_check)

    p_format = sub.add_parser("format", help="run mvn spotless:apply")
    p_format.set_defaults(func=cmd_format)

    p_docker = sub.add_parser("docker", help="docker compose up/down/build/ps")
    p_docker.add_argument("--action", default="ps", choices=["up", "down", "build", "ps"])
    p_docker.set_defaults(func=cmd_docker)

    p_doctor = sub.add_parser("doctor", help="self-check JDK, ports, jars, directories")
    p_doctor.set_defaults(func=cmd_doctor)

    p_env = sub.add_parser("env-check", help="report JDK / Maven / Docker state")
    p_env.set_defaults(func=cmd_env_check)

    p_bench = sub.add_parser("bench", help="show JMH benchmark instructions")
    p_bench.set_defaults(func=cmd_bench)

    p_version = sub.add_parser("version", help="print CLI version")
    p_version.set_defaults(func=cmd_version)

    p_help = sub.add_parser("help", help="print full subcommand help")
    p_help.set_defaults(func=None)

    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    if args.command is None or args.command == "help":
        parser.print_help()
        return 0
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())

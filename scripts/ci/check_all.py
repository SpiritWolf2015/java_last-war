#!/usr/bin/env python3
"""项目规则 CI 门禁：本地与 GitHub Actions 跑同一套检查。

跨平台约定：项目在 Windows 与 Linux 上都会开发，检查逻辑优先用 Python / Node.js
这类跨平台脚本，只有确实无法替代时才用 PowerShell / bash。本脚本用 subprocess
的列表形式调用外部命令，不经过 shell，因此 `-Dtest=*ContractTest` 的星号不会被
glob 展开；Maven 调用优先走项目根目录的 Maven Wrapper（Windows 为 mvnw.cmd，
其它平台为 mvnw）以锁定 3.10.3，缺失时才回落到 shutil.which("mvn") 的 mvn.CMD。

用法：

    python scripts/ci/check_all.py
    python scripts/ci/check_all.py --root <仓库根>

覆盖的规则：
  - .codebuddy/rules/源码与配置文件编码规则.md（UTF-8 无 BOM）
  - .codebuddy/rules/Java注释与日志语言规则.md（中文注释 / 英文运行时输出）
  - .codebuddy/rules/Java代码格式规范.md（spotless 增量门禁 / checkstyle 硬门禁）
  - .codebuddy/rules/BattleSession拆分开发规则.md 4.1 / 4.2（四层契约门禁测试）
  - .codebuddy/rules/BattleSession拆分开发规则.md 4.1.2（四层架构卫生 J1~J8，scripts/ci/check_layer_hygiene.py）
  - .codebuddy/rules/线程归属与零额外加锁规则.md（三作用域层内单线程零锁）
  - .codebuddy/rules/JVM热更友好编码规范.md（静态形态：一文件一主体 / 禁 lambda·匿名类·enum switch）
  - .codebuddy/rules/JVM热更友好编码规范.md（结构变更 diff 审查：P1/P5/P6，patch 模式阻断）
  - docs-information-architecture（docs/README.md：5 类目录 / front matter / 索引登记 /
    legacy 冻结 / 死链，由 scripts/ci/check_docs.py 强制）
  - Java 源文件规模（单类 <=2000 / 单方法 <=200 有效行，剔除注释与空行，
    只扫 src/main/java，由 scripts/ci/check_java_size.py 全量硬门禁）
  - 跨线程投递仅边界（投递调用点由 scripts/ci/check_cross_thread_dispatch.py 的
    入口白名单 + 只减不增基线强制，同线程投递 SHALL NOT 经命令通道；每个投递点 SHALL
    声明 ThreadDispatchRoute 作用域对，方向由 ROUTE_UNDECLARED / ROUTE_MISMATCH /
    ROUTE_DUPLICATE 与 scope_of() 交叉校验，基线第 4 字段为枚举值）
  - 跨契约族 DI 依赖（跨族字段 / 构造参数引用由 scripts/ci/check_cross_scope_dependency.py 的
    目标类型只减不增基线强制，跨族共享 SHALL 为发布后只读）
  - 进程级四层调用级单向与类 DB 增删改查访问模式（P1~P4 由
    scripts/ci/check_process_layer_access.py 的纯全量硬门禁强制）
  - TCP 会话级四层调用级单向、dao 完全拥有 pojo 所有权与类 DB 语句式增删改查
    （T1~T4 由 scripts/ci/check_tcpsession_layer_access.py 的纯全量硬门禁强制）
  - 三族交叉 pojo 所有权（X1/X2/X3 由 scripts/ci/check_cross_family_pojo_access.py 的
    只减不增基线强制）
  - 三族 DI 单轨（Process*/TcpSession* controller/service/dao 手写 new 构造边由
    scripts/ci/check_di_single_track.py 的纯全量硬门禁强制）
  - 四层禁 static 方法（InBattle*/Process*/TcpSession* 的 controller/service/dao
    SHALL NOT 声明 static 方法，由 scripts/ci/check_static_layer_methods.py 的
    只减不增基线强制，作用域内实例 SHALL 由编译期 DI 图构造并注入）
"""

from __future__ import annotations

import argparse
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

# Windows 本机 JDK25 的固定位置（见 CODEBUDDY.md）。Linux 上该路径不存在，
# 会自动回落到 setup-java 设置的 JAVA_HOME；可用环境变量显式覆盖。
LOCAL_JDK25_CANDIDATES = ("D:/soft/green/jdk/konaJdk/25",)
JDK25_PATTERN = re.compile(r'"25\.')


def resolve_java_home() -> Path | None:
    """按「显式覆盖 → 本机已知路径 → 现有 JAVA_HOME」顺序定位 JDK。"""
    override = os.environ.get("LASTWAR_JDK25_HOME")
    candidates = [override] if override else []
    candidates.extend(LOCAL_JDK25_CANDIDATES)
    for item in candidates:
        if item and Path(item).is_dir():
            return Path(item).resolve()
    current = os.environ.get("JAVA_HOME")
    if current and Path(current).is_dir():
        return Path(current).resolve()
    return None


def build_env(java_home: Path | None) -> dict[str, str]:
    """构造子进程环境：把 JDK25 的 bin 前置到 PATH（os.pathsep 兼容平台）。"""
    env = os.environ.copy()
    if java_home:
        env["JAVA_HOME"] = str(java_home)
        env["PATH"] = str(java_home / "bin") + os.pathsep + env.get("PATH", "")
    return env


def resolve_mvn(root: Path, env: dict[str, str]) -> str | None:
    """优先用项目 Maven Wrapper 锁定 3.10.3，缺失时回落到 PATH 的 mvn。"""
    wrapper = root / ("mvnw.cmd" if os.name == "nt" else "mvnw")
    if wrapper.is_file():
        return str(wrapper)
    return shutil.which("mvn", path=env["PATH"])


def fail(message: str) -> None:
    """打印错误并以退出码 1 终止。"""
    print("ERROR: " + message, file=sys.stderr)
    raise SystemExit(1)


def run_step(label: str, cmd: list[str], root: Path, env: dict[str, str]) -> None:
    """执行一步；失败时打印命令与退出码并终止。"""
    print("===== " + label + " =====", flush=True)
    result = subprocess.run(cmd, cwd=str(root), env=env, check=False)
    if result.returncode != 0:
        print("FAILED (exit=%d): %s" % (result.returncode, " ".join(cmd)), file=sys.stderr)
        raise SystemExit(result.returncode)


def main() -> int:
    parser = argparse.ArgumentParser(description="项目规则 CI 门禁（跨平台）")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        fail("root not found: %s" % root)

    java_home = resolve_java_home()
    env = build_env(java_home)

    java_exe = shutil.which("java", path=env["PATH"])
    if not java_exe:
        fail("java not found in PATH")
    version = subprocess.run(
        [java_exe, "-version"], cwd=str(root), env=env,
        capture_output=True, text=True, check=False,
    )
    output = version.stderr or version.stdout or ""
    version_line = output.splitlines()[0] if output.splitlines() else ""
    print("JDK: " + version_line, flush=True)
    if not JDK25_PATTERN.search(version_line):
        fail("JDK 25 required (pom.xml maven.compiler.release=25)")

    mvn = resolve_mvn(root, env)
    if not mvn:
        fail("Maven Wrapper and mvn not found")

    encoding_script = Path(__file__).with_name("check_encoding.py")
    language_script = Path(__file__).with_name("check_language.py")
    no_lock_script = Path(__file__).with_name("check_thread_ownership_no_lock.py")
    di_contract_script = Path(__file__).with_name("check_di_contract_coverage.py")
    shape_script = Path(__file__).with_name("check_hotswap_shape.py")
    structural_script = Path(__file__).with_name("check_hotswap_structural_diff.py")
    docs_script = Path(__file__).with_name("check_docs.py")
    hygiene_script = Path(__file__).with_name("check_layer_hygiene.py")
    size_script = Path(__file__).with_name("check_java_size.py")
    dispatch_script = Path(__file__).with_name("check_cross_thread_dispatch.py")
    cross_scope_script = Path(__file__).with_name("check_cross_scope_dependency.py")
    access_script = Path(__file__).with_name("check_process_layer_access.py")
    tcp_access_script = Path(__file__).with_name("check_tcpsession_layer_access.py")
    cross_family_script = Path(__file__).with_name("check_cross_family_pojo_access.py")
    single_track_script = Path(__file__).with_name("check_di_single_track.py")
    static_methods_script = Path(__file__).with_name("check_static_layer_methods.py")
    naming_script = Path(__file__).with_name("check_dao_statement_naming.py")
    for script in (encoding_script, language_script, no_lock_script, di_contract_script,
                   shape_script, structural_script, docs_script, hygiene_script, size_script,
                   dispatch_script, cross_scope_script, access_script, tcp_access_script,
                   cross_family_script, single_track_script, static_methods_script, naming_script):
        if not script.is_file():
            fail("%s not found: %s" % (script.name, script))

    # 用 sys.executable 调 Python 检查脚本，不依赖 python/python3 命令名，天然跨平台。
    run_step("[1/20] encoding check: UTF-8 without BOM",
             [sys.executable, str(encoding_script), "--root", str(root)], root, env)

    # 中文注释 / 英文日志：双向扫描，逐条对应规则第 4 节例外；存量 10 处已修至 0。
    run_step("[2/20] language check: Chinese comments / English runtime output",
             [sys.executable, str(language_script), "--root", str(root)], root, env)

    # 三作用域零并发保护 API：§10.3 白名单 + stale 销项（C++ N+1 线程模型）；
    # 同时做契约作用域交叉校验（契约族 vs 包路径判定 + 独立基线 STALE/CHANGED）。
    run_step("[3/20] thread-ownership no-lock check: three scopes",
             [sys.executable, str(no_lock_script), "--root", str(root)], root, env)

    # DI 构造对象三层契约覆盖率：以 @Provides / @BindsInstance / Seed / @Inject 为锚点，
    # 增量 ratchet（origin/main）+ 存量 allowlist + STALE 销项 + 作用域匹配；
    # 单轨目标态的 no-new-of-in-battle-layer 判据已转纯全量硬门禁（violations=0）。
    run_step("[4/20] di-contract coverage: DI objects declare one layer contract",
             [sys.executable, str(di_contract_script), "--root", str(root), "--enforce-no-new"],
             root, env)

    # JVM 热更友好静态形态：存量 1007 条已全量清零、豁免清单已清空，
    # 改为全量硬门禁（--all 扫描全部 src/main/java），新写代码即合规，不再有存量豁免。
    run_step("[5/20] hotswap shape: one type per file, no lambda/anon/switch (full)",
             [sys.executable, str(shape_script), "--root", str(root), "--all"], root, env)

    # 结构变更 diff 审查：默认 report（日常停服更新不受 P1~P7 限制）；
    # patch/hotfix 发布时由环境变量 HOTSWAP_PATCH_MODE=1 切为阻断。
    run_step("[6/20] hotswap structural diff (report; HOTSWAP_PATCH_MODE=1 blocks)",
             [sys.executable, str(structural_script), "--root", str(root)], root, env)

    # spotless 配了 ratchetFrom=origin/main，需要完整 git 历史；
    # CI 侧由 actions/checkout 的 fetch-depth: 0 保证。
    run_step("[7/20] spotless:check (ratchetFrom=origin/main)",
             [mvn, "-q", "spotless:check"], root, env)

    # checkstyle 已是硬门禁（pom failOnViolation=true，severity=warning 也阻断）；
    # 存量 29 条违规已于 2026-11-18 清理至 0。
    run_step("[8/20] checkstyle:check (blocking)",
             [mvn, "-q", "checkstyle:check"], root, env)

    # *ContractTest 覆盖 9 个模块的四层 / 上下文 / 跨线程投递契约门禁类。
    # all-in-one 的 surefire 硬编码 skipTests=true，其 AllInOneLayerContractTest
    # 不在此执行（已知陷阱）；failIfNoSpecifiedTests=false 让无匹配模块不报错。
    run_step("[9/20] layer contract gate tests",
             [mvn, "-q", "-Dsurefire.failIfNoSpecifiedTests=false",
              "-Dtest=*ContractTest", "test"], root, env)

    # docs 信息架构门禁：脚本默认先跑迷你 docs 树自测（四类违规真红 + wiring 注入点），
    # 再全量扫描 5 类目录 / front matter / 索引登记 / legacy 冻结 / 死链。
    # 规范见 docs/README.md，产物注入见 openspec/config.yaml 的 docs-information-architecture。
    run_step("[10/20] docs information architecture (self-test + scan)",
             [sys.executable, str(docs_script), "--root", str(root)], root, env)

    # 四层架构卫生 J1~J9：静态常量归位 / 契约声明覆盖 / 类名后缀一致 / transient 有效性 /
    # Utils 职责边界 / 子域不得持有 BattleSession 根对象。
    # J1~J4 / J6 / J7 / J8 / J9 纯全量硬门禁（无基线读取、无销项分支），仅 J5 保留
    # 只减不增的临时基线 layer_hygiene_allowlist.txt（存量已清零）；
    # 脚本先跑十五组四十六断言真红自测；规范见 BattleSession拆分开发规则.md 4.1.2。
    run_step("[11/20] layer hygiene: constants/contracts/naming/transient (full)",
             [sys.executable, str(hygiene_script), "--root", str(root), "--all"], root, env)

    # Java 源文件规模：单类 <=2000 / 单方法 <=200 有效行（剔除注释与空行、含 import），
    # 全量硬门禁；存量 3 处由 java_size_allowlist.txt 登记并 STALE 销项，本轮不拆。
    # 只扫 src/main/java，src/test 与 target/generated-sources 由脚本排除。
    run_step("[12/20] java size: class <=2000 / method <=200 effective lines (full)",
             [sys.executable, str(size_script), "--root", str(root), "--all"], root, env)

    # 跨线程投递仅边界：静态扫描 submitCommand / offerCommand / executeInBattle 调用点，
    # 只有登记在 cross_thread_dispatch_allowlist.txt 且注明线程归属的文件允许投递；
    # 基线只减不增（STALE 销项 + MAX_KNOWN_IN_BATTLE_ENTRIES 上限），SHALL NOT 靠加基线放行新违规。
    # 第 13 步注入：每个投递点 SHALL 声明 ThreadDispatchRoute 作用域对，方向由
    # ROUTE_UNDECLARED / ROUTE_MISMATCH / ROUTE_DUPLICATE 与 scope_of() 交叉校验；
    # 基线第 4 字段 SHALL 为枚举值，33 个投递点文件按 (route, 文件) 判定唯一归属。
    # 规范见 openspec/specs/cross-thread-dispatch-only/ 与 thread-dispatch-route/ 的 delta spec。
    run_step("[13/20] cross-thread dispatch: dispatch only at thread boundary (full)",
             [sys.executable, str(dispatch_script), "--root", str(root)], root, env)

    # 跨契约族 DI 依赖：以目标类型为单位的只减不增基线，检出跨族字段 / 构造参数引用；
    # 目标持有裸数组或非不可变集合字段即列出 PENDING_ARRAY_FIELDS 并锁定计数只减不增；
    # 达成发布后只读后 SHALL 从 cross_scope_dependency_allowlist.txt 销项。
    run_step("[14/20] cross-scope dependency: cross-family DI refs (full)",
             [sys.executable, str(cross_scope_script), "--root", str(root)], root, env)

    # 进程级四层调用级单向 / pojo 只允许 dao 访问 / pojo 贫血 / dao 具名入口（P1~P4），
    # 现为纯全量硬门禁：无基线文件、无基线读取、无销项分支。
    run_step("[15/20] process-layer access: call-level one-way + dao CRUD access (full)",
             [sys.executable, str(access_script), "--root", str(root)], root, env)

    # TCP 会话级四层调用级单向 / dao 完全拥有 pojo / pojo 贫血 / 语句式 CRUD 入口（T1~T4），
    # 现为纯全量硬门禁：无基线文件、无基线读取、无销项分支。
    run_step("[16/20] tcpsession-layer access: one-way + dao owns pojo + statement CRUD (full)",
             [sys.executable, str(tcp_access_script), "--root", str(root)], root, env)

    # 三族交叉 pojo 所有权：dao 对外方法不返回异族 pojo / 上层不写本族 pojo / 上层不碰异族 pojo
    # （X1~X3），纯全量硬门禁：任何违规直接 VIOLATION 阻断，无基线 / 无销项分支。
    run_step("[17/20] cross-family pojo access: dao owns pojo across families (full)",
             [sys.executable, str(cross_family_script), "--root", str(root)], root, env)

    # 三族 DI 单轨：Process*/TcpSession* controller/service/dao 手写 new 构造边，
    # 纯全量硬门禁：任何构造边直接 VIOLATION 阻断，无基线 / 无销项分支。
    run_step("[18/20] di single track: no hand-written new of three-family layers (full)",
             [sys.executable, str(single_track_script), "--root", str(root)], root, env)
    # 三族 controller/service/dao 禁 static 方法：作用域内实例 SHALL 由 DI 图构造并注入，
    # 存量按只减不增基线逐批改为实例方法后销项。
    run_step("[19/20] static layer methods: no static methods in ctrl/service/dao",
             [sys.executable, str(static_methods_script), "--root", str(root)], root, env)

    # 进程级 dao 具名入口语句式命名：纯全量硬门禁，无基线 / 无销项分支。
    run_step("[20/20] dao statement naming: query/update/insert/delete/create (full)",
             [sys.executable, str(naming_script), "--root", str(root)], root, env)
    print("===== ALL CHECKS PASSED =====", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

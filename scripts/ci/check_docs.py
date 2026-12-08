#!/usr/bin/env python3
"""docs 信息架构门禁（change reorganize-docs-information-architecture 批 0）。

五项检查，对应 design.md 0.3：
  1. LAYOUT      —— 唯一总入口 docs/README.md + 5 类目录 + 每类 00-索引.md。
  2. FRONTMATTER —— 受管文档 SHALL 带 status/owner/token/updated，status 枚举合法。
  3. INDEX       —— 受管文档 SHALL 登记进最近一级索引或总入口。
  4. LEGACY      —— docs/legacy/ 冻结，只允许 docs_legacy_allowlist.txt 登记的条目。
  5. DEAD_LINK   —— 受管文档与改动过的存量文档里的本地链接 SHALL 可解析。

增量口径与 spotless / check_di_contract_coverage.py 一致：以 origin/main 为 ratchet，
叠加 docs_baseline.txt 快照兜底——本地 origin/main 可能与 HEAD 同步而 diff 为空，
纯 git 口径会让本批新增文件被误判为存量而绕过门禁。baseline 里的存量文件默认豁免，
一旦被改动、或不在 baseline 里（新增），即全面受检；baseline 与 legacy 清单均支持
STALE 销项，防止豁免清单变成永久后门。

跨平台约定：只用 pathlib / subprocess 列表形式，不经过 shell；外部命令一律列表。

用法：
    python scripts/ci/check_docs.py
    python scripts/ci/check_docs.py --root <仓库根>
    python scripts/ci/check_docs.py --generate-baseline
    python scripts/ci/check_docs.py --self-test
    python scripts/ci/check_docs.py --root <仓库根> --changed docs/topics/05-foo.md
"""
from __future__ import annotations

import argparse
import io
import re
import subprocess
import sys
import tempfile
from pathlib import Path

# 5 类目录（用户 2026-11-27 裁定）。
CLASSES = ("architecture", "runbooks", "topics", "cppToJava", "legacy")

STATUS_VALUES = {"current", "legacy", "deprecated"}
FM_REQUIRED = ("status", "owner", "token", "updated")

INDEX_NAME_RE = re.compile(r"^00-索引.*\.md$")
TOPIC_NAME_RE = re.compile(r"^\d{2}(?:\.\d+)*-.+\.md$")
ALLOWED_TOP_NAMES = {"README.md", "MIGRATION.md"}
LINK_RE = re.compile(r"\[[^\]]*\]\(([^)]+)\)")
EXTERNAL_PREFIXES = ("http://", "https://", "mailto:", "data:", "ftp://")

BASELINE_NAME = "docs_baseline.txt"
LEGACY_ALLOWLIST_NAME = "docs_legacy_allowlist.txt"

# 注入点标记：check_docs.py 被 check_all.py 调用、config.yaml 注入了本 change 的约束。
WIRING_MARKER = "docs-information-architecture"

# S1：ss 知识库「入口页 + 提示页」双轨收敛后必须存在的两个锚点。
SS_ENTRY_REL = "docs/cppToJava/servers/scene/00-索引.md"
SS_MIGRATION_REL = "docs/cppToJava/battle/SceneServerAnalysis/MIGRATION.md"
SS_MAIN_INDEX_NAME = "00-索引与术语对照.md"
SS_DETAILS_INDEX_NAME = "00-索引与写作约定.md"

BASELINE_HEADER = (
    "# docs 存量文档快照（批 0 生成）。每行一个相对路径（POSIX 分隔符）。\n"
    "# 快照内且未改动的文件按渐进口径豁免 front matter / 索引 / 命名检查；\n"
    "# 被改动或快照外的文件一律全面受检。条目对应文件已删除或移动时脚本报 STALE 并失败，\n"
    "# SHALL 同步销项（批 2 删除、批 3 归位时逐批处理）。\n"
)
LEGACY_HEADER = (
    "# docs/legacy/ 允许存在的文档清单（冻结基线）。\n"
    "# 仅登记此处条目的文件可留在 legacy/；未登记的新文件报 LEGACY_ADDED，\n"
    "# 已消失的条目报 STALE。批 2 迁入历史文档时 SHALL 同步登记，批 2 之后冻结。\n"
)


def read(path: Path) -> str:
    """按 UTF-8 读取文本，容忍存量文档的历史编码残留。"""
    return io.open(str(path), encoding="utf-8", errors="replace").read()


def to_posix(root: Path, path: Path) -> str:
    return path.relative_to(root).as_posix()


def repo_root() -> Path:
    """本脚本所在仓库根，用于读取 wiring 注入点（与 --root 的 fixture 无关）。"""
    return Path(__file__).resolve().parents[2]


def docs_md_files(root: Path) -> list[Path]:
    docs = root / "docs"
    if not docs.is_dir():
        return []
    return sorted(p for p in docs.rglob("*.md"))


def load_list(path: Path) -> set[str]:
    """读取快照 / 清单：忽略空行与 # 注释，取首个 # 之前的相对路径。"""
    result = set()
    if not path.is_file():
        return result
    for line in read(path).splitlines():
        item = line.split("#", 1)[0].strip()
        if item:
            result.add(item)
    return result


def parse_front_matter(text: str) -> dict[str, str] | None:
    """解析文件开头的 YAML front matter；缺失或格式不完整返回 None。"""
    lines = text.splitlines()
    if not lines or lines[0].strip() != "---":
        return None
    end = None
    for i in range(1, len(lines)):
        if lines[i].strip() == "---":
            end = i
            break
    if end is None:
        return None
    fields: dict[str, str] = {}
    for line in lines[1:end]:
        match = re.match(r"^([A-Za-z_][\w-]*)\s*:\s*(.*)$", line)
        if match:
            fields[match.group(1)] = match.group(2).strip().strip("\"'")
    return fields


def git_changed(root: Path) -> set[str]:
    """取相对 origin/main 变更的 docs/*.md，并补齐未跟踪与已暂存文件。"""
    changed: set[str] = set()
    commands = (
        ["git", "diff", "--name-only", "origin/main"],
        ["git", "diff", "--name-only", "--cached"],
        ["git", "ls-files", "--others", "--exclude-standard"],
    )
    for cmd in commands:
        try:
            result = subprocess.run(
                cmd, cwd=str(root), capture_output=True, text=True, check=False)
        except OSError:
            continue
        if result.returncode != 0:
            continue
        for line in result.stdout.splitlines():
            rel = line.strip().replace("\\", "/")
            if rel.startswith("docs/") and rel.endswith(".md"):
                changed.add(rel)
    return changed


def local_links(text: str):
    """产出 markdown 链接里的本地目标（去锚点、去标题、跳过外部协议）。"""
    for match in LINK_RE.finditer(text):
        target = match.group(1).strip()
        if target.startswith("<") and target.endswith(">"):
            target = target[1:-1].strip()
        target = target.split(" \"", 1)[0].strip()
        if target.startswith(EXTERNAL_PREFIXES):
            continue
        target = target.split("#", 1)[0].strip()
        if target:
            yield target


def link_exists(root: Path, source: Path, target: str) -> bool:
    """依次按「源文档同目录 / docs 根 / 仓库根」解析本地链接目标。"""
    docs = root / "docs"
    candidates = (
        (source.parent / target).resolve(),
        (docs / target.lstrip("/")).resolve(),
        (root / target.lstrip("/")).resolve(),
    )
    for candidate in candidates:
        if candidate.exists():
            return True
    return False


def is_index_or_readme(rel: str) -> bool:
    name = Path(rel).name
    return name == "README.md" or bool(INDEX_NAME_RE.match(name))


def is_registered(root: Path, rel: str) -> bool:
    """受管文档 SHALL 出现在最近一级 00-索引*.md 或 docs/README.md 里。"""
    docs = root / "docs"
    name = Path(rel).name
    candidates: list[Path] = []
    cur = (root / rel).parent
    while True:
        for item in sorted(cur.glob("*.md")):
            if INDEX_NAME_RE.match(item.name):
                candidates.append(item)
        if cur == docs or cur == docs.parent:
            break
        parent = cur.parent
        if parent == cur or not str(parent).startswith(str(docs)):
            break
        cur = parent
    candidates.append(docs / "README.md")
    for item in candidates:
        if not item.is_file():
            continue
        text = read(item)
        if name in text or rel in text or rel.replace("docs/", "", 1) in text:
            return True
    return False


def check_layout(root: Path) -> list[str]:
    """S1：唯一总入口 + 5 类目录 + 每类索引 + 总入口链接到每类索引。"""
    violations: list[str] = []
    docs = root / "docs"
    readme = docs / "README.md"
    if not readme.is_file():
        violations.append("LAYOUT_README_MISSING: docs/README.md SHALL exist")
        return violations
    readme_text = read(readme)
    for cls in CLASSES:
        directory = docs / cls
        if not directory.is_dir():
            violations.append("LAYOUT_CLASS_MISSING: docs/%s/ SHALL exist" % cls)
            continue
        indexes = [p for p in directory.glob("*.md") if INDEX_NAME_RE.match(p.name)]
        if not indexes:
            violations.append("LAYOUT_INDEX_MISSING: docs/%s/00-索引.md SHALL exist" % cls)
        if ("%s/00-索引.md" % cls) not in readme_text:
            violations.append("LAYOUT_INDEX_NOT_LINKED: docs/README.md SHALL link docs/%s/00-索引.md" % cls)
    return violations


def check_managed(root: Path, subject: set[str]) -> list[str]:
    """S2：受管文档的 front matter 与索引登记。"""
    violations: list[str] = []
    for rel in sorted(subject):
        path = root / rel
        if not path.is_file():
            continue
        fields = parse_front_matter(read(path))
        if fields is None:
            violations.append("FRONTMATTER_MISSING %s" % rel)
        else:
            for key in FM_REQUIRED:
                if key not in fields or not fields[key]:
                    violations.append("FRONTMATTER_FIELD %s missing=%s" % (rel, key))
            status = fields.get("status", "")
            if status and status not in STATUS_VALUES:
                violations.append("FRONTMATTER_STATUS %s status=%s" % (rel, status))
        if not is_index_or_readme(rel) and not is_registered(root, rel):
            violations.append("NOT_INDEXED %s" % rel)
    return violations


def check_naming(subject: set[str]) -> list[str]:
    """新增 / 改动文档的文件名 SHALL 符合 5 类命名约定；legacy 保留历史原名。"""
    violations: list[str] = []
    for rel in sorted(subject):
        if rel.startswith("docs/legacy/"):
            continue
        name = Path(rel).name
        if name in ALLOWED_TOP_NAMES or INDEX_NAME_RE.match(name) or TOPIC_NAME_RE.match(name):
            continue
        violations.append("NAMING %s SHALL be README.md / MIGRATION.md / 00-索引*.md / NN-*.md / XX.Y.Z-*.md" % rel)
    return violations


def check_legacy(root: Path, all_md: list[Path], legacy_allowed: set[str]) -> list[str]:
    """S3：legacy/ 冻结 + STALE 销项。"""
    violations: list[str] = []
    existing = {to_posix(root, p) for p in all_md}
    for rel in sorted(existing):
        if rel.startswith("docs/legacy/") and rel not in legacy_allowed:
            violations.append("LEGACY_ADDED %s" % rel)
    for rel in sorted(legacy_allowed):
        if rel not in existing:
            violations.append("STALE_LEGACY %s SHALL 从 docs_legacy_allowlist.txt 销项" % rel)
    return violations


def check_dead_links(root: Path, all_md: list[Path], baseline: set[str],
                     changed: set[str]) -> list[str]:
    """S3：受管文档与改动过的存量文档里的本地链接 SHALL 可解析。"""
    violations: list[str] = []
    for path in all_md:
        rel = to_posix(root, path)
        if rel in baseline and rel not in changed:
            continue
        text = read(path)
        for target in local_links(text):
            if not link_exists(root, path, target):
                violations.append("DEAD_LINK %s -> %s" % (rel, target))
    return violations


def check_stale_baseline(baseline: set[str], existing: set[str]) -> list[str]:
    """快照里已删除 / 移动的条目 SHALL 销项。"""
    violations = []
    for rel in sorted(baseline):
        if rel not in existing:
            violations.append("STALE_BASELINE %s SHALL 从 docs_baseline.txt 销项" % rel)
    return violations


def check_wiring() -> list[str]:
    """S4：规范 SHALL 至少有一处可执行注入点（check_all.py + config.yaml）。"""
    violations: list[str] = []
    root = repo_root()
    check_all = root / "scripts" / "ci" / "check_all.py"
    config = root / "openspec" / "config.yaml"
    if not check_all.is_file() or "check_docs" not in read(check_all):
        violations.append("WIRING_CHECK_ALL_MISSING: check_all.py SHALL 调用 check_docs.py")
    if not config.is_file() or WIRING_MARKER not in read(config):
        violations.append("WIRING_CONFIG_MISSING: openspec/config.yaml SHALL 注入 " + WIRING_MARKER)
    return violations


def check_ss_navigation(root: Path) -> list[str]:
    """S1：ss 单一导航入口与旧路径迁移提示页 SHALL 存在，入口页 SHALL 链接原地两级索引。"""
    violations: list[str] = []
    entry = root / SS_ENTRY_REL
    migration = root / SS_MIGRATION_REL
    if not entry.is_file():
        violations.append("SS_ENTRY_MISSING: " + SS_ENTRY_REL + " SHALL exist")
    else:
        text = read(entry)
        for name in (SS_MAIN_INDEX_NAME, SS_DETAILS_INDEX_NAME):
            if name not in text:
                violations.append("SS_ENTRY_NOT_LINKED %s -> %s" % (SS_ENTRY_REL, name))
    if not migration.is_file():
        violations.append("SS_MIGRATION_MISSING: " + SS_MIGRATION_REL + " SHALL exist")
    return violations


def scan(root: Path, baseline: set[str], legacy_allowed: set[str],
         explicit_changed: set[str] | None = None, skip_wiring: bool = False) -> list[str]:
    """执行一次完整扫描，返回违规清单。"""
    all_md = docs_md_files(root)
    existing = {to_posix(root, p) for p in all_md}
    changed = set(explicit_changed) if explicit_changed is not None else git_changed(root)
    subject = set(changed)
    for rel in existing:
        if rel not in baseline:
            subject.add(rel)
    # 已删除的存量文档仍会出现在 git diff 变更集里，但文件已不存在；命名与元数据
    # 检查 SHALL 只针对实际存在的文档（批 2 删除 20 篇时实测到的门禁缺陷）。
    subject = {r for r in subject
               if r.startswith("docs/") and r.endswith(".md") and (root / r).is_file()}

    violations: list[str] = []
    violations.extend(check_layout(root))
    violations.extend(check_managed(root, subject))
    violations.extend(check_naming(subject))
    violations.extend(check_legacy(root, all_md, legacy_allowed))
    violations.extend(check_dead_links(root, all_md, baseline, changed))
    violations.extend(check_stale_baseline(baseline, existing))
    if not skip_wiring:
        # wiring 与 ss 导航都是真实仓库级检查，fixture 自测（skip_wiring=True）跳过。
        violations.extend(check_wiring())
        violations.extend(check_ss_navigation(root))
    return violations


def write_list(path: Path, header: str, items: list[str]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    content = header + "".join(item + "\n" for item in items)
    io.open(str(path), "w", encoding="utf-8", newline="\n").write(content)


def generate_baseline(root: Path) -> int:
    """生成存量快照：只登记不带 front matter 的存量文档。"""
    items = []
    for path in docs_md_files(root):
        if parse_front_matter(read(path)) is None:
            items.append(to_posix(root, path))
    write_list(root / "scripts" / "ci" / BASELINE_NAME, BASELINE_HEADER, sorted(items))
    print("docs-baseline: generated=%d" % len(items))
    return 0


def build_fixture(tmp: Path) -> set[str]:
    """构造迷你 docs 树（5 类 + 索引 + 总入口），返回其 baseline 快照。"""
    docs = tmp / "docs"
    fm = "---\nstatus: current\nowner: lastwar-docs\ntoken: docs\nupdated: 2026-11-27\n---\n\n"
    paths: list[Path] = []
    readme = docs / "README.md"
    readme.parent.mkdir(parents=True, exist_ok=True)
    links = "\n".join("- [%s](%s/00-索引.md)" % (c, c) for c in CLASSES)
    readme.write_text(fm + "# Docs\n\n" + links + "\n", encoding="utf-8")
    paths.append(readme)
    for cls in CLASSES:
        directory = docs / cls
        directory.mkdir(parents=True, exist_ok=True)
        index = directory / "00-索引.md"
        index.write_text(fm + "# %s index\n\nSee [总入口](../README.md).\n" % cls, encoding="utf-8")
        paths.append(index)
    baseline = {to_posix(tmp, p) for p in paths}
    write_list(tmp / "scripts" / "ci" / BASELINE_NAME, BASELINE_HEADER, sorted(baseline))
    write_list(tmp / "scripts" / "ci" / LEGACY_ALLOWLIST_NAME, LEGACY_HEADER,
               ["docs/legacy/00-索引.md"])
    return baseline


def run_self_test() -> int:
    """0.5：四类违规 SHALL 各自 FAIL，恢复后 GREEN；另验证 wiring 注入点。

    fixture 扫描跳过 wiring（它读真实仓库），wiring 单独作为最后一个 CASE 校验。
    """
    results: list[tuple[str, bool, list[str]]] = []
    fm = "---\nstatus: current\nowner: lastwar-docs\ntoken: docs\nupdated: 2026-11-27\n---\n\n"
    with tempfile.TemporaryDirectory() as td:
        tmp = Path(td)
        baseline = build_fixture(tmp)
        legacy_allowed = {"docs/legacy/00-索引.md"}
        docs = tmp / "docs"

        clean = scan(tmp, baseline, legacy_allowed, set(), True)
        results.append(("BASELINE_GREEN", not clean, clean))

        # CASE 1：新增文档缺 front matter 且未登记索引。
        case1 = docs / "topics" / "05-新主题.md"
        case1.write_text("# 没有元数据\n", encoding="utf-8")
        v1 = scan(tmp, baseline, legacy_allowed, {"docs/topics/05-新主题.md"}, True)
        results.append(("FRONTMATTER_MISSING",
                        any(x.startswith("FRONTMATTER_MISSING") for x in v1)
                        and any(x.startswith("NOT_INDEXED") for x in v1), v1))
        case1.unlink()

        # CASE 2：改动 README 制造死链。
        readme = docs / "README.md"
        original = read(readme)
        readme.write_text(original + "\n[坏链接](architecture/MISSING_PAGE.md)\n", encoding="utf-8")
        v2 = scan(tmp, baseline, legacy_allowed, {"docs/README.md"}, True)
        results.append(("DEAD_LINK", any(x.startswith("DEAD_LINK") for x in v2), v2))
        readme.write_text(original, encoding="utf-8")

        # CASE 3：legacy/ 新增未登记文件。
        case3 = docs / "legacy" / "OLD_REPORT.md"
        case3.write_text(fm + "# old\n", encoding="utf-8")
        v3 = scan(tmp, baseline, legacy_allowed, {"docs/legacy/OLD_REPORT.md"}, True)
        results.append(("LEGACY_ADDED", any(x.startswith("LEGACY_ADDED") for x in v3), v3))
        case3.unlink()

        # CASE 4：带完整 front matter 但未登记索引。
        case4 = docs / "topics" / "06-未登记.md"
        case4.write_text(fm + "# not indexed\n", encoding="utf-8")
        v4 = scan(tmp, baseline, legacy_allowed, {"docs/topics/06-未登记.md"}, True)
        results.append(("NOT_INDEXED", any(x.startswith("NOT_INDEXED") for x in v4), v4))
        case4.unlink()

        restored = scan(tmp, baseline, legacy_allowed, set(), True)
        results.append(("RESTORED_GREEN", not restored, restored))

        # CASE 5：已删除的存量文档 SHALL NOT 触发 NAMING（批 2 联动修复）。
        v5 = scan(tmp, baseline, legacy_allowed,
                  {"docs/fileEncode/FILE_ENCODING.md"}, True)
        results.append(("DELETED_FILE_NO_NAMING",
                        not any(x.startswith("NAMING") for x in v5), v5))

        # CASE 6：XX.Y.Z 层级编号 SHALL 合规；非法命名 SHALL 报 NAMING。
        case6 = docs / "topics" / "06.1.1-层级编号.md"
        case6.write_text(fm + "# hierarchy\n", encoding="utf-8")
        v6 = scan(tmp, baseline, legacy_allowed,
                  {"docs/topics/06.1.1-层级编号.md"}, True)
        results.append(("HIERARCHY_NAMING_GREEN",
                        not any(x.startswith("NAMING") for x in v6), v6))
        case6.unlink()
        case7 = docs / "topics" / "1-非法编号.md"
        case7.write_text(fm + "# bad naming\n", encoding="utf-8")
        v7 = scan(tmp, baseline, legacy_allowed,
                  {"docs/topics/1-非法编号.md"}, True)
        results.append(("INVALID_NAMING_RED",
                        any(x.startswith("NAMING") for x in v7), v7))
        case7.unlink()

    wiring = check_wiring()
    results.append(("WIRING_INJECTIONS", not wiring, wiring))

    # S1：ss 入口页 / 提示页在真实仓库存在，且删除入口页能被拦下。
    ss_ok = check_ss_navigation(repo_root())
    results.append(("SS_NAVIGATION_OK", not ss_ok, ss_ok))
    with tempfile.TemporaryDirectory() as td2:
        broken = Path(td2)
        migration = broken / SS_MIGRATION_REL
        migration.parent.mkdir(parents=True, exist_ok=True)
        migration.write_text(fm + "# migration\n", encoding="utf-8")
        ss_broken = check_ss_navigation(broken)
    results.append(("SS_NAVIGATION_MISSING",
                    any(x.startswith("SS_ENTRY_MISSING") for x in ss_broken), ss_broken))

    failed = 0
    for name, ok, detail in results:
        print("SELFTEST %-24s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
            for line in detail[:6]:
                print("    " + line, file=sys.stderr)
    print("docs-self-test: cases=%d failed=%d" % (len(results), failed))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="docs 信息架构门禁（5 类 / 元数据 / 死链 / legacy 冻结）")
    parser.add_argument("--root", default=None, help="扫描根目录，默认取本脚本所在仓库根")
    parser.add_argument("--changed", action="append", default=None,
                        help="显式指定变更集（可重复），用于自测与离线扫描")
    parser.add_argument("--generate-baseline", action="store_true",
                        help="生成 docs_baseline.txt（仅登记不带 front matter 的存量文档）")
    parser.add_argument("--self-test", action="store_true", help="跑迷你 docs 树四类违规真红")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else repo_root()
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2
    if args.generate_baseline:
        return generate_baseline(root)
    if args.self_test:
        return run_self_test()

    ci_dir = root / "scripts" / "ci"
    baseline = load_list(ci_dir / BASELINE_NAME)
    legacy_allowed = load_list(ci_dir / LEGACY_ALLOWLIST_NAME)
    explicit = set(args.changed) if args.changed is not None else None
    # 真实运行（非 --changed 离线模式）先跑自测：四类违规真红 + wiring 注入点，
    # 保证门禁自身没被放松，check_all.py 一次调用即可覆盖两者。
    if explicit is None and run_self_test() != 0:
        return 1
    violations = scan(root, baseline, legacy_allowed, explicit)
    for line in violations:
        print("VIOLATION " + line, file=sys.stderr)
    print("docs: baseline=%d legacy_allowed=%d violations=%d" % (
        len(baseline), len(legacy_allowed), len(violations)))
    return 1 if violations else 0


if __name__ == "__main__":
    raise SystemExit(main())

#!/usr/bin/env bash
# 项目规则 CI 门禁：本地与 GitHub Actions 跑同一套检查。
# 用法：bash scripts/ci/check-all.sh
#
# 覆盖的规则：
#   - .codebuddy/rules/源码与配置文件编码规则.md（UTF-8 无 BOM）
#   - .codebuddy/rules/Java代码格式规范.md（spotless 增量门禁 / checkstyle 报告）
#   - .codebuddy/rules/BattleSession拆分开发规则.md 4.1 / 4.2（四层契约门禁测试）
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"

# Windows 本机默认 JAVA_HOME 指向 JDK11，而 pom.xml 固定 source/target=21；
# CI 上由 actions/setup-java 提供，此处仅在本机检测到 JDK21 时覆盖。
if [ -d /d/soft/green/jdk/konaJdk/21 ]; then
    export JAVA_HOME=/d/soft/green/jdk/konaJdk/21
    export PATH="$JAVA_HOME/bin:$PATH"
fi

JAVA_VER="$(java -version 2>&1 | head -1)"
echo "JDK: $JAVA_VER"
if ! printf '%s' "$JAVA_VER" | grep -Eq '"(2[1-9]|[3-9][0-9])\.'; then
    echo "ERROR: JDK 21+ required (pom.xml maven.compiler.source=21)" >&2
    exit 1
fi

PY="$(command -v python3 || command -v python || true)"
if [ -z "$PY" ]; then
    echo "ERROR: python3 / python not found" >&2
    exit 1
fi

echo "===== [1/4] encoding check: UTF-8 without BOM ====="
"$PY" scripts/ci/check_encoding.py --root "$ROOT"

# spotless 配了 ratchetFrom=origin/main，需要完整 git 历史；
# CI 侧由 actions/checkout 的 fetch-depth: 0 保证。
echo "===== [2/4] spotless:check (ratchetFrom=origin/main) ====="
mvn -q spotless:check

# 当前 pom 的 checkstyle 为 failOnViolation=false，只产出报告不阻断；
# 后续收紧后本步骤自动变成硬门禁，无需改脚本。
echo "===== [3/4] checkstyle:check (report only) ====="
mvn -q checkstyle:check

# *ContractTest 覆盖 9 个模块的 10 个四层 / 上下文契约门禁类（实测 54 例）。
# all-in-one 的 surefire 硬编码 skipTests=true，其 AllInOneLayerContractTest
# 不在此执行（已知陷阱）；failIfNoSpecifiedTests=false 让无匹配模块不报错。
echo "===== [4/4] layer contract gate tests ====="
mvn -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest='*ContractTest' test

echo "===== ALL CHECKS PASSED ====="

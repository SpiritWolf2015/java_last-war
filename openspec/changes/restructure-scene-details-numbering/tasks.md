# Tasks：统一 scene/details 文档层级编号（XX.Y.Z）

## 1. 实测与方案（已完成）

- [x] 1.1 实测 `scene/details/` 65 篇文档的编号重复情况（56 篇平铺 + 8 篇已层级）
- [x] 1.2 实测 527 处引用与 `check_docs.py:43` 命名正则只接受 `^\d{2}-`
- [x] 1.3 按现行 `XX.Y.Z` 规则设计 56 篇完整映射表（`renaming-map.txt`）与子模块分组
- [x] 1.4 新建 change 并写入 proposal / design / tasks / spec delta

## 2. 重命名与门禁

- [x] 2.1 用 Python 读取 `renaming-map.txt` 校验旧文件存在、新名无冲突，逐条 `git mv`
- [x] 2.2 修改 `scripts/ci/check_docs.py` 的 `TOPIC_NAME_RE` 为 `^\d{2}(?:\.\d+)*-.+\.md$`
- [x] 2.3 更新 `check_docs.py` 命名自测：层级编号真绿、非法命名（`1-foo.md` / `02x-foo.md`）真红

## 3. 引用与索引同步

- [x] 3.1 按映射表用 Python 按字节替换全库现行文件 527 处引用（排除归档 / 日志 / `__pycache__`）
- [x] 3.2 重映射 `scripts/ci/docs_baseline.txt` 64 条路径，条目数不变
- [x] 3.3 更新 `details/00-索引与写作约定.md`：索引条目按新名更新，层级命名规范追加「已全量执行」说明
- [x] 3.4 全库 grep 实证 56 个旧文件名在现行文件中零命中

## 4. 验证与提交

- [x] 4.1 `python scripts/ci/check_docs.py` → violations=0，命名自测通过
- [x] 4.2 `python scripts/ci/check_all.py` → 12 步全绿
- [x] 4.3 `openspec validate --changes --specs` → 通过
- [x] 4.4 `git status --short` 复核无 Java 源码改动，本地 commit（不 push）
- [x] 4.5 同步 delta 到主 spec 并归档 change

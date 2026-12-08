## ADDED Requirements

### Requirement: scene/details 文档 SHALL 使用 XX.Y.Z 层级编号

`docs/cppToJava/servers/scene/details/` 下的内容文档 SHALL 统一使用 `XX.Y.Z-模块名-主题.md`
层级编号（如 `02.3.1-Battle主循环-AI选英雄阶段随机延时与广播.md`）：`XX` 为主模块号、
`Y` 为子模块号、`Z` 为子模块内序号，层级深度 SHALL NOT 超过 3 段；同一主模块下
SHALL NOT 出现重复的平铺 `NN-` 编号；`00-索引与写作约定.md` 作为索引文件 SHALL 保持
`00-` 前缀；`check_docs.py` SHALL 接受层级编号且 SHALL NOT 放行非法命名。

#### Scenario: S5 details 层级编号全量执行且门禁真红

- **WHEN** 检查 `scene/details/` 下 64 篇内容文档的文件名，并跑 `check_docs.py --self-test` 与全量扫描
- **THEN** 每篇内容文档 SHALL 匹配 `^\d{2}(?:\.\d+)*-.+\.md$` 且同一主模块下无重复平铺编号，索引文件 SHALL 保持 `00-`，门禁 SHALL 对层级编号放行、对 `1-foo.md` 与 `02x-foo.md` 等非法命名报 `NAMING`，自测与扫描 SHALL 全绿

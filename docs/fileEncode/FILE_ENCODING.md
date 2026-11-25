# 文件编码说明

> **2026-11-25 现状说明（生效口径以本段为准，本文其余内容为早期形态记录，按只增不改保留）**
> 本工程已把运维脚本收敛为单一跨平台入口 `python scripts/lastwar.py <子命令>`，
> 覆盖 build / clean / clean-db / clean-logs / run / run-cluster / start / stop / restart /
> status / logs / test / check / format / docker / doctor / env-check / bench / version / help。
> 全部 `.bat` / `.ps1` / `.sh` 脚本与 `scripts/python/` 下历史一次性修复脚本已删除；
> 进程启动参数由 Picocli 4.7.7 解析（`--mode=ALL_IN_ONE|CLUSTER`、`--help`、`--version`）。
> 本文早期出现的 `scripts/cmd/start-*.bat`、`scripts/shell/start-all.sh`、`run_mvn_*.bat`
> 等命令均已失效；完整生效口径见 `README.md`、`CODEBUDDY.md` 与 `python scripts/lastwar.py --help`。


## 问题描述

Java项目中存在以下编码相关的问题：
1. 部分原始文件使用GBK编码，但在UTF-8环境中显示为乱码
2. VSCode等编辑器可能因为文件BOM标记或编码不匹配而显示乱码
3. 迁移过程中的文件可能因编码转换而出现问题

## 已采取的解决方案

1. **统一编码为UTF-8**
   - 所有Java源代码文件已转换为UTF-8编码
   - 所有脚本文件已转换为UTF-8编码
   - 所有配置文件已转换为UTF-8编码

2. **创建编码检测脚本**
   - `scripts/python/fix_all_project_encodings.py` - 检测并修复所有文件编码
   - `scripts/python/remove_bom.py` - 检查并移除BOM标记

## 建议的IDE配置

### VSCode

在项目根目录创建`.vscode/settings.json`文件：

```json
{
    "files.encoding": "utf8",
    "files.autoGuessEncoding": false,
    "files.eol": "\n"
}
```

或者在工作区设置（项目特定）：

1. 打开命令面板（Ctrl+Shift+P）
2. 输入"Open Workspace Settings"
3. 搜索"encoding"
4. 设置"Files: Encoding"为"UTF-8"

### IntelliJ IDEA

1. 打开Settings（Ctrl+Alt+S）
2. 选择"Editor > File Encodings"
3. 设置"Global Encoding"为"UTF-8"
4. 设置"Properties Files"为"UTF-8"
5. 勾选"Transparent native-to-ascii conversion"

## Windows注意事项

1. 记事本默认使用ANSI编码，保存时请选择"UTF-8"
2. Visual Studio 2010打开UTF-8文件时可能显示乱码，需要选择"高级保存选项"
3. 批处理脚本执行时使用`chcp 65001`设置活动代码页

## 检查文件编码

使用以下命令检查特定文件的编码：

1. Linux/Mac: `file -bi [文件名]`
2. Windows PowerShell: `Get-Content [文件名] | Select-String -Pattern "^[^\x00-\x7F]" | ForEach-Object { "$_" }`
3. Python: 
   ```python
   import chardet
   with open('文件名', 'rb') as f:
       data = f.read()
       print(chardet.detect(data))
   ```

## 常见问题解决方案

### 问题：文件在其他工具中显示为乱码

**解决方案**：
1. 确认文件实际编码（通常为GBK/GB2312或UTF-8）
2. 使用匹配的编码打开文件
3. 转换编码：`iconv -f GBK -t UTF-8 源文件 > 目标文件`
4. 在VSCode中使用"Reopen with Encoding"功能

### 问题：Git提交时显示乱码

**解决方案**：
1. 设置Git全局编码：`git config --global core.quotepath false`
2. 设置Git提交编码：`git config --global i18n.commitencoding utf-8`
3. 使用`.gitattributes`文件指定特定文件编码

## 项目编码规范

为避免未来编码问题，项目应遵循以下规范：

1. 所有源代码文件使用UTF-8编码
2. 所有配置文件使用UTF-8编码
3. 所有注释使用英文或正确的UTF-8中文
4. 不在文件中使用BOM标记
5. 构建工具明确指定编码为UTF-8

## 紧急修复

如果遇到文件编码问题，可以运行以下脚本：

```bash
# 修复所有文件编码
python scripts/python/fix_all_project_encodings.py

# 检查并移除BOM
python scripts/python/remove_bom.py
```
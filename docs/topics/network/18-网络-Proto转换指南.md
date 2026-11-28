---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

# Proto文件转换指南

## 概述

本文档提供了处理从C++服务器(CppServer/ThirdFunc/ProtoFile/*.proto)复制的proto文件的完整解决方案，确保这些文件能够正确用于Java项目。

## 当前问题

1. **包名不统一**：C++的proto文件使用简短的包名（如`GCToCS`），而Java项目需要完整的包名（如`com.gzc.just.play.last.war.protobuf.gc`）
2. **枚举名称不一致**：一些文件使用`MsgNum`，另一些使用`MsgID`
3. **手动转换效率低**：手动修改每个文件容易出错，耗时较长

## 解决方案

### 方案一：使用Python脚本自动化转换（推荐）

已提供`proto-converter.py`脚本，可以批量转换所有proto文件：

```bash
# 进入proto目录
cd java_last-war/common/src/main/proto

# 运行转换脚本
python proto-converter.py cpp java_last-war

# 或者在Windows上运行批处理脚本
convert-proto.bat
```

### 方案二：手动模板替换

如果需要手动处理，可以按照以下步骤：

1. **统一包名**：将C++的`package XXX;`替换为`package com.gzc.just.play.last.war.protobuf.xxx;`
   - `GCToCS` -> `com.gzc.just.play.last.war.protobuf.gc`
   - `GSToGC` -> `com.gzc.just.play.last.war.protobuf.gs`
   - 其他以此类推

2. **统一枚举名**：
   - 所有文件统一使用`MsgNum`或`MsgID`，推荐使用`MsgNum`
   - 修改`enum MsgID`为`enum MsgNum`，或反之

3. **检查消息结构**：确保所有字段类型和消息结构保持一致

### 方案三：保留原始文件结构

如果希望保留原始文件结构，可以：

1. 将原始C++ proto文件保留在`cpp`子目录中
2. 为Java项目创建对应的Java版本proto文件
3. 在构建过程中根据目标平台选择不同的proto文件

## 文件处理流程

### 自动化流程

1. 运行`convert-proto.bat`脚本
2. 脚本会自动：
   - 识别所有需要转换的proto文件
   - 应用包名映射
   - 应用枚举名称映射
   - 保持消息结构不变
   - 输出到Java proto目录

### 手动验证清单

转换完成后，请验证：

1. 所有文件都有正确的包名
2. 所有枚举名称一致
3. 消息结构未损坏
4. Java编译无错误

## 常见问题

### Q: 转换后编译失败
A: 检查以下项目：
- 包名是否正确
- 枚举名称是否一致
- 语法是否正确（花括号匹配等）

### Q: 消息字段类型错误
A: 检查原始C++ proto文件，确保类型映射正确：
- `optional` 在Java中也是`optional`
- `repeated` 在Java中也是`repeated`
- 枚举类型在Java中需要完整包名

### Q: 如何处理大量文件
A: 使用提供的批量转换脚本，避免手动操作

## 最佳实践

1. **定期同步**：当C++ proto文件更新时，同步更新Java版本
2. **版本控制**：将proto文件纳入版本控制，跟踪变更
3. **自动化测试**：添加CI/CD检查，确保proto文件格式正确
4. **文档更新**：更新proto文件变更文档，方便团队协作

## 总结

使用提供的自动化脚本可以大大简化proto文件的转换过程，减少错误，提高效率。推荐使用方案一进行批量转换，然后对有特殊需求的文件进行微调。
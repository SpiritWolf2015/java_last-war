# 修复proto包名 - 为每个文件创建独立的子包
import os
import re

# 从原始C++ proto目录读取
source_dir = "../../ThirdFunc/ProtoFile"

# 获取当前目录中的proto文件列表
current_files = [f for f in os.listdir(".") if f.endswith(".proto")]

for filename in current_files:
    # 从文件名中提取模块前缀和文件名
    if "To" in filename:
        module_prefix = filename.split("To")[0].lower()
        file_name = filename.replace(".proto", "")
    else:
        module_prefix = filename.lower().replace(".proto", "")
        file_name = filename.replace(".proto", "")
    
    # 读取原始C++ proto文件
    source_file = os.path.join(source_dir, filename)
    if not os.path.exists(source_file):
        print(f"Warning: {source_file} not found, skipping")
        continue
        
    with open(source_file, 'r', encoding='utf-8') as f:
        content = f.read()
    
    # 构建独立包名：module.filename
    new_package = f'package com.gzc.just.play.last.war.protobuf.{module_prefix}.{file_name};'
    
    # 替换包名
    content = re.sub(r'^package\s+.*;', new_package, content, flags=re.MULTILINE)
    
    # 确保有syntax声明
    if content.startswith('syntax') is False:
        content = 'syntax = "proto2";\n\n' + content
    
    # 移除所有default值，避免protoc编译错误
    content = re.sub(r'\s*\[default\s*=\s*[^\]]+\]', '', content)
    
    # 确保文件以换行符结尾
    if not content.endswith('\n'):
        content += '\n'
    
    # 写入处理后的内容
    with open(filename, 'w', encoding='utf-8') as f:
        f.write(content)
    
    print(f"Processed {filename} -> package: {new_package}")

print("All proto files have been fixed with independent sub-packages!")
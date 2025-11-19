# 恢复default值，但将其转换为整数形式以保持可读性和兼容性
import os
import re

# 获取当前目录中的所有proto文件
for filename in os.listdir("."):
    if not filename.endswith(".proto"):
        continue
    
    # 读取文件内容
    with open(filename, 'r', encoding='utf-8') as f:
        content = f.read()
    
    # 收集所有enum值定义
    enum_values = {}
    
    # 提取enum名称和值
    enum_matches = re.findall(r'enum\s+(\w+)\s*\{([^}]+)\}', content, re.DOTALL)
    for enum_name, enum_body in enum_matches:
        # 提取enum中的所有名称和值
        value_matches = re.findall(r'(\w+)\s*=\s*(\d+)', enum_body)
        for value_name, value_num in value_matches:
            enum_values[value_name] = value_num
    
    # 从原始C++ proto文件中读取原始default值
    source_file = f"../../ThirdFunc/ProtoFile/{filename}"
    if os.path.exists(source_file):
        with open(source_file, 'r', encoding='utf-8') as f:
            original_content = f.read()
        
        # 查找所有optional字段及其default值
        original_defaults = re.findall(r'optional\s+\w+\s+(\w+)\s*=\s*\d+\s*\[default\s*=\s*(\w+)\]', original_content)
        
        # 恢复default值，但使用整数而不是枚举名
        for field_name, default_enum in original_defaults:
            if default_enum in enum_values:
                # 替换当前文件中对应字段的定义
                pattern = rf'(optional\s+\w+\s+{field_name}\s*=\s*\d+)(;?)'
                replacement = rf'\1 [default = {enum_values[default_enum}];\2'
                content = re.sub(pattern, replacement, content)
    
    # 写回文件
    with open(filename, 'w', encoding='utf-8') as f:
        f.write(content)
    
    print(f"Restored default values in {filename}")

print("All default values restored as integers for better compatibility!")
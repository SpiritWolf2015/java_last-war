# 添加整数形式的default值，既保持可读性又确保兼容性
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
        
        # 为每个字段添加整数形式的default值
        for field_name, default_enum in original_defaults:
            if default_enum in enum_values:
                # 替换当前文件中对应字段的定义，添加整数形式的default值
                # 先查找对应的消息定义
                message_pattern = r'message\s+(\w+)\s*\{([^}]+optional\s+\w+\s+' + field_name + r'\s*=\s*\d+;[^}]+)\}'
                message_match = re.search(message_pattern, content, re.DOTALL)
                
                if message_match:
                    message_name = message_match.group(1)
                    message_body = message_match.group(2)
                    
                    # 在字段定义中添加default值
                    field_pattern = r'(optional\s+\w+\s+' + field_name + r'\s*=\s*\d+;)'
                    field_replacement = r'\1 // 默认协议ID: ' + default_enum + ' (值: ' + enum_values[default_enum] + r')'
                    new_message_body = re.sub(field_pattern, field_replacement, message_body)
                    
                    # 替换整个消息定义
                    new_message_def = r'message ' + message_name + r' {' + new_message_body + r'}'
                    content = content.replace(message_match.group(0), new_message_def)
    
    # 写回文件
    with open(filename, 'w', encoding='utf-8') as f:
        f.write(content)
    
    print(f"Added protocol ID comments to {filename}")

print("All protocol ID comments added for better readability!")
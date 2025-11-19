# 移除default值，但添加注释来标识协议ID
import os
import re

# 获取当前目录中的所有proto文件
for filename in os.listdir("."):
    if not filename.endswith(".proto"):
        continue
    
    # 读取文件内容
    with open(filename, 'r', encoding='utf-8') as f:
        content = f.read()
    
    # 从原始C++ proto文件中读取内容
    source_file = f"e:/learn/projects/cpp/lastWar/Server_2015021/ThirdFunc/ProtoFile/{filename}"
    if not os.path.exists(source_file):
        print(f"Warning: {source_file} not found, skipping")
        continue
        
    try:
        with open(source_file, 'r', encoding='gbk') as f:
            original_content = f.read()
    except UnicodeDecodeError:
        try:
            with open(source_file, 'r', encoding='utf-8') as f:
                original_content = f.read()
        except UnicodeDecodeError:
            print(f"Error: Could not decode {source_file}, skipping")
            continue
    
    # 移除所有default值
    content = re.sub(r'\s*\[default\s*=\s*[^\]]+\]', '', content)
    
    # 查找所有消息定义和对应的default值
    message_matches = re.findall(r'message\s+(\w+)\s*\{([^}]+)\}', original_content, re.DOTALL)
    for message_name, message_body in message_matches:
        # 查找该消息中的第一个msgnum字段的default值
        msgnum_match = re.search(r'optional\s+\w+\s+msgnum\s*=\s*1\s*\[default\s*=\s*(\w+)\]', message_body)
        if msgnum_match:
            default_enum = msgnum_match.group(1)
            
            # 在当前文件中找到对应的消息定义
            current_message_pattern = r'message\s+' + message_name + r'\s*\{([^}]+optional\s+\w+\s+msgnum\s*=\s*1;)'
            current_message_match = re.search(current_message_pattern, content, re.DOTALL)
            
            if current_message_match:
                # 添加注释
                original_field = current_message_match.group(1)
                new_field = original_field + ' // 协议ID: ' + default_enum
                content = content.replace(original_field, new_field)
    
    # 写入处理后的内容
    with open(filename, 'w', encoding='utf-8') as f:
        f.write(content)
    
    print(f"Added protocol ID comments to {filename}")

print("All proto files updated with protocol ID comments instead of default values!")
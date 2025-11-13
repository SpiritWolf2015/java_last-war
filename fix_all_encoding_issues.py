import os
import re
import sys
from pathlib import Path

def find_java_files(root_dir):
    """查找所有Java文件"""
    java_files = []
    for root, dirs, files in os.walk(root_dir):
        for file in files:
            if file.endswith('.java'):
                java_files.append(os.path.join(root, file))
    return java_files

def detect_encoding(file_path):
    """检测文件编码"""
    encodings = ['utf-8', 'gbk', 'gb2312', 'big5', 'latin1', 'cp1252']
    
    for encoding in encodings:
        try:
            with open(file_path, 'r', encoding=encoding) as f:
                f.read()
            return encoding
        except UnicodeDecodeError:
            continue
    return None

def fix_java_file(file_path):
    """修复Java文件的编码和导入问题"""
    print(f"Processing file: {file_path}")
    
    # 检测文件编码
    encoding = detect_encoding(file_path)
    if encoding is None:
        print(f"  Could not detect encoding for {file_path}")
        return False
    
    try:
        # 读取原始内容
        with open(file_path, 'r', encoding=encoding) as f:
            content = f.read()
        
        # 检测非UTF-8字符并处理
        lines = content.split('\n')
        fixed_lines = []
        in_imports = False
        imports_end = False
        
        for line in lines:
            # 检查行是否包含非ASCII字符
            try:
                line.encode('utf-8')
                # 如果可以编码为UTF-8，保留该行
                fixed_lines.append(line)
            except UnicodeEncodeError:
                # 如果不能编码为UTF-8，删除该行（很可能是非UTF-8的中文注释）
                print(f"    Removing non-UTF-8 line: {repr(line[:50])}")
                continue
        
        # 修复导入问题
        content = '\n'.join(fixed_lines)
        
        # 修复包名，从 com.lastwar 改为 com.gzc.just.play.last.war
        content = re.sub(r'package\s+com\.lastwar\.', 'package com.gzc.just.play.last.war.', content)
        content = re.sub(r'import\s+com\.lastwar\.', 'import com.gzc.just.play.last.war.', content)
        
        # 尝试修复缺失的导入
        if 'MessageConstants' in content and 'MessageConstants' not in content.split('import'):
            content = content.replace('package ', 'package \nimport com.gzc.just.play.last.war.common.MessageConstants;\n')
            print(f"  Added MessageConstants import")
        
        # 写回文件，使用UTF-8编码
        with open(file_path, 'w', encoding='utf-8') as f:
            f.write(content)
        
        print(f"  Fixed encoding and imports to UTF-8")
        return True
        
    except Exception as e:
        print(f"  Error fixing {file_path}: {e}")
        return False

def create_missing_constants():
    """创建缺失的常量类"""
    # 检查是否需要创建MessageConstants类
    constants_file = "common/src/main/java/com/gzc/just/play/last/war/common/MessageConstants.java"
    
    if not os.path.exists(constants_file):
        print(f"Creating missing MessageConstants.java file")
        os.makedirs(os.path.dirname(constants_file), exist_ok=True)
        
        with open(constants_file, 'w', encoding='utf-8') as f:
            f.write("""
package com.gzc.just.play.last.war.common;

/**
 * 消息常量定义
 * TODO: 根据实际需要完善
 */
public class MessageConstants {
    // 请求消息类型
    public static final int MSG_TYPE_LOGIN_REQUEST = 1001;
    public static final int MSG_TYPE_LOGOUT_REQUEST = 1002;
    
    // 响应消息类型
    public static final int MSG_TYPE_LOGIN_RESPONSE = 2001;
    public static final int MSG_TYPE_LOGOUT_RESPONSE = 2002;
    
    // 其他消息类型
    public static final int MSG_TYPE_HEARTBEAT = 3001;
    
    // TODO: 添加更多消息常量
}
""")
        
        print(f"  Created MessageConstants.java file")
        return True
    
    return False

def main():
    root_dir = os.path.dirname(os.path.abspath(__file__))
    print(f"Scanning directory: {root_dir}")
    
    # 先创建缺失的常量类
    create_missing_constants()
    
    # 获取所有Java文件
    java_files = find_java_files(root_dir)
    print(f"Found {len(java_files)} Java files")
    
    fixed_count = 0
    error_count = 0
    
    for java_file in java_files:
        if fix_java_file(java_file):
            fixed_count += 1
        else:
            error_count += 1
    
    print(f"\nSummary:")
    print(f"  Total files: {len(java_files)}")
    print(f"  Fixed files: {fixed_count}")
    print(f"  Error files: {error_count}")

if __name__ == "__main__":
    main()
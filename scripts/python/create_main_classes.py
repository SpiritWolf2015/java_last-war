import os

root = os.path.dirname(os.path.abspath(__file__))

# 定义需要创建主类的模块
modules = [
    ("scene-server", "com.gzc.just.play.last.war.sceneserver", "SceneServerApplication"),
    ("central-server", "com.gzc.just.play.last.war.centralserver", "CentralServerApplication"),
    ("balance-server", "com.gzc.just.play.last.war.balanceserver", "BalanceServerApplication"),
    ("login-server", "com.gzc.just.play.last.war.loginserver", "LoginServerApplication"),
]

template = """package {package};

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {class_name}
 * {desc}
 */
public class {class_name} {{
    private static final Logger LOGGER = LoggerFactory.getLogger({class_name}.class);

    public static void main(String[] args) {{
        LOGGER.info("Starting {desc}...");
        LOGGER.info("{desc} started successfully (manual main)");
    }}
}}
"""

for module, package, class_name in modules:
    package_path = package.replace(".", "/")
    dir_path = os.path.join(root, module, "src", "main", "java", package_path)
    os.makedirs(dir_path, exist_ok=True)

    file_path = os.path.join(dir_path, f"{class_name}.java")
    desc = class_name.replace("Application", " Application")

    with open(file_path, 'w', encoding='utf-8') as f:
        f.write(template.format(package=package, class_name=class_name, desc=desc))

    print(f"created: {file_path}")

print("all main classes created")

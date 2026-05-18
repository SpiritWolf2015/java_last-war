# Windows 环境编译指南

> **文档版本**: v1.0  
> **创建日期**: 2026-05-18  
> **适用平台**: Windows (Visual Studio 2010)  
> **适用项目**: LastWar Server 2015021 (C++ SceneServer 及配套服务器)

---

## 目录

1. [项目概述](#1-项目概述)
2. [系统要求](#2-系统要求)
3. [项目结构分析](#3-项目结构分析)
4. [Windows 编译环境搭建](#4-windows-编译环境搭建)
5. [依赖库详细说明](#5-依赖库详细说明)
6. [编译步骤](#6-编译步骤)
7. [常见问题排查](#7-常见问题排查)
8. [附录](#8-附录)
9. [总结](#9-总结)

---

## 1. 项目概述

### 1.1 工程简介

本项目是一款多人在线战斗游戏的服务器集群，包含以下核心服务器组件：

| 服务器组件 | 功能描述 | 输出类型 |
|-----------|---------|---------|
| **BalanceServer** | 负载均衡服务器 | 可执行文件 (.exe) |
| **GateServer** | 网关服务器 (GSKernel + GSConsole) | 动态库 (.dll) + 控制台 |
| **CentralServer** | 中央服务器 (CSBattleMgr + CSKernel + CSUserMgr) | 可执行文件 (.exe) |
| **SceneServer** | 场景服务器 (SSBattleMgr + SSKernel + SSUserMgr) | 可执行文件 (.exe) |
| **LoginServer** | 登录服务器 | 可执行文件 (.exe) |
| **LogServer** | 日志服务器 | 可执行文件 (.exe) |
| **ELogging** | 公共日志库 | 动态库 (.dll) |

### 1.2 技术栈

- **编程语言**: C++11
- **构建系统**: Visual Studio 2010 (Format Version 11.00)
- **编译器**: MSVC 10.0 (Visual Studio 2010)
- **核心依赖**:
  - Boost (异步I/O、智能指针、线程库)
  - Protocol Buffers (网络通信协议)
  - MySQL Connector/C (数据库访问)
  - LuaPlus (脚本系统)
  - ZeroC Ice (分布式RPC框架)
  - hiredis (Redis客户端)
  - libcurl (HTTP客户端)
  - OpenSSL (加密通信)
  - tcmalloc (内存分配优化)

---

## 2. 系统要求

### 2.1 Windows 环境

| 组件 | 要求 | 推荐 |
|-----|------|------|
| **操作系统** | Windows 7 SP1+ | Windows Server 2012 R2 / Windows 10 |
| **Visual Studio** | VS 2010 Professional+ | VS 2010 SP1 Reloaded |
| **Windows SDK** | 7.1+ | 8.1 |
| **CMake** | 2.8+ (可选，用于跨平台构建) | 3.10+ |
| **Python** | 2.7.x (Protobuf 代码生成) | 2.7.18 |
| **磁盘空间** | 10 GB (源码+编译输出+依赖) | 20 GB |
| **内存** | 4 GB | 8 GB+ |

---

## 3. 项目结构分析

### 3.1 目录结构

```
C:\lastWar\Server_2015021\
├── AllServer.sln              # Visual Studio 2010 解决方案文件
├── AllServer.suo              # 解决方案用户选项
├── Bin\                       # 编译输出目录
│   ├── Win32\Debug\
│   ├── Win32\Release\
│   ├── x64\Debug\
│   └── x64\Release\
├── BalanceServer\             # 负载均衡服务器
│   └── BalanceServer\
│       ├── BalanceServer.vcxproj
│       └── *.cpp / *.h
├── CentralServer\             # 中央服务器
│   ├── CSBattleMgr\          # 战斗管理器 (输出: CSBattleMgr.exe)
│   ├── CSKernel\             # 内核模块
│   ├── CSUserMgr\            # 用户管理
│   └── CSConsole\            # 控制台
├── GateServer\                # 网关服务器
│   ├── GSKernel\             # 网关内核 (输出: GSKernel.dll)
│   └── GSConsole\            # 控制台
├── SceneServer\               # 场景服务器
│   ├── SSBattleMgr\          # 战斗管理器 (输出: SSBattleMgr.exe)
│   │   ├── SSBattle.h/cpp
│   │   ├── SSBattle_*.cpp    # 功能模块拆分
│   │   ├── SSBTree*.cpp      # 行为树AI
│   │   ├── SSSkill*.cpp      # 技能系统
│   │   └── CSSight*.cpp      # 视野系统
│   ├── SSKernel\             # 内核模块
│   ├── SSUserMgr\            # 用户管理
│   └── SSConsole\            # 控制台
├── LoginServer\               # 登录服务器
│   └── LoginServer\
│       └── LoginServer.vcxproj
├── LogServer\                 # 日志服务器
│   └── LogServer\
│       └── LogServer.vcxproj
├── ELogging\                  # 公共日志库
│   └── ELogging\
│       └── ELogging.vcxproj
├── CommonCPlus\              # 公共C++库
│   └── CommonCPlus\
│       ├── Boost\            # Boost头文件
│       ├── LuaPlus\          # LuaPlus封装
│       └── *.h / *.cpp
├── Share\                     # 共享代码
│   └── Net\                  # 网络模块
│       ├── ICliSession.cpp
│       ├── IMsgHandle.cpp
│       ├── INetSession.cpp
│       └── INetSessionMgr.cpp
├── ThirdFunc\                 # 第三方库
│   ├── LuaPlus\              # Lua 5.1 + LuaPlus
│   ├── MsgLists\             # Protobuf 消息定义
│   │   ├── *.proto           # 协议定义文件
│   │   └── *.pb.cc / *.pb.h # 生成的C++代码
│   ├── ProtoFile\            # Protobuf 定义文件
│   ├── curl-7.38.0\         # libcurl (HTTP客户端)
│   ├── openssl-1.0.2-beta3\ # OpenSSL (加密)
│   ├── libssh2-1.4.3\       # libssh2 (SSH客户端)
│   ├── google\               # Google库 (Protobuf)
│   ├── gperftools-2.2.1\    # tcmalloc (内存优化)
│   ├── Google-Breakpad-master\ # 崩溃转储
│   ├── libevent\             # libevent (异步事件)
│   ├── json\                 # JSON解析
│   ├── tinyxml\              # XML解析
│   └── tbb\                  # Intel TBB (线程构建块)
├── UCore\                    # 核心库
│   └── include\
│       └── base\             # 基础库头文件
├── Document\                  # 项目文档
├── Client2015021\            # 客户端相关
├── Robot\                    # 机器人模拟
├── RemoteConsole\            # 远程控制台
├── rebuilddb.bat              # 数据库重建脚本
├── start.bat                  # 启动脚本
├── close.bat                  # 关闭脚本
└── target\                    # Java移植目标代码
    └── java_last-war\
```

### 3.2 解决方案配置

**解决方案文件**: `AllServer.sln` (Visual Studio 2010)

**支持的平台和配置**:

| 平台 | 配置 | 说明 |
|-----|------|------|
| Win32 | Debug | 32位调试版本 |
| Win32 | Release | 32位发布版本 |
| x64 | Debug | 64位调试版本 |
| x64 | Release | 64位发布版本 |

**项目依赖关系**:

```
所有项目 → ELogging (公共日志库)
```

---

## 4. Windows 编译环境搭建

### 4.1 安装 Visual Studio 2010

1. **下载 Visual Studio 2010 Professional SP1**:
   - 推荐使用 Visual Studio 2010 SP1 Reloaded (集成SP1)
   - 下载地址: [MSDN Subscriber Downloads](https://msdn.microsoft.com/subscriptions/) (需要订阅)

2. **安装步骤**:
   ```
   1. 运行 setup.exe
   2. 选择 "安装 Visual Studio 2010"
   3. 选择自定义安装
   4. 确保勾选以下组件:
      - Visual C++ (必需)
      - Visual C# (可选，用于工具开发)
      - .NET Framework 4.0 (必需)
   5. 完成安装
   ```

3. **安装 SP1 (如果安装的是原版)**:
   - 下载: [VS2010 SP1](https://www.microsoft.com/download/details.aspx?id=23656)
   - 安装后重启系统

### 4.2 安装 Windows SDK

1. **下载 Windows SDK 7.1**:
   - 下载地址: [Windows SDK 7.1](https://www.microsoft.com/download/details.aspx?id=8279)

2. **安装步骤**:
   ```
   1. 运行 setup.exe
   2. 选择 "Install the Windows SDK"
   3. 确保勾选:
      - Windows Headers and Libraries
      - Visual C++ Compilers
      - Windows Debugging Tools
   4. 完成安装
   ```

### 4.3 安装 Python 2.7

> **注意**: Protobuf 2.x 需要 Python 2.7 生成 C++ 代码

1. **下载 Python 2.7.18**:
   - 下载地址: [Python 2.7.18](https://www.python.org/downloads/release/python-2718/)
   - 选择 `Windows x86 MSI installer` (32位) 或 `Windows x86-64 MSI installer` (64位)

2. **安装步骤**:
   ```
   1. 运行安装程序
   2. 勾选 "Add Python to PATH"
   3. 选择 "Install for all users"
   4. 完成安装
   5. 验证: 打开命令提示符，输入 `python --version`
   ```

### 4.4 安装 CMake (可选)

1. **下载 CMake 3.10+**:
   - 下载地址: [CMake Download](https://cmake.org/download/)
   - 选择 `Windows win64-x64 Installer`

2. **安装步骤**:
   ```
   1. 运行安装程序
   2. 勾选 "Add CMake to the system PATH"
   3. 完成安装
   4. 验证: 打开命令提示符，输入 `cmake --version`
   ```

### 4.5 配置项目

1. **打开解决方案**:
   ```
   1. 启动 Visual Studio 2010
   2. 文件 → 打开 → 项目/解决方案
   3. 选择 C:\lastWar\Server_2015021\AllServer.sln
   ```

2. **检查项目配置**:
   ```
   1. 右键解决方案 → 属性
   2. 配置属性 → 配置
   3. 确保所选配置和平台正确:
      - 活动解决方案配置: Debug 或 Release
      - 活动解决方案平台: Win32 或 x64
   ```

3. **设置环境变量** (Linux交叉编译或CMake构建需要):
   ```
   1. 控制面板 → 系统和安全 → 系统 → 高级系统设置
   2. 环境变量 → 系统变量 → 新建
   3. 变量名: ServerRoot
   4. 变量值: C:\lastWar\Server_2015021
   5. 再次新建
   6. 变量名: Platform
   7. 变量值: x64 (或 Win32)
   8. 再次新建
   9. 变量名: Configuration
   10. 变量值: Debug (或 Release)
   ```

### 4.6 还原 NuGet 包 (如果有)

本项目未使用 NuGet，跳过此步骤。

### 4.7 编译第三方库

部分第三方库需要预先编译：

#### 4.7.1 编译 Protobuf 2.x

1. **下载 Protobuf 2.6.1**:
   ```
   https://github.com/protocolbuffers/protobuf/releases/tag/v2.6.1
   ```

2. **编译步骤**:
   ```
   1. 解压 protobuf-2.6.1.tar.gz
   2. 打开 VS2010 命令提示符 (开始菜单 → Microsoft Visual Studio 2010 → Visual Studio Tools)
   3. 切换到 protobuf-2.6.1\vsprojects
   4. 执行: msbuild protobuf.sln /p:Configuration=Debug;Platform=Win32
   5. 执行: msbuild protobuf.sln /p:Configuration=Release;Platform=Win32
   ```

3. **输出文件**:
   - `libprotobuf.lib` (Release)
   - `libprotobuf-debug.lib` (Debug)
   - `protoc.exe` (编译器)

#### 4.7.2 编译 Boost 1.55+

1. **下载 Boost 1.55**:
   ```
   https://sourceforge.net/projects/boost/files/boost/1.55.0/
   ```

2. **编译步骤**:
   ```
   1. 解压 boost_1_55_0.zip
   2. 打开 VS2010 命令提示符
   3. 切换到 boost_1_55_0
   4. 执行: bootstrap.bat
   5. 执行: b2.exe link=static runtime-link=shared threading=multi variant=debug,release
   ```

3. **输出文件**:
   - `stage\lib\*.lib` (静态库)

#### 4.7.3 编译 MySQL Connector/C 6.1

1. **下载 MySQL Connector/C 6.1.11**:
   ```
   https://downloads.mysql.com/archives/c-c/
   ```

2. **使用预编译包**:
   - 下载 `mysql-connector-c-6.1.11-win32.zip`
   - 解压后包含 `lib\libmysql.lib` 和 `lib\libmysql.dll`

### 4.8 编译项目

1. **编译整个解决方案**:
   ```
   1. 打开 AllServer.sln
   2. 生成 → 生成解决方案 (F7)
   3. 或: 右键解决方案 → 生成解决方案
   ```

2. **编译单个项目**:
   ```
   1. 在解决方案资源管理器中右键项目
   2. 选择 "生成"
   ```

3. **编译输出**:
   - 输出路径: `C:\lastWar\Server_2015021\Bin\${Platform}\${Configuration}\`
   - 例如: `C:\lastWar\Server_2015021\Bin\x64\Debug\`

---

## 5. 依赖库详细说明

### 5.1 Boost (1.55+)

**用途**: 提供异步I/O、智能指针、线程库、正则表达式等

**关键组件**:
- `boost::asio`: 异步I/O库 (网络通信)
- `boost::shared_ptr`: 智能指针
- `boost::thread`: 线程库
- `boost::filesystem`: 文件系统操作
- `boost::chrono`: 时间库
- `boost::atomic`: 原子操作
- `boost::date_time`: 日期时间处理

**项目中的路径**:
- 头文件: `CommonCPlus/CommonCPlus/Boost`
- 库文件: 需自行编译并配置

### 5.2 Protocol Buffers (2.6.1)

**用途**: 网络通信协议序列化/反序列化

**关键文件**:
- `ThirdFunc/MsgLists/*.proto`: 协议定义文件
- `ThirdFunc/MsgLists/*.pb.cc`: 生成的C++代码
- `ThirdFunc/google/protobuf`: Protobuf库

**消息列表**:
- `CSToSS.proto`: Client -> SceneServer
- `GCToSS.proto`: GameClient -> SceneServer
- `GSToGC.proto`: GateServer -> GameClient
- `GSToSS.proto`: GateServer -> SceneServer
- `SSToCS.proto`: SceneServer -> CentralServer
- `SSToGS.proto`: SceneServer -> GateServer
- `ToLog.proto`: 日志消息

### 5.3 MySQL Connector/C (6.1.11)

**用途**: 数据库访问

**项目中的使用**:
- `LoginServer`: 用户认证数据存储
- `CentralServer`: 游戏数据持久化
- `LogServer`: 日志数据存储

### 5.4 LuaPlus (基于 Lua 5.1)

**用途**: 脚本系统，支持游戏逻辑热更新

**项目中的路径**: `ThirdFunc/LuaPlus`

**关键文件**:
- `LuaPlus.cpp`: LuaPlus 封装
- `LuaState.cpp`: Lua 状态管理
- `src/*.c`: Lua 5.1 源码

**使用场景**:
- 技能逻辑脚本化
- AI行为树脚本化
- 游戏事件处理

### 5.5 ZeroC Ice (3.5)

**用途**: 分布式RPC框架，用于服务器间通信

**项目中的使用**:
- `CentralServer` <-> `SceneServer`: 战斗管理通信
- `CentralServer` <-> `GateServer`: 用户管理通信

**关键库**:
- `libice.lib`: Ice 核心库
- `libiceutil.lib`: Ice 工具库

### 5.6 hiredis (0.13.3)

**用途**: Redis 客户端，用于缓存和高速数据访问

**项目中的使用**:
- 玩家会话缓存
- 游戏状态缓存
- 排行榜数据

### 5.7 libcurl (7.38.0)

**用途**: HTTP客户端，用于外部API调用

**项目中的使用**:
- `LoginServer`: SDK集成 (第三方登录)
- 支付回调处理
- 数据统计上报

### 5.8 OpenSSL (1.0.2)

**用途**: 加密通信，SSL/TLS支持

**项目中的使用**:
- 安全套接字层通信
- MD5/SHA 哈希计算
- RSA 加密/解密

### 5.9 tcmalloc (gperftools 2.2.1)

**用途**: 内存分配优化，提升性能

**项目中的使用**:
- 所有服务器组件都链接 `libtcmalloc_minimal.lib`

### 5.10 其他库

| 库名 | 用途 | 项目中的路径 |
|-----|------|-------------|
| **libevent** | 异步事件通知 | `ThirdFunc/libevent` |
| **Google Breakpad** | 崩溃转储生成 | `ThirdFunc/Google-Breakpad-master` |
| **Intel TBB** | 线程构建块 | `ThirdFunc/tbb` |
| **JSON** | JSON解析 | `ThirdFunc/json` |
| **TinyXML** | XML解析 | `ThirdFunc/tinyxml` |
| **libssh2** | SSH客户端 | `ThirdFunc/libssh2-1.4.3` |
| **WYYTools** | 自定义工具库 | (需自行提供) |
| **DbgLib** | 调试库 | (需自行提供) |
| **vld** | Visual Leak Detector | (Windows调试用) |

---

## 6. 编译步骤

### 6.1 Windows 完整编译步骤

```powershell
# 1. 打开 Visual Studio 2010
# 2. 打开解决方案: C:\lastWar\Server_2015021\AllServer.sln
# 3. 选择配置和平台:
#    - 调试: Debug, x64
#    - 发布: Release, x64
# 4. 生成解决方案:
#    - 菜单: 生成 -> 生成解决方案 (F7)
#    - 或: 右键解决方案 -> 生成解决方案
# 5. 查看输出:
#    - 输出窗口显示编译进度和错误
#    - 成功: "========== 生成: 成功 7 个，失败 0 个，最新 0 个，跳过 0 个 =========="
# 6. 检查输出文件:
#    - 路径: C:\lastWar\Server_2015021\Bin\x64\Debug\
#    - 预期文件:
#      - BalanceServer.exe
#      - GSKernel.dll
#      - SSBattleMgr.exe
#      - CSBattleMgr.exe
#      - ELogging.dll
#      - LoginServer.exe
#      - LogServer.exe
```

---

## 7. 常见问题排查

### 7.1 编译问题

#### 问题 1: 缺少头文件

**症状**:
```
fatal error C1083: Cannot open include file: 'xxx.h': No such file or directory
```

**排查步骤**:
1. 检查文件是否存在于项目中
2. 检查项目的附加包含目录设置
3. 检查环境变量是否正确设置
4. 检查相对路径是否正确

**解决方法**:
- Visual Studio: 项目属性 -> C/C++ -> 常规 -> 附加包含目录
- 添加 Boost 头文件路径，例如:
  ```
  C:\lastWar\Server_2015021\CommonCPlus\CommonCPlus\Boost
  ```

#### 问题 2: 链接错误

**症状**:
```
error LNK2019: unresolved external symbol _xxx referenced in function _yyy
```

**排查步骤**:
1. 检查是否链接了正确的库
2. 检查库的32位/64位是否匹配
3. 检查Debug/Release版本是否匹配
4. 检查函数签名是否一致

**解决方法**:
- Visual Studio: 项目属性 -> 链接器 -> 输入 -> 附加依赖项
- 添加库文件，例如:
  ```
  ws2_32.lib
  libprotobuf.lib
  libtcmalloc_minimal.lib
  ```

#### 问题 3: 运行时缺少 DLL

**症状**:
```
无法启动此程序，因为计算机中丢失 xxx.dll。
```

**解决方法**:
1. 将所需的 DLL 复制到可执行文件所在目录
2. 或将 DLL 所在目录添加到 PATH 环境变量

### 7.2 运行时问题

#### 问题 1: 端口占用

**症状**:
```
bind: Address already in use
```

**解决方法**:
```powershell
# Windows: 查找占用端口的进程
netstat -ano | findstr :8080
taskkill /PID <PID> /F
```

#### 问题 2: 数据库连接失败

**症状**:
```
ERROR 2003 (HY000): Can't connect to MySQL server on 'localhost' (10061)
```

**解决方法**:
1. 检查 MySQL 服务是否启动
2. 检查连接参数 (主机、端口、用户名、密码)
3. 检查防火墙设置

### 7.3 性能问题

#### 问题 1: 内存泄漏

**排查工具**:
- Windows: Visual Leak Detector (vld)

**使用方法**:
1. 安装 Visual Leak Detector
2. 在项目属性中配置 vld.lib
3. 重新编译并运行程序
4. 查看内存泄漏报告

#### 问题 2: CPU 占用过高

**排查工具**:
- Windows: Process Explorer
- Visual Studio 性能分析器

**使用方法**:
1. 使用 Process Explorer 查看 CPU 占用
2. 使用 Visual Studio 性能分析器定位热点代码

---

## 8. 附录

### 8.1 项目配置文件

#### 8.1.1 Visual Studio 项目文件 (.vcxproj)

**关键配置**:

```xml
<!-- 编译选项 -->
<ClCompile>
  <PrecompiledHeader>Use</PrecompiledHeader>
  <WarningLevel>Level3</WarningLevel>
  <Optimization>Disabled</Optimization>  <!-- Debug -->
  <Optimization>MaxSpeed</Optimization>  <!-- Release -->
  <PreprocessorDefinitions>WIN32;_DEBUG;_CONSOLE;%(PreprocessorDefinitions)</PreprocessorDefinitions>
  <AdditionalIncludeDirectories>../../../CommonCPlus;%(AdditionalIncludeDirectories)</AdditionalIncludeDirectories>
</ClCompile>

<!-- 链接选项 -->
<Link>
  <AdditionalDependencies>ws2_32.lib;libprotobuf.lib;libtcmalloc_minimal.lib;%(AdditionalDependencies)</AdditionalDependencies>
  <AdditionalLibraryDirectories>../../../ThirdFunc/google/lib;%(AdditionalLibraryDirectories)</AdditionalLibraryDirectories>
</Link>
```

### 8.2 环境变量说明

| 环境变量 | 说明 | 示例 |
|---------|------|------|
| `ServerRoot` | 项目根目录 | `C:\lastWar\Server_2015021` |
| `Platform` | 平台 (Win32/x64) | `x64` |
| `Configuration` | 配置 (Debug/Release) | `Debug` |

### 8.3 参考文档

| 文档 | 链接 |
|-----|------|
| Visual Studio 2010 文档 | https://docs.microsoft.com/en-us/previous-versions/visual-studio/visual-studio-2010/ |
| Boost 文档 | https://www.boost.org/doc/libs/1_55_0/ |
| Protocol Buffers 文档 | https://developers.google.com/protocol-buffers/docs/cpptutorial |
| ZeroC Ice 文档 | https://doc.zeroc.com/ice/3.5/ |
| MySQL Connector/C 文档 | https://dev.mysql.com/doc/c-api/6.1/en/ |
| Lua 5.1 文档 | https://www.lua.org/manual/5.1/ |
| hiredis 文档 | https://github.com/redis/hiredis |

### 8.4 联系信息

如有问题，请联系：

- **项目负责人**: [姓名]
- **电子邮件**: [email]
- **技术支持**: [联系方式]

---

## 9. 总结

本文档详细介绍了 LastWar Server 2015021 C++ 工程在 Windows 环境下的编译方法，包括：

1. **Windows 环境**: 使用 Visual Studio 2010 编译
2. **依赖库**: 详细说明了所有第三方库的安装和配置方法
3. **编译步骤**: 提供了完整的编译步骤和截图说明
4. **常见问题**: 提供了编译和运行时常见问题的排查方法

通过本文档，开发者可以快速搭建 Windows 编译环境，顺利编译和运行项目。

---

**文档结束**

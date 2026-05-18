# C++ 工程编译环境搭建指南

> **文档版本**: v1.0  
> **创建日期**: 2026-05-18  
> **适用项目**: LastWar Server 2015021 (C++ SceneServer 及配套服务器)  
> **支持平台**: Windows (Visual Studio 2010), Linux (CMake 2.8+)

---

## 目录

1. [项目概述](#1-项目概述)
2. [系统要求](#2-系统要求)
3. [项目结构分析](#3-项目结构分析)
4. [Windows 编译环境搭建](#4-windows-编译环境搭建)
5. [Linux 编译环境搭建](#5-linux-编译环境搭建)
6. [依赖库详细说明](#6-依赖库详细说明)
7. [编译步骤](#7-编译步骤)
8. [常见问题排查](#8-常见问题排查)
9. [附录](#9-附录)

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
- **构建系统**: 
  - Windows: Visual Studio 2010 (Format Version 11.00)
  - Linux: CMake 2.8+
- **编译器**:
  - Windows: MSVC 10.0 (Visual Studio 2010)
  - Linux: GCC 4.8+ 或 Clang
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

### 2.2 Linux 环境

| 组件 | 要求 | 推荐 |
|-----|------|------|
| **操作系统** | CentOS 6.x / Ubuntu 12.04+ | CentOS 7.x / Ubuntu 18.04 LTS |
| **GCC** | 4.8+ (支持C++11) | 7.3+ |
| **Clang** | 3.4+ (可选) | 6.0+ |
| **CMake** | 2.8+ | 3.10+ |
| **Python** | 2.7.x (Protobuf 代码生成) | 2.7.18 |
| **磁盘空间** | 10 GB | 20 GB |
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

### 3.3 CMake 支持 (Linux 编译)

项目提供了 CMakeLists.txt 用于 Linux 平台编译：

| CMakeLists.txt 路径 | 描述 |
|---------------------|------|
| `CentralServer/CMakeLists.txt` | 中央服务器构建配置 |
| `GateServer/CMakeLists.txt` | 网关服务器构建配置 |
| `SceneServer/CMakeLists.txt` | 场景服务器构建配置 |
| `CentralServer/CSBattleMgr/CMakeLists.txt` | 中央战斗管理器 |
| `ELogging/ELogging/CMakeLists.txt` | 日志库 |
| `GateServer/GSKernel/CMakeLists.txt` | 网关内核 |
| `SceneServer/SSBattleMgr/CMakeLists.txt` | 场景战斗管理器 |
| `ThirdFunc/LuaPlus/CMakeLists.txt` | LuaPlus库 |

**CMake 配置特点**:
- **最低版本**: 2.8
- **C++标准**: C++11 (`-std=c++11`)
- **编译器**: 支持 GCC/Clang (通过环境变量 `CompilerSetting` 设置)
- **构建类型**:
  - Debug: `-O0 -Wall -ggdb3`
  - Release: `-O3 -Wall`
- **输出路径**: `Bin/${Platform}/${Configuration}/`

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

### 4.9 常见编译错误及解决方法

#### 错误 1: 找不到 Boost 头文件

**错误信息**:
```
fatal error C1083: Cannot open include file: 'boost/asio.hpp': No such file or directory
```

**解决方法**:
1. 右键项目 → 属性 → C/C++ → 常规 → 附加包含目录
2. 添加 Boost 头文件路径，例如:
   ```
   C:\lastWar\Server_2015021\CommonCPlus\CommonCPlus\Boost
   ```

#### 错误 2: 找不到第三方库

**错误信息**:
```
error LNK1104: cannot open file 'libprotobuf.lib'
```

**解决方法**:
1. 右键项目 → 属性 → 链接器 → 常规 → 附加库目录
2. 添加库文件路径，例如:
   ```
   C:\lastWar\Server_2015021\ThirdFunc\google\lib
   ```
3. 确保库文件存在

#### 错误 3: 运行时缺少 DLL

**错误信息**:
```
无法启动此程序，因为计算机中丢失 libmysql.dll。
```

**解决方法**:
1. 将所需的 DLL 复制到可执行文件所在目录
2. 或将 DLL 所在目录添加到 PATH 环境变量

---

## 5. Linux 编译环境搭建

### 5.1 安装基础编译工具

#### CentOS 7.x

```bash
# 1. 安装 GCC 7.x (支持C++11)
sudo yum install -y centos-release-scl
sudo yum install -y devtoolset-7
scl enable devtoolset-7 bash

# 2. 安装 CMake 3.10+
sudo yum install -y cmake3
sudo ln -sf /usr/bin/cmake3 /usr/bin/cmake

# 3. 安装 Python 2.7
sudo yum install -y python python-devel

# 4. 安装 Git
sudo yum install -y git

# 5. 安装其他依赖
sudo yum install -y make automake gcc gcc-c++ kernel-devel
```

#### Ubuntu 18.04 LTS

```bash
# 1. 安装 GCC 7.x
sudo apt-get update
sudo apt-get install -y gcc-7 g++-7
sudo update-alternatives --install /usr/bin/gcc gcc /usr/bin/gcc-7 70 --slave /usr/bin/g++ g++ /usr/bin/g++-7

# 2. 安装 CMake 3.10+
sudo apt-get install -y cmake

# 3. 安装 Python 2.7
sudo apt-get install -y python2.7 python2.7-dev

# 4. 安装 Git
sudo apt-get install -y git

# 5. 安装其他依赖
sudo apt-get install -y build-essential automake
```

### 5.2 安装第三方库

#### 5.2.1 安装 Boost 1.55+

```bash
# 1. 下载 Boost 1.55
wget https://sourceforge.net/projects/boost/files/boost/1.55.0/boost_1_55_0.tar.gz
tar -xzf boost_1_55_0.tar.gz
cd boost_1_55_0

# 2. 编译安装
./bootstrap.sh --prefix=/usr/local/boost-1.55
./b2 link=static runtime-link=shared threading=multi variant=debug,release install

# 3. 配置环境变量
export BOOST_ROOT=/usr/local/boost-1.55
export LD_LIBRARY_PATH=$BOOST_ROOT/lib:$LD_LIBRARY_PATH
```

#### 5.2.2 安装 Protobuf 2.6.1

```bash
# 1. 下载 Protobuf 2.6.1
wget https://github.com/protocolbuffers/protobuf/releases/tag/v2.6.1
tar -xzf protobuf-2.6.1.tar.gz
cd protobuf-2.6.1

# 2. 编译安装
./configure --prefix=/usr/local/protobuf-2.6.1
make -j4
sudo make install

# 3. 配置环境变量
export PROTOBUF_ROOT=/usr/local/protobuf-2.6.1
export PATH=$PROTOBUF_ROOT/bin:$PATH
export LD_LIBRARY_PATH=$PROTOBUF_ROOT/lib:$LD_LIBRARY_PATH
```

#### 5.2.3 安装 MySQL Connector/C 6.1

```bash
# 1. 下载 MySQL Connector/C 6.1.11
wget https://downloads.mysql.com/archives/get/file/mysql-connector-c-6.1.11-linux-glibc2.12-x86_64.tar.gz
tar -xzf mysql-connector-c-6.1.11-linux-glibc2.12-x86_64.tar.gz
sudo mv mysql-connector-c-6.1.11-linux-glibc2.12-x86_64 /usr/local/mysql-connector-c-6.1.11

# 2. 配置环境变量
export MYSQL_CONNECTOR_ROOT=/usr/local/mysql-connector-c-6.1.11
export LD_LIBRARY_PATH=$MYSQL_CONNECTOR_ROOT/lib:$LD_LIBRARY_PATH
```

#### 5.2.4 安装 ZeroC Ice 3.5

```bash
# 1. 安装 Ice 3.5 (CentOS)
sudo yum install -y zeroc-ice-all-runtime zeroc-ice-all-devel

# 2. 安装 Ice 3.5 (Ubuntu)
sudo apt-get install -y libzeroc-ice35 libzeroc-ice35-dev

# 3. 配置环境变量
export ICE_ROOT=/usr
```

#### 5.2.5 安装 hiredis (Redis 客户端)

```bash
# 1. 下载 hiredis
git clone https://github.com/redis/hiredis.git
cd hiredis
git checkout v0.13.3  # 使用稳定版本

# 2. 编译安装
make -j4
sudo make install

# 3. 配置环境变量
export LD_LIBRARY_PATH=/usr/local/lib:$LD_LIBRARY_PATH
```

#### 5.2.6 安装 libcurl 7.38.0

```bash
# 1. 下载 libcurl 7.38.0
wget https://curl.haxx.se/download/curl-7.38.0.tar.gz
tar -xzf curl-7.38.0.tar.gz
cd curl-7.38.0

# 2. 编译安装
./configure --prefix=/usr/local/curl-7.38.0 --with-ssl
make -j4
sudo make install

# 3. 配置环境变量
export CURL_ROOT=/usr/local/curl-7.38.0
export LD_LIBRARY_PATH=$CURL_ROOT/lib:$LD_LIBRARY_PATH
```

#### 5.2.7 安装 OpenSSL 1.0.2

```bash
# 1. 下载 OpenSSL 1.0.2
wget https://www.openssl.org/source/openssl-1.0.2-beta3.tar.gz
tar -xzf openssl-1.0.2-beta3.tar.gz
cd openssl-1.0.2-beta3

# 2. 编译安装
./config --prefix=/usr/local/openssl-1.0.2 shared
make -j4
sudo make install

# 3. 配置环境变量
export OPENSSL_ROOT=/usr/local/openssl-1.0.2
export LD_LIBRARY_PATH=$OPENSSL_ROOT/lib:$LD_LIBRARY_PATH
```

#### 5.2.8 安装 tcmalloc (gperftools)

```bash
# 1. 下载 gperftools 2.2.1
wget https://github.com/gperftools/gperftools/releases/tag/gperftools-2.2.1
tar -xzf gperftools-2.2.1.tar.gz
cd gperftools-2.2.1

# 2. 编译安装
./configure --prefix=/usr/local/gperftools-2.2.1
make -j4
sudo make install

# 3. 配置环境变量
export TCMALLOC_ROOT=/usr/local/gperftools-2.2.1
export LD_PRELOAD=$TCMALLOC_ROOT/lib/libtcmalloc_minimal.so
```

### 5.3 配置项目环境变量

```bash
# 1. 设置项目根目录
export ServerRoot=/home/user/Server_2015021

# 2. 设置平台和配置
export Platform=x64
export Configuration=Debug  # 或 Release

# 3. 设置编译器
export CompilerSetting=clang  # 或 gcc

# 4. 将以上环境变量添加到 ~/.bashrc
echo "export ServerRoot=/home/user/Server_2015021" >> ~/.bashrc
echo "export Platform=x64" >> ~/.bashrc
echo "export Configuration=Debug" >> ~/.bashrc
echo "export CompilerSetting=clang" >> ~/.bashrc
echo "export LD_LIBRARY_PATH=$BOOST_ROOT/lib:$PROTOBUF_ROOT/lib:$MYSQL_CONNECTOR_ROOT/lib:$ICE_ROOT/lib:$CURL_ROOT/lib:$OPENSSL_ROOT/lib:$TCMALLOC_ROOT/lib:/usr/local/lib:$LD_LIBRARY_PATH" >> ~/.bashrc
source ~/.bashrc
```

### 5.4 生成 Protobuf C++ 代码

```bash
# 1. 切换到 ProtoFile 目录
cd $ServerRoot/ThirdFunc/ProtoFile

# 2. 生成 C++ 代码
protoc --cpp_out=../MsgLists *.proto

# 3. 检查生成的文件
ls ../MsgLists/*.pb.cc ../MsgLists/*.pb.h
```

### 5.5 使用 CMake 编译

#### 5.5.1 编译 ELogging (依赖库)

```bash
# 1. 创建构建目录
cd $ServerRoot/ELogging/ELogging
mkdir build
cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j4

# 4. 输出文件
ls ../$Platform/$Configuration/libELogging.so
```

#### 5.5.2 编译 SceneServer

```bash
# 1. 创建构建目录
cd $ServerRoot/SceneServer
mkdir build
cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j4

# 4. 输出文件
ls ../Bin/$Platform/$Configuration/SSBattleMgr
```

#### 5.5.3 编译 CentralServer

```bash
# 1. 创建构建目录
cd $ServerRoot/CentralServer
mkdir build
cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j4

# 4. 输出文件
ls ../Bin/$Platform/$Configuration/CSBattleMgr
```

#### 5.5.4 编译 GateServer

```bash
# 1. 创建构建目录
cd $ServerRoot/GateServer
mkdir build
cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j4

# 4. 输出文件
ls ../Bin/$Platform/$Configuration/libGSKernel.so
```

### 5.6 使用 Makefile 直接编译 (如果有)

本项目主要使用 CMake，如果使用 Makefile：

```bash
# 1. 切换到项目根目录
cd $ServerRoot

# 2. 编译所有目标
make all

# 3. 编译单个目标
make SSBattleMgr
```

### 5.7 常见编译错误及解决方法

#### 错误 1: 找不到头文件

**错误信息**:
```
fatal error: boost/asio.hpp: No such file or directory
```

**解决方法**:
1. 检查 Boost 是否正确安装
2. 设置 `BOOST_ROOT` 环境变量
3. 在 CMakeLists.txt 中添加:
   ```cmake
   INCLUDE_DIRECTORIES($ENV{BOOST_ROOT}/include)
   ```

#### 错误 2: 找不到库文件

**错误信息**:
```
/usr/bin/ld: cannot find -lprotobuf
```

**解决方法**:
1. 检查 Protobuf 是否正确安装
2. 设置 `LD_LIBRARY_PATH` 环境变量
3. 在 CMakeLists.txt 中添加:
   ```cmake
   LINK_DIRECTORIES($ENV{PROTOBUF_ROOT}/lib)
   ```

#### 错误 3: C++11 特性不支持

**错误信息**:
```
error: 'shared_ptr' is not a member of 'std'
```

**解决方法**:
1. 确保编译器支持 C++11 (GCC 4.8+, Clang 3.4+)
2. 在 CMakeLists.txt 中添加:
   ```cmake
   add_definitions(-std=c++11)
   ```
3. 如果使用 GCC, 启用 devtoolset-7:
   ```bash
   scl enable devtoolset-7 bash
   ```

---

## 6. 依赖库详细说明

### 6.1 Boost (1.55+)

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

### 6.2 Protocol Buffers (2.6.1)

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

### 6.3 MySQL Connector/C (6.1.11)

**用途**: 数据库访问

**项目中的使用**:
- `LoginServer`: 用户认证数据存储
- `CentralServer`: 游戏数据持久化
- `LogServer`: 日志数据存储

### 6.4 LuaPlus (基于 Lua 5.1)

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

### 6.5 ZeroC Ice (3.5)

**用途**: 分布式RPC框架，用于服务器间通信

**项目中的使用**:
- `CentralServer` <-> `SceneServer`: 战斗管理通信
- `CentralServer` <-> `GateServer`: 用户管理通信

**关键库**:
- `libice.so` / `ice.lib`: Ice 核心库
- `libiceutil.so` / `iceutil.lib`: Ice 工具库

### 6.6 hiredis (0.13.3)

**用途**: Redis 客户端，用于缓存和高速数据访问

**项目中的使用**:
- 玩家会话缓存
- 游戏状态缓存
- 排行榜数据

### 6.7 libcurl (7.38.0)

**用途**: HTTP客户端，用于外部API调用

**项目中的使用**:
- `LoginServer`: SDK集成 (第三方登录)
- 支付回调处理
- 数据统计上报

### 6.8 OpenSSL (1.0.2)

**用途**: 加密通信，SSL/TLS支持

**项目中的使用**:
- 安全套接字层通信
- MD5/SHA 哈希计算
- RSA 加密/解密

### 6.9 tcmalloc (gperftools 2.2.1)

**用途**: 内存分配优化，提升性能

**项目中的使用**:
- 所有服务器组件都链接 `libtcmalloc_minimal.lib`
- 通过 `LD_PRELOAD` 预加载

### 6.10 其他库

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

## 7. 编译步骤

### 7.1 Windows 完整编译步骤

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
#    - 成功: "= = = = = 生成: 成功 7 个，失败 0 个，最新 0 个，跳过 0 个 = = = = ="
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

### 7.2 Linux 完整编译步骤

```bash
#!/bin/bash
# 编译脚本: build_all.sh

# 1. 设置环境变量
export ServerRoot=/home/user/Server_2015021
export Platform=x64
export Configuration=Debug
export CompilerSetting=clang
export LD_LIBRARY_PATH=$BOOST_ROOT/lib:$PROTOBUF_ROOT/lib:$MYSQL_CONNECTOR_ROOT/lib:$ICE_ROOT/lib:$CURL_ROOT/lib:$OPENSSL_ROOT/lib:$TCMALLOC_ROOT/lib:/usr/local/lib:$LD_LIBRARY_PATH

# 2. 生成 Protobuf 代码
cd $ServerRoot/ThirdFunc/ProtoFile
protoc --cpp_out=../MsgLists *.proto

# 3. 编译 ELogging
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j4
if [ $? -ne 0 ]; then
    echo "ELogging 编译失败!"
    exit 1
fi

# 4. 编译 SceneServer
cd $ServerRoot/SceneServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j4
if [ $? -ne 0 ]; then
    echo "SceneServer 编译失败!"
    exit 1
fi

# 5. 编译 CentralServer
cd $ServerRoot/CentralServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j4
if [ $? -ne 0 ]; then
    echo "CentralServer 编译失败!"
    exit 1
fi

# 6. 编译 GateServer
cd $ServerRoot/GateServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j4
if [ $? -ne 0 ]; then
    echo "GateServer 编译失败!"
    exit 1
fi

# 7. 编译其他服务器 (LoginServer, LogServer, BalanceServer)
# 注意: 这些项目可能没有 CMakeLists.txt，需要手动编写或转换
echo "编译完成!"
echo "输出路径: $ServerRoot/Bin/$Platform/$Configuration/"
ls -lh $ServerRoot/Bin/$Platform/$Configuration/
```

### 7.3 部分编译 (仅编译 SceneServer)

```bash
#!/bin/bash
# 部分编译脚本: build_sceneserver.sh

export ServerRoot=/home/user/Server_2015021
export Platform=x64
export Configuration=Debug

# 1. 编译 ELogging (依赖)
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j4

# 2. 编译 SSBattleMgr
cd $ServerRoot/SceneServer/SSBattleMgr
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j4

# 3. 检查输出
ls -lh $ServerRoot/Bin/$Platform/$Configuration/SSBattleMgr
```

---

## 8. 常见问题排查

### 8.1 编译问题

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
- CMake: 添加 `INCLUDE_DIRECTORIES(path)`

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
- CMake: 添加 `TARGET_LINK_LIBRARIES(target lib)`

#### 问题 3: 运行时错误

**症状**:
```
无法启动此程序，因为计算机中丢失 xxx.dll。
```

**解决方法**:
1. 将 DLL 复制到可执行文件所在目录
2. 或将 DLL 所在目录添加到 PATH 环境变量
3. Linux 下: 设置 `LD_LIBRARY_PATH`

### 8.2 运行时问题

#### 问题 1: 端口占用

**症状**:
```
bind: Address already in use
```

**解决方法**:
```bash
# Linux: 查找占用端口的进程
netstat -tulpn | grep :8080
kill -9 <PID>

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

### 8.3 性能问题

#### 问题 1: 内存泄漏

**排查工具**:
- Windows: Visual Leak Detector (vld)
- Linux: Valgrind (memcheck)

**使用方法**:
```bash
# Linux: 使用 Valgrind 检测内存泄漏
valgrind --leak-check=full --show-leak-kinds=all ./SSBattleMgr
```

#### 问题 2: CPU 占用过高

**排查工具**:
- Windows: Process Explorer
- Linux: perf, gprof

**使用方法**:
```bash
# Linux: 使用 perf 采样分析
perf record -g ./SSBattleMgr
perf report
```

---

## 9. 附录

### 9.1 项目配置文件

#### 9.1.1 Visual Studio 项目文件 (.vcxproj)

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

#### 9.1.2 CMake 配置文件 (CMakeLists.txt)

**关键配置**:

```cmake
# 项目设置
PROJECT(SSBattleMgr)
CMAKE_MINIMUM_REQUIRED(VERSION 2.8)

# 包含目录
INCLUDE_DIRECTORIES($ENV{ServerRoot}/CommonCPlus)
INCLUDE_DIRECTORIES($ENV{ServerRoot}/CommonCPlus/CommonCPlus/Boost)

# C++11 标准
add_definitions(-std=c++11)

# 编译选项
IF ($ENV{Configuration} STREQUAL Debug)
    SET(CMAKE_CXX_FLAGS_DEBUG "$ENV{CXXFLAGS} -O0 -Wall -ggdb3")
ELSE()
    SET(CMAKE_CXX_FLAGS_RELEASE "$ENV{CXXFLAGS} -O3 -Wall")
ENDIF()

# 输出路径
SET(LIBRARY_OUTPUT_PATH $ENV{ServerRoot}/Lib/$ENV{Platform}/$ENV{Configuration})
SET(EXECUTABLE_OUTPUT_PATH $ENV{ServerRoot}/Bin/$ENV{Platform}/$ENV{Configuration})

# 源文件
AUX_SOURCE_DIRECTORY(. DIR_SRCS)

# 生成目标
ADD_LIBRARY(${ProjectName} SHARED ${DIR_SRCS})
```

### 9.2 环境变量说明

| 环境变量 | 说明 | 示例 |
|---------|------|------|
| `ServerRoot` | 项目根目录 | `C:\lastWar\Server_2015021` |
| `Platform` | 平台 (Win32/x64) | `x64` |
| `Configuration` | 配置 (Debug/Release) | `Debug` |
| `CompilerSetting` | 编译器 (gcc/clang) | `clang` |
| `BOOST_ROOT` | Boost 安装目录 | `/usr/local/boost-1.55` |
| `PROTOBUF_ROOT` | Protobuf 安装目录 | `/usr/local/protobuf-2.6.1` |
| `MYSQL_CONNECTOR_ROOT` | MySQL Connector/C 目录 | `/usr/local/mysql-connector-c-6.1.11` |
| `ICE_ROOT` | ZeroC Ice 目录 | `/usr` |
| `CURL_ROOT` | libcurl 目录 | `/usr/local/curl-7.38.0` |
| `OPENSSL_ROOT` | OpenSSL 目录 | `/usr/local/openssl-1.0.2` |
| `TCMALLOC_ROOT` | gperftools 目录 | `/usr/local/gperftools-2.2.1` |
| `LD_LIBRARY_PATH` | 动态库搜索路径 | `$BOOST_ROOT/lib:$LD_LIBRARY_PATH` |

### 9.3 参考文档

| 文档 | 链接 |
|-----|------|
| Visual Studio 2010 文档 | https://docs.microsoft.com/en-us/previous-versions/visualstudio/visual-studio-2010/ |
| CMake 文档 | https://cmake.org/documentation/ |
| Boost 文档 | https://www.boost.org/doc/libs/1_55_0/ |
| Protocol Buffers 文档 | https://developers.google.com/protocol-buffers/docs/cpptutorial |
| ZeroC Ice 文档 | https://doc.zeroc.com/ice/3.5/ |
| MySQL Connector/C 文档 | https://dev.mysql.com/doc/c-api/6.1/en/ |
| Lua 5.1 文档 | https://www.lua.org/manual/5.1/ |
| hiredis 文档 | https://github.com/redis/hiredis |

### 9.4 联系信息

如有问题，请联系：

- **项目负责人**: [姓名]
- **电子邮件**: [email]
- **技术支持**: [联系方式]

---

## 10. 总结

本文档详细介绍了 LastWar Server 2015021 C++ 工程的编译环境搭建方法，包括：

1. **Windows 环境**: 使用 Visual Studio 2010 编译
2. **Linux 环境**: 使用 CMake 2.8+ 和 GCC/Clang 编译
3. **依赖库**: 详细说明了所有第三方库的安装和配置方法
4. **常见问题**: 提供了编译和运行时常见问题的排查方法

通过本文档，开发者可以快速搭建编译环境，顺利编译和运行项目。

---

**文档结束**

# Linux 环境编译指南

> **文档版本**: v1.0  
> **创建日期**: 2026-05-18  
> **适用平台**: Linux (CMake 2.8+, GCC/Clang)  
> **适用项目**: LastWar Server 2015021 (C++ SceneServer 及配套服务器)

---

## 目录

1. [项目概述](#1-项目概述)
2. [系统要求](#2-系统要求)
3. [项目结构分析](#3-项目结构分析)
4. [Linux 编译环境搭建](#4-linux-编译环境搭建)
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
| **BalanceServer** | 负载均衡服务器 | 可执行文件 |
| **GateServer** | 网关服务器 (GSKernel + GSConsole) | 动态库 (.so) + 控制台 |
| **CentralServer** | 中央服务器 (CSBattleMgr + CSKernel + CSUserMgr) | 可执行文件 |
| **SceneServer** | 场景服务器 (SSBattleMgr + SSKernel + SSUserMgr) | 可执行文件 |
| **LoginServer** | 登录服务器 | 可执行文件 |
| **LogServer** | 日志服务器 | 可执行文件 |
| **ELogging** | 公共日志库 | 动态库 (.so) |

### 1.2 技术栈

- **编程语言**: C++11
- **构建系统**: CMake 2.8+
- **编译器**:
  - GCC 4.8+ (支持C++11)
  - Clang 3.4+ (可选)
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

### 2.1 Linux 环境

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
/opt/lastWar/Server_2015021/
├── AllServer.sln              # Visual Studio 2010 解决方案文件 (参考)
├── Bin/                       # 编译输出目录
│   ├── x64/Debug/
│   └── x64/Release/
├── BalanceServer/             # 负载均衡服务器
├── CentralServer/             # 中央服务器
│   ├── CSBattleMgr/          # 战斗管理器 (输出: CSBattleMgr)
│   ├── CSKernel/             # 内核模块
│   └── CSUserMgr/            # 用户管理
├── GateServer/                # 网关服务器
│   ├── GSKernel/             # 网关内核 (输出: libGSKernel.so)
│   └── GSConsole/            # 控制台
├── SceneServer/               # 场景服务器
│   ├── SSBattleMgr/          # 战斗管理器 (输出: SSBattleMgr)
│   ├── SSKernel/             # 内核模块
│   └── SSUserMgr/            # 用户管理
├── LoginServer/               # 登录服务器
├── LogServer/                 # 日志服务器
├── ELogging/                  # 公共日志库
│   └── ELogging/            # (输出: libELogging.so)
├── CommonCPlus/              # 公共C++库
│   └── CommonCPlus/
│       ├── Boost/            # Boost头文件
│       └── LuaPlus/          # LuaPlus封装
├── Share/                     # 共享代码
│   └── Net/                  # 网络模块
├── ThirdFunc/                 # 第三方库
│   ├── LuaPlus/              # Lua 5.1 + LuaPlus
│   ├── MsgLists/             # Protobuf 消息定义
│   ├── ProtoFile/            # Protobuf 定义文件
│   ├── curl-7.38.0/         # libcurl (HTTP客户端)
│   ├── openssl-1.0.2/       # OpenSSL (加密)
│   ├── gperftools-2.2.1/    # tcmalloc (内存优化)
│   └── ...
├── CMakeLists.txt             # CMake 构建配置 (各子目录)
└── target/                    # Java移植目标代码
    └── java_last-war/
```

### 3.2 CMake 支持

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

## 4. Linux 编译环境搭建

### 4.1 安装基础编译工具

#### 4.1.1 CentOS 7.x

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

#### 4.1.2 Ubuntu 18.04 LTS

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

### 4.2 安装第三方库

#### 4.2.1 安装 Boost 1.55+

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

#### 4.2.2 安装 Protobuf 2.6.1

```bash
# 1. 下载 Protobuf 2.6.1
wget https://github.com/protocolbuffers/protobuf/releases/download/v2.6.1/protobuf-2.6.1.tar.gz
tar -xzf protobuf-2.6.1.tar.gz
cd protobuf-2.6.1

# 2. 编译安装
./configure --prefix=/usr/local/protobuf-2.6.1
make -j$(nproc)
sudo make install

# 3. 配置环境变量
export PROTOBUF_ROOT=/usr/local/protobuf-2.6.1
export PATH=$PROTOBUF_ROOT/bin:$PATH
export LD_LIBRARY_PATH=$PROTOBUF_ROOT/lib:$LD_LIBRARY_PATH
```

#### 4.2.3 安装 MySQL Connector/C 6.1

```bash
# 1. 下载 MySQL Connector/C 6.1.11
wget https://downloads.mysql.com/archives/get/file/mysql-connector-c-6.1.11-linux-glibc2.12-x86_64.tar.gz
tar -xzf mysql-connector-c-6.1.11-linux-glibc2.12-x86_64.tar.gz
sudo mv mysql-connector-c-6.1.11-linux-glibc2.12-x86_64 /usr/local/mysql-connector-c-6.1.11

# 2. 配置环境变量
export MYSQL_CONNECTOR_ROOT=/usr/local/mysql-connector-c-6.1.11
export LD_LIBRARY_PATH=$MYSQL_CONNECTOR_ROOT/lib:$LD_LIBRARY_PATH
```

#### 4.2.4 安装 ZeroC Ice 3.5

```bash
# 1. 安装 Ice 3.5 (CentOS)
sudo yum install -y zeroc-ice-all-runtime zeroc-ice-all-devel

# 2. 安装 Ice 3.5 (Ubuntu)
sudo apt-get install -y libzeroc-ice35 libzeroc-ice35-dev

# 3. 配置环境变量
export ICE_ROOT=/usr
```

#### 4.2.5 安装 hiredis (Redis 客户端)

```bash
# 1. 下载 hiredis
git clone https://github.com/redis/hiredis.git
cd hiredis
git checkout v0.13.3  # 使用稳定版本

# 2. 编译安装
make -j$(nproc)
sudo make install

# 3. 配置环境变量
export LD_LIBRARY_PATH=/usr/local/lib:$LD_LIBRARY_PATH
```

#### 4.2.6 安装 libcurl 7.38.0

```bash
# 1. 下载 libcurl 7.38.0
wget https://curl.haxx.se/download/curl-7.38.0.tar.gz
tar -xzf curl-7.38.0.tar.gz
cd curl-7.38.0

# 2. 编译安装
./configure --prefix=/usr/local/curl-7.38.0 --with-ssl
make -j$(nproc)
sudo make install

# 3. 配置环境变量
export CURL_ROOT=/usr/local/curl-7.38.0
export LD_LIBRARY_PATH=$CURL_ROOT/lib:$LD_LIBRARY_PATH
```

#### 4.2.7 安装 OpenSSL 1.0.2

```bash
# 1. 下载 OpenSSL 1.0.2
wget https://www.openssl.org/source/openssl-1.0.2.tar.gz
tar -xzf openssl-1.0.2.tar.gz
cd openssl-1.0.2

# 2. 编译安装
./config --prefix=/usr/local/openssl-1.0.2 shared
make -j$(nproc)
sudo make install

# 3. 配置环境变量
export OPENSSL_ROOT=/usr/local/openssl-1.0.2
export LD_LIBRARY_PATH=$OPENSSL_ROOT/lib:$LD_LIBRARY_PATH
```

#### 4.2.8 安装 tcmalloc (gperftools)

```bash
# 1. 下载 gperftools 2.2.1
wget https://github.com/gperftools/gperftools/releases/download/gperftools-2.2.1/gperftools-2.2.1.tar.gz
tar -xzf gperftools-2.2.1.tar.gz
cd gperftools-2.2.1

# 2. 编译安装
./configure --prefix=/usr/local/gperftools-2.2.1
make -j$(nproc)
sudo make install

# 3. 配置环境变量
export TCMALLOC_ROOT=/usr/local/gperftools-2.2.1
export LD_PRELOAD=$TCMALLOC_ROOT/lib/libtcmalloc_minimal.so
```

### 4.3 配置项目环境变量

```bash
# 1. 设置项目根目录
export ServerRoot=/home/user/Server_2015021

# 2. 设置平台和配置
export Platform=x64
export Configuration=Debug  # 或 Release

# 3. 设置编译器
export CompilerSetting=gcc  # 或 clang

# 4. 将以上环境变量添加到 ~/.bashrc
echo "export ServerRoot=/home/user/Server_2015021" >> ~/.bashrc
echo "export Platform=x64" >> ~/.bashrc
echo "export Configuration=Debug" >> ~/.bashrc
echo "export CompilerSetting=gcc" >> ~/.bashrc
echo "export BOOST_ROOT=/usr/local/boost-1.55" >> ~/.bashrc
echo "export PROTOBUF_ROOT=/usr/local/protobuf-2.6.1" >> ~/.bashrc
echo "export MYSQL_CONNECTOR_ROOT=/usr/local/mysql-connector-c-6.1.11" >> ~/.bashrc
echo "export ICE_ROOT=/usr" >> ~/.bashrc
echo "export CURL_ROOT=/usr/local/curl-7.38.0" >> ~/.bashrc
echo "export OPENSSL_ROOT=/usr/local/openssl-1.0.2" >> ~/.bashrc
echo "export TCMALLOC_ROOT=/usr/local/gperftools-2.2.1" >> ~/.bashrc
echo "export LD_LIBRARY_PATH=\$BOOST_ROOT/lib:\$PROTOBUF_ROOT/lib:\$MYSQL_CONNECTOR_ROOT/lib:\$ICE_ROOT/lib:\$CURL_ROOT/lib:\$OPENSSL_ROOT/lib:\$TCMALLOC_ROOT/lib:/usr/local/lib:\$LD_LIBRARY_PATH" >> ~/.bashrc
source ~/.bashrc
```

### 4.4 生成 Protobuf C++ 代码

```bash
# 1. 切换到 ProtoFile 目录
cd $ServerRoot/ThirdFunc/ProtoFile

# 2. 生成 C++ 代码
protoc --cpp_out=../MsgLists *.proto

# 3. 检查生成的文件
ls ../MsgLists/*.pb.cc ../MsgLists/*.pb.h
```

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
- `libice.so`: Ice 核心库
- `libiceutil.so`: Ice 工具库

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
- 所有服务器组件都链接 `libtcmalloc_minimal.so`
- 通过 `LD_PRELOAD` 预加载

### 5.10 其他库

| 库名 | 用途 | 项目中的路径 |
|-----|------|-------------|
| **libevent** | 异步事件通知 | `ThirdFunc/libevent` |
| **Google Breakpad** | 崩溃转储生成 | `ThirdFunc/Google-Breakpad-master` |
| **Intel TBB** | 线程构建块 | `ThirdFunc/tbb` |
| **JSON** | JSON解析 | `ThirdFunc/json` |
| **TinyXML** | XML解析 | `ThirdFunc/tinyxml` |
| **libssh2** | SSH客户端 | `ThirdFunc/libssh2-1.4.3` |

---

## 6. 编译步骤

### 6.1 Linux 完整编译步骤

创建编译脚本 `build_all.sh`:

```bash
#!/bin/bash
# 编译脚本: build_all.sh

# 1. 设置环境变量
export ServerRoot=/home/user/Server_2015021
export Platform=x64
export Configuration=Debug
export CompilerSetting=gcc
export LD_LIBRARY_PATH=$BOOST_ROOT/lib:$PROTOBUF_ROOT/lib:$MYSQL_CONNECTOR_ROOT/lib:$ICE_ROOT/lib:$CURL_ROOT/lib:$OPENSSL_ROOT/lib:$TCMALLOC_ROOT/lib:/usr/local/lib:$LD_LIBRARY_PATH

# 2. 生成 Protobuf 代码
echo "=== 生成 Protobuf 代码 ==="
cd $ServerRoot/ThirdFunc/ProtoFile
protoc --cpp_out=../MsgLists *.proto

# 3. 编译 ELogging
echo "=== 编译 ELogging ==="
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)
if [ $? -ne 0 ]; then
    echo "ELogging 编译失败!"
    exit 1
fi

# 4. 编译 SceneServer
echo "=== 编译 SceneServer ==="
cd $ServerRoot/SceneServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)
if [ $? -ne 0 ]; then
    echo "SceneServer 编译失败!"
    exit 1
fi

# 5. 编译 CentralServer
echo "=== 编译 CentralServer ==="
cd $ServerRoot/CentralServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)
if [ $? -ne 0 ]; then
    echo "CentralServer 编译失败!"
    exit 1
fi

# 6. 编译 GateServer
echo "=== 编译 GateServer ==="
cd $ServerRoot/GateServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)
if [ $? -ne 0 ]; then
    echo "GateServer 编译失败!"
    exit 1
fi

# 7. 编译其他服务器 (LoginServer, LogServer, BalanceServer)
# 注意: 这些项目可能没有 CMakeLists.txt，需要手动编写或转换
echo "=== 编译完成! ==="
echo "输出路径: $ServerRoot/Bin/$Platform/$Configuration/"
ls -lh $ServerRoot/Bin/$Platform/$Configuration/
```

**执行编译**:
```bash
chmod +x build_all.sh
./build_all.sh
```

### 6.2 使用 CMake 编译各模块

#### 6.2.1 编译 ELogging (依赖库)

```bash
# 1. 创建构建目录
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j$(nproc)

# 4. 输出文件
ls ../$Platform/$Configuration/libELogging.so
```

#### 6.2.2 编译 SceneServer

```bash
# 1. 创建构建目录
cd $ServerRoot/SceneServer
mkdir -p build && cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j$(nproc)

# 4. 输出文件
ls ../Bin/$Platform/$Configuration/SSBattleMgr
```

#### 6.2.3 编译 CentralServer

```bash
# 1. 创建构建目录
cd $ServerRoot/CentralServer
mkdir -p build && cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j$(nproc)

# 4. 输出文件
ls ../Bin/$Platform/$Configuration/CSBattleMgr
```

#### 6.2.4 编译 GateServer

```bash
# 1. 创建构建目录
cd $ServerRoot/GateServer
mkdir -p build && cd build

# 2. 运行 CMake
cmake -DCMAKE_BUILD_TYPE=Debug ..

# 3. 编译
make -j$(nproc)

# 4. 输出文件
ls ../Bin/$Platform/$Configuration/libGSKernel.so
```

### 6.3 部分编译 (仅编译 SceneServer)

创建编译脚本 `build_sceneserver.sh`:

```bash
#!/bin/bash
# 部分编译脚本: build_sceneserver.sh

export ServerRoot=/home/user/Server_2015021
export Platform=x64
export Configuration=Debug

# 1. 编译 ELogging (依赖)
echo "=== 编译 ELogging ==="
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

# 2. 编译 SSBattleMgr
echo "=== 编译 SSBattleMgr ==="
cd $ServerRoot/SceneServer/SSBattleMgr
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

# 3. 检查输出
ls -lh $ServerRoot/Bin/$Platform/$Configuration/SSBattleMgr
echo "=== 编译完成! ==="
```

---

## 7. 常见问题排查

### 7.1 编译问题

#### 问题 1: 缺少头文件

**症状**:
```
fatal error: boost/asio.hpp: No such file or directory
```

**排查步骤**:
1. 检查 Boost 是否正确安装
2. 设置 `BOOST_ROOT` 环境变量
3. 在 CMakeLists.txt 中添加:
   ```cmake
   INCLUDE_DIRECTORIES($ENV{BOOST_ROOT}/include)
   ```

**解决方法**:
```bash
# 检查 Boost 安装
ls $BOOST_ROOT/include/boost/asio.hpp

# 如果不存在，重新安装 Boost
```

#### 问题 2: 找不到库文件

**症状**:
```
/usr/bin/ld: cannot find -lprotobuf
```

**排查步骤**:
1. 检查 Protobuf 是否正确安装
2. 设置 `LD_LIBRARY_PATH` 环境变量
3. 在 CMakeLists.txt 中添加:
   ```cmake
   LINK_DIRECTORIES($ENV{PROTOBUF_ROOT}/lib)
   ```

**解决方法**:
```bash
# 检查 Protobuf 安装
ls $PROTOBUF_ROOT/lib/libprotobuf.so

# 如果不存在，重新安装 Protobuf
```

#### 问题 3: C++11 特性不支持

**症状**:
```
error: 'shared_ptr' is not a member of 'std'
```

**排查步骤**:
1. 确保编译器支持 C++11 (GCC 4.8+, Clang 3.4+)
2. 在 CMakeLists.txt 中添加:
   ```cmake
   add_definitions(-std=c++11)
   ```
3. 如果使用 GCC, 启用 devtoolset-7:
   ```bash
   scl enable devtoolset-7 bash
   ```

### 7.2 运行时问题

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
```

#### 问题 2: 数据库连接失败

**症状**:
```
ERROR 2003 (HY000): Can't connect to MySQL server on 'localhost' (10061)
```

**解决方法**:
1. 检查 MySQL 服务是否启动
   ```bash
   sudo systemctl status mysql
   sudo systemctl start mysql
   ```
2. 检查连接参数 (主机、端口、用户名、密码)
3. 检查防火墙设置

### 7.3 性能问题

#### 问题 1: 内存泄漏

**排查工具**:
- Linux: Valgrind (memcheck)

**使用方法**:
```bash
# Linux: 使用 Valgrind 检测内存泄漏
valgrind --leak-check=full --show-leak-kinds=all ./SSBattleMgr
```

#### 问题 2: CPU 占用过高

**排查工具**:
- Linux: perf, gprof

**使用方法**:
```bash
# Linux: 使用 perf 采样分析
perf record -g ./SSBattleMgr
perf report
```

---

## 8. 附录

### 8.1 项目配置文件

#### 8.1.1 CMake 配置文件 (CMakeLists.txt)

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
ADD_EXECUTABLE(${PROJECT_NAME} ${DIR_SRCS})
TARGET_LINK_LIBRARIES(${PROJECT_NAME} ${LIBRARIES})
```

### 8.2 环境变量说明

| 环境变量 | 说明 | 示例 |
|---------|------|------|
| `ServerRoot` | 项目根目录 | `/home/user/Server_2015021` |
| `Platform` | 平台 (x64) | `x64` |
| `Configuration` | 配置 (Debug/Release) | `Debug` |
| `CompilerSetting` | 编译器 (gcc/clang) | `gcc` |
| `BOOST_ROOT` | Boost 安装目录 | `/usr/local/boost-1.55` |
| `PROTOBUF_ROOT` | Protobuf 安装目录 | `/usr/local/protobuf-2.6.1` |
| `MYSQL_CONNECTOR_ROOT` | MySQL Connector/C 目录 | `/usr/local/mysql-connector-c-6.1.11` |
| `ICE_ROOT` | ZeroC Ice 目录 | `/usr` |
| `CURL_ROOT` | libcurl 目录 | `/usr/local/curl-7.38.0` |
| `OPENSSL_ROOT` | OpenSSL 目录 | `/usr/local/openssl-1.0.2` |
| `TCMALLOC_ROOT` | gperftools 目录 | `/usr/local/gperftools-2.2.1` |
| `LD_LIBRARY_PATH` | 动态库搜索路径 | `$BOOST_ROOT/lib:$LD_LIBRARY_PATH` |

### 8.3 参考文档

| 文档 | 链接 |
|-----|------|
| CMake 文档 | https://cmake.org/documentation/ |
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

本文档详细介绍了 LastWar Server 2015021 C++ 工程在 Linux 环境下的编译方法，包括：

1. **Linux 环境**: 使用 CMake 2.8+ 和 GCC/Clang 编译
2. **依赖库**: 详细说明了所有第三方库的安装和配置方法
3. **编译步骤**: 提供了完整的编译脚本和 CMake 使用方法
4. **常见问题**: 提供了编译和运行时常见问题的排查方法

通过本文档，开发者可以快速搭建 Linux 编译环境，顺利编译和运行项目。

---

**文档结束**

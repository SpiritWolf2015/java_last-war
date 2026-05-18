# Linux Debian12 环境下使用 Docker 编译指南

> **文档版本**: v1.0  
> **创建日期**: 2026-05-18  
> **适用平台**: Linux Debian12 + Docker (Ubuntu 18.04 基础镜像)  
> **适用项目**: LastWar Server 2015021 (C++ SceneServer 及配套服务器)

---

## 目录

1. [项目概述](#1-项目概述)
2. [系统要求](#2-系统要求)
3. [Docker 环境搭建](#3-docker-环境搭建)
4. [编写 Dockerfile 构建编译环境镜像](#4-编写-dockerfile-构建编译环境镜像)
5. [使用 Docker 编译项目](#5-使用-docker-编译项目)
6. [使用 Docker Compose 管理服务](#6-使用-docker-compose-管理服务)
7. [常用 Docker 命令](#7-常用-docker-命令)
8. [常见问题排查](#8-常见问题排查)
9. [附录](#9-附录)
10. [总结](#10-总结)

---

## 1. 项目概述

### 1.1 工程简介

本项目是一款多人在线战斗游戏的服务器集群，包含以下核心服务器组件：

| 服务器组件 | 功能描述 | 输出类型 |
|-----------|---------|---------|
| **BalanceServer** | 负载均衡服务器 | 可执行文件 |
| **GateServer** | 网关服务器 | 动态库 (.so) + 控制台 |
| **CentralServer** | 中央服务器 | 可执行文件 |
| **SceneServer** | 场景服务器 | 可执行文件 |
| **LoginServer** | 登录服务器 | 可执行文件 |
| **LogServer** | 日志服务器 | 可执行文件 |
| **ELogging** | 公共日志库 | 动态库 (.so) |

### 1.2 技术栈

- **编程语言**: C++11
- **构建系统**: CMake 2.8+
- **编译器**: GCC 7.x (Ubuntu 18.04 默认)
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

### 1.3 为什么使用 Docker

1. **环境一致性**: 开发、测试、生产环境完全一致
2. **快速部署**: 几分钟内搭建完整的编译环境
3. **隔离性**: 不污染宿主系统环境
4. **可移植性**: 镜像可以在任何安装了 Docker 的机器上运行
5. **版本控制**: Dockerfile 可以版本控制，方便回溯和协作

---

## 2. 系统要求

### 2.1 Debian 12 宿主系统

| 组件 | 要求 | 推荐 |
|-----|------|------|
| **操作系统** | Debian 12 (Bookworm) | Debian 12 x86_64 |
| **Docker** | Docker CE 20.10+ | Docker CE 24.0+ |
| **Docker Compose** | 1.29+ | 2.20+ |
| **磁盘空间** | 20 GB (镜像+容器+源码) | 40 GB |
| **内存** | 8 GB | 16 GB+ |
| **CPU** | 4 核 | 8 核+ |

### 2.2 Docker 基础镜像

- **基础镜像**: Ubuntu 18.04 LTS (Bionic Beaver)
- **原因**: 
  - Ubuntu 18.04 长期支持到 2028 年
  - 默认 GCC 7.x 完美支持 C++11
  - 软件包丰富，依赖库安装方便
  - 社区支持好，文档齐全

---

## 3. Docker 环境搭建

### 3.1 安装 Docker CE (Debian 12)

```bash
# 1. 卸载旧版本
sudo apt-get remove -y docker docker-engine docker.io containerd runc

# 2. 更新软件包索引
sudo apt-get update

# 3. 安装依赖
sudo apt-get install -y \
    ca-certificates \
    curl \
    gnupg \
    lsb-release

# 4. 添加 Docker 官方 GPG 密钥
sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/debian/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
sudo chmod a+r /etc/apt/keyrings/docker.gpg

# 5. 添加 Docker 仓库
echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/debian \
  $(lsb_release -cs) stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null

# 6. 安装 Docker CE
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin

# 7. 验证安装
sudo docker --version
sudo docker compose version

# 8. 启动 Docker 服务
sudo systemctl start docker
sudo systemctl enable docker

# 9. 将当前用户添加到 docker 组（避免每次使用 sudo）
sudo usermod -aG docker $USER
newgrp docker

# 10. 验证 Docker 运行正常
docker run hello-world
```

### 3.2 配置 Docker 镜像加速（可选，推荐国内用户）

```bash
# 1. 创建 Docker 配置目录
sudo mkdir -p /etc/docker

# 2. 配置镜像加速器
sudo tee /etc/docker/daemon.json <<-'EOF'
{
  "registry-mirrors": [
    "https://docker.mirrors.ustc.edu.cn",
    "https://hub-mirror.c.163.com"
  ],
  "log-driver": "json-file",
  "log-opts": {
    "max-size": "100m",
    "max-file": "3"
  }
}
EOF

# 3. 重新加载配置并重启 Docker
sudo systemctl daemon-reload
sudo systemctl restart docker

# 4. 验证镜像加速是否生效
docker info | grep -A 5 "Registry Mirrors"
```

### 3.3 配置 Docker 资源限制（可选）

```bash
# 1. 编辑 Docker 服务配置
sudo systemctl edit docker.service

# 2. 添加以下内容（根据实际情况调整）
[Service]
ExecStart=
ExecStart=/usr/bin/dockerd --host=fd:// --host=unix:///var/run/docker.sock --memory=16g --cpus=8

# 3. 重新加载配置并重启 Docker
sudo systemctl daemon-reload
sudo systemctl restart docker
```

---

## 4. 编写 Dockerfile 构建编译环境镜像

### 4.1 基础镜像 Dockerfile (Ubuntu 18.04)

在项目根目录创建 `Dockerfile`:

```dockerfile
# Dockerfile for LastWar Server 2015021 C++ Compilation Environment
# Base Image: Ubuntu 18.04 LTS

FROM ubuntu:18.04

LABEL maintainer="your-email@example.com"
LABEL description="LastWar Server 2015021 C++ Compilation Environment with GCC 7, CMake 3.10, and all dependencies"

# 1. 安装基础工具
RUN apt-get update && apt-get install -y \
    wget \
    curl \
    git \
    vim \
    unzip \
    tar \
    build-essential \
    automake \
    autoconf \
    libtool \
    pkg-config \
    software-properties-common \
    && rm -rf /var/lib/apt/lists/*

# 2. 安装 GCC 7 (Ubuntu 18.04 默认)
# 无需额外安装，build-essential 已包含 GCC 7

# 3. 安装 CMake 3.10+
RUN apt-get update && apt-get install -y cmake && \
    cmake --version && \
    rm -rf /var/lib/apt/lists/*

# 4. 安装 Python 2.7 (Protobuf 代码生成需要)
RUN apt-get update && apt-get install -y python python-dev && \
    python --version && \
    rm -rf /var/lib/apt/lists/*

# 5. 安装 Boost 1.55
RUN cd /tmp && \
    wget https://sourceforge.net/projects/boost/files/boost/1.55.0/boost_1_55_0.tar.gz && \
    tar -xzf boost_1_55_0.tar.gz && \
    cd boost_1_55_0 && \
    ./bootstrap.sh --prefix=/usr/local/boost-1.55 && \
    ./b2 link=static runtime-link=shared threading=multi variant=debug,release install && \
    rm -rf /tmp/boost_1_55_0*

# 6. 安装 Protobuf 2.6.1
RUN cd /tmp && \
    wget https://github.com/protocolbuffers/protobuf/releases/download/v2.6.1/protobuf-2.6.1.tar.gz && \
    tar -xzf protobuf-2.6.1.tar.gz && \
    cd protobuf-2.6.1 && \
    ./configure --prefix=/usr/local/protobuf-2.6.1 && \
    make -j$(nproc) && \
    make install && \
    rm -rf /tmp/protobuf-2.6.1*

# 7. 安装 MySQL Connector/C 6.1
RUN cd /tmp && \
    wget https://downloads.mysql.com/archives/get/file/mysql-connector-c-6.1.11-linux-glibc2.12-x86_64.tar.gz && \
    tar -xzf mysql-connector-c-6.1.11-linux-glibc2.12-x86_64.tar.gz && \
    mv mysql-connector-c-6.1.11-linux-glibc2.12-x86_64 /usr/local/mysql-connector-c-6.1.11 && \
    rm -rf /tmp/mysql-connector-c-6.1.11*

# 8. 安装 ZeroC Ice 3.5
RUN apt-get update && \
    apt-get install -y libzeroc-ice35 libzeroc-ice35-dev && \
    rm -rf /var/lib/apt/lists/*

# 9. 安装 hiredis (Redis 客户端)
RUN cd /tmp && \
    git clone https://github.com/redis/hiredis.git && \
    cd hiredis && \
    git checkout v0.13.3 && \
    make -j$(nproc) && \
    make install && \
    rm -rf /tmp/hiredis

# 10. 安装 libcurl 7.38.0
RUN cd /tmp && \
    wget https://curl.haxx.se/download/curl-7.38.0.tar.gz && \
    tar -xzf curl-7.38.0.tar.gz && \
    cd curl-7.38.0 && \
    ./configure --prefix=/usr/local/curl-7.38.0 --with-ssl && \
    make -j$(nproc) && \
    make install && \
    rm -rf /tmp/curl-7.38.0*

# 11. 安装 OpenSSL 1.0.2
RUN cd /tmp && \
    wget https://www.openssl.org/source/openssl-1.0.2.tar.gz && \
    tar -xzf openssl-1.0.2.tar.gz && \
    cd openssl-1.0.2 && \
    ./config --prefix=/usr/local/openssl-1.0.2 shared && \
    make -j$(nproc) && \
    make install && \
    rm -rf /tmp/openssl-1.0.2*

# 12. 安装 tcmalloc (gperftools)
RUN cd /tmp && \
    wget https://github.com/gperftools/gperftools/releases/download/gperftools-2.2.1/gperftools-2.2.1.tar.gz && \
    tar -xzf gperftools-2.2.1.tar.gz && \
    cd gperftools-2.2.1 && \
    ./configure --prefix=/usr/local/gperftools-2.2.1 && \
    make -j$(nproc) && \
    make install && \
    rm -rf /tmp/gperftools-2.2.1*

# 13. 配置环境变量
ENV ServerRoot=/workspace/Server_2015021
ENV Platform=x64
ENV Configuration=Debug
ENV CompilerSetting=gcc
ENV BOOST_ROOT=/usr/local/boost-1.55
ENV PROTOBUF_ROOT=/usr/local/protobuf-2.6.1
ENV MYSQL_CONNECTOR_ROOT=/usr/local/mysql-connector-c-6.1.11
ENV ICE_ROOT=/usr
ENV CURL_ROOT=/usr/local/curl-7.38.0
ENV OPENSSL_ROOT=/usr/local/openssl-1.0.2
ENV TCMALLOC_ROOT=/usr/local/gperftools-2.2.1
ENV LD_LIBRARY_PATH=$BOOST_ROOT/lib:$PROTOBUF_ROOT/lib:$MYSQL_CONNECTOR_ROOT/lib:$ICE_ROOT/lib:$CURL_ROOT/lib:$OPENSSL_ROOT/lib:$TCMALLOC_ROOT/lib:/usr/local/lib:$LD_LIBRARY_PATH
ENV PATH=$PROTOBUF_ROOT/bin:$PATH

# 14. 创建工作目录
WORKDIR $ServerRoot

# 15. 默认 Shell
SHELL ["/bin/bash", "-c"]

CMD ["/bin/bash"]
```

### 4.2 构建镜像

```bash
# 1. 切换到项目根目录
cd /home/user/Server_2015021

# 2. 构建镜像
docker build -t lastwar-build-env:latest .

# 3. 查看构建的镜像
docker images | grep lastwar-build-env

# 4. 导出镜像（可选，用于分发）
docker save -o lastwar-build-env.tar lastwar-build-env:latest

# 5. 导入镜像（在另一台机器上）
docker load -i lastwar-build-env.tar
```

### 4.3 多阶段构建 Dockerfile (可选，用于优化镜像大小)

```dockerfile
# 第一阶段: 构建编译环境
FROM ubuntu:18.04 AS builder

# ... (安装所有依赖，编译项目)

# 第二阶段: 仅保留运行时依赖
FROM ubuntu:18.04

COPY --from=builder /usr/local/boost-1.55 /usr/local/boost-1.55
COPY --from=builder /usr/local/protobuf-2.6.1 /usr/local/protobuf-2.6.1
# ... (仅复制运行时需要的库和可执行文件)

# 运行可执行文件
CMD ["/workspace/Server_2015021/Bin/x64/Debug/SSBattleMgr"]
```

---

## 5. 使用 Docker 编译项目

### 5.1 启动容器并编译

#### 方法一: 交互式编译 (推荐用于开发调试)

```bash
# 1. 启动容器 (挂载项目目录到容器)
docker run -it --name lastwar-builder \
    -v /home/user/Server_2015021:/workspace/Server_2015021 \
    lastwar-build-env:latest \
    /bin/bash

# 2. 进入容器后，生成 Protobuf C++ 代码
cd $ServerRoot/ThirdFunc/ProtoFile
protoc --cpp_out=../MsgLists *.proto

# 3. 编译 ELogging
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

# 4. 编译 SceneServer
cd $ServerRoot/SceneServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

# 5. 编译其他组件...
```

#### 方法二: 执行编译脚本 (推荐用于自动化构建)

1. 在项目根目录创建 `docker_build.sh`:

```bash
#!/bin/bash
# docker_build.sh: 在 Docker 容器中编译项目的脚本

set -e  # 遇到错误立即退出

echo "=== 设置环境变量 ==="
export ServerRoot=/workspace/Server_2015021
export Platform=x64
export Configuration=Debug
export CompilerSetting=gcc
export BOOST_ROOT=/usr/local/boost-1.55
export PROTOBUF_ROOT=/usr/local/protobuf-2.6.1
export MYSQL_CONNECTOR_ROOT=/usr/local/mysql-connector-c-6.1.11
export ICE_ROOT=/usr
export CURL_ROOT=/usr/local/curl-7.38.0
export OPENSSL_ROOT=/usr/local/openssl-1.0.2
export TCMALLOC_ROOT=/usr/local/gperftools-2.2.1
export LD_LIBRARY_PATH=$BOOST_ROOT/lib:$PROTOBUF_ROOT/lib:$MYSQL_CONNECTOR_ROOT/lib:$ICE_ROOT/lib:$CURL_ROOT/lib:$OPENSSL_ROOT/lib:$TCMALLOC_ROOT/lib:/usr/local/lib:$LD_LIBRARY_PATH

echo "=== 生成 Protobuf C++ 代码 ==="
cd $ServerRoot/ThirdFunc/ProtoFile
protoc --cpp_out=../MsgLists *.proto

echo "=== 编译 ELogging ==="
cd $ServerRoot/ELogging/ELogging
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

echo "=== 编译 SceneServer ==="
cd $ServerRoot/SceneServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

echo "=== 编译 CentralServer ==="
cd $ServerRoot/CentralServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

echo "=== 编译 GateServer ==="
cd $ServerRoot/GateServer
mkdir -p build && cd build
cmake -DCMAKE_BUILD_TYPE=Debug ..
make -j$(nproc)

echo "=== 编译完成! ==="
echo "输出路径: $ServerRoot/Bin/$Platform/$Configuration/"
ls -lh $ServerRoot/Bin/$Platform/$Configuration/
```

2. 执行编译:

```bash
# 使用 docker run 执行编译脚本
docker run --rm \
    -v /home/user/Server_2015021:/workspace/Server_2015021 \
    lastwar-build-env:latest \
    /bin/bash /workspace/Server_2015021/docker_build.sh

# 编译完成后，可执行文件将出现在宿主机的 /home/user/Server_2015021/Bin/ 目录下
```

### 5.2 在运行的容器中编译

```bash
# 1. 启动容器 (后台运行)
docker run -d --name lastwar-builder \
    -v /home/user/Server_2015021:/workspace/Server_2015021 \
    lastwar-build-env:latest \
    tail -f /dev/null

# 2. 进入容器
docker exec -it lastwar-builder /bin/bash

# 3. 在容器中编译项目
cd /workspace/Server_2015021
bash docker_build.sh

# 4. 退出容器
exit

# 5. 停止并删除容器 (完成后)
docker stop lastwar-builder
docker rm lastwar-builder
```

---

## 6. 使用 Docker Compose 管理服务

对于需要同时运行多个服务器组件的场景，可以使用 Docker Compose。

### 6.1 编写 docker-compose.yml

在项目根目录创建 `docker-compose.yml`:

```yaml
version: '3.8'

services:
  # 编译环境服务
  builder:
    build:
      context: .
      dockerfile: Dockerfile
    image: lastwar-build-env:latest
    container_name: lastwar-builder
    volumes:
      - .:/workspace/Server_2015021
    working_dir: /workspace/Server_2015021
    command: tail -f /dev/null  # 保持容器运行
    networks:
      - lastwar-network

  # 数据库服务 (MySQL)
  mysql:
    image: mysql:5.7
    container_name: lastwar-mysql
    environment:
      MYSQL_ROOT_PASSWORD: rootpassword
      MYSQL_DATABASE: lastwar
      MYSQL_USER: lastwar
      MYSQL_PASSWORD: lastwar123
    ports:
      - "3306:3306"
    volumes:
      - mysql-data:/var/lib/mysql
    networks:
      - lastwar-network

  # Redis 服务 (缓存)
  redis:
    image: redis:6.2
    container_name: lastwar-redis
    ports:
      - "6379:6379"
    volumes:
      - redis-data:/data
    networks:
      - lastwar-network

  # SceneServer 服务 (运行编译后的可执行文件)
  sceneserver:
    image: lastwar-build-env:latest
    container_name: lastwar-sceneserver
    depends_on:
      - mysql
      - redis
    volumes:
      - .:/workspace/Server_2015021
    working_dir: /workspace/Server_2015021/Bin/x64/Debug
    command: ./SSBattleMgr
    ports:
      - "8080:8080"
    networks:
      - lastwar-network

networks:
  lastwar-network:
    driver: bridge

volumes:
  mysql-data:
  redis-data:
```

### 6.2 使用 Docker Compose 构建和启动服务

```bash
# 1. 构建镜像 (如果需要)
docker compose build

# 2. 启动所有服务 (后台运行)
docker compose up -d

# 3. 查看服务状态
docker compose ps

# 4. 查看日志
docker compose logs -f builder
docker compose logs -f sceneserver

# 5. 进入 builder 容器编译项目
docker compose exec builder /bin/bash
cd /workspace/Server_2015021
bash docker_build.sh

# 6. 停止所有服务
docker compose down

# 7. 停止并删除卷 (清除数据)
docker compose down -v
```

---

## 7. 常用 Docker 命令

| 命令 | 说明 | 示例 |
|-----|------|------|
| `docker build` | 构建镜像 | `docker build -t myimage:latest .` |
| `docker images` | 列出本地镜像 | `docker images \| grep lastwar` |
| `docker rmi` | 删除镜像 | `docker rmi lastwar-build-env:latest` |
| `docker tag` | 标记镜像 | `docker tag myimage:latest myrepo/myimage:v1.0` |
| `docker push` | 推送镜像到仓库 | `docker push myrepo/myimage:v1.0` |
| `docker pull` | 从仓库拉取镜像 | `docker pull myrepo/myimage:v1.0` |
| `docker save` | 导出镜像到文件 | `docker save -o myimage.tar myimage:latest` |
| `docker load` | 从文件导入镜像 | `docker load -i myimage.tar` |
| `docker run` | 运行容器 | `docker run -it --name mycontainer myimage:latest /bin/bash` |
| `docker ps` | 列出运行中的容器 | `docker ps` |
| `docker ps -a` | 列出所有容器 | `docker ps -a` |
| `docker start` | 启动容器 | `docker start mycontainer` |
| `docker stop` | 停止容器 | `docker stop mycontainer` |
| `docker restart` | 重启容器 | `docker restart mycontainer` |
| `docker rm` | 删除容器 | `docker rm mycontainer` |
| `docker exec` | 在运行中的容器中执行命令 | `docker exec -it mycontainer /bin/bash` |
| `docker logs` | 查看容器日志 | `docker logs -f mycontainer` |
| `docker cp` | 在容器和宿主机之间复制文件 | `docker cp mycontainer:/path/to/file .` |
| `docker volume` | 管理卷 | `docker volume ls` |
| `docker volume create` | 创建卷 | `docker volume create myvolume` |
| `docker volume rm` | 删除卷 | `docker volume rm myvolume` |
| `docker network` | 管理网络 | `docker network ls` |
| `docker network create` | 创建网络 | `docker network create mynetwork` |
| `docker network rm` | 删除网络 | `docker network rm mynetwork` |
| `docker compose up` | 启动 Compose 服务 | `docker compose up -d` |
| `docker compose down` | 停止并删除 Compose 服务 | `docker compose down` |
| `docker compose ps` | 查看 Compose 服务状态 | `docker compose ps` |
| `docker compose logs` | 查看 Compose 服务日志 | `docker compose logs -f` |
| `docker system df` | 查看 Docker 磁盘使用情况 | `docker system df` |
| `docker system prune` | 清理未使用的资源 | `docker system prune -a` |

---

## 8. 常见问题排查

### 8.1 Docker 安装问题

#### 问题 1: 无法安装 Docker (依赖冲突)

**错误信息**:
```
The following packages have unmet dependencies:
 docker-ce : Depends: containerd.io (>= 1.4.1) but it is not going to be installed
```

**解决方法**:
```bash
# 1. 手动安装 containerd.io
sudo apt-get update
sudo apt-get install -y containerd.io

# 2. 如果仍然失败，尝试安装特定版本
sudo apt-get install -y docker-ce=<VERSION> docker-ce-cli=<VERSION> containerd.io
```

#### 问题 2: Docker 服务无法启动

**错误信息**:
```
Failed to start docker.service: Unit docker.service not found.
```

**解决方法**:
```bash
# 1. 重新安装 Docker
sudo apt-get remove -y docker-ce docker-ce-cli containerd.io
sudo apt-get install -y docker-ce docker-ce-cli containerd.io

# 2. 检查 Docker 服务状态
sudo systemctl status docker.service

# 3. 查看详细日志
sudo journalctl -u docker.service
```

### 8.2 镜像构建问题

#### 问题 1: 镜像构建失败 (网络超时)

**错误信息**:
```
E: Failed to fetch http://archive.ubuntu.com/ubuntu/pool/main/...  Connection timed out
```

**解决方法**:
1. 使用国内镜像加速器（参考 3.2 节）
2. 设置代理:
   ```bash
   # 配置 Docker 代理
   sudo mkdir -p /etc/systemd/system/docker.service.d
   sudo tee /etc/systemd/system/docker.service.d/http-proxy.conf <<EOF
   [Service]
   Environment="HTTP_PROXY=http://proxy.example.com:8080"
   Environment="HTTPS_PROXY=http://proxy.example.com:8080"
   Environment="NO_PROXY=localhost,127.0.0.1"
   EOF
   sudo systemctl daemon-reload
   sudo systemctl restart docker
   ```

#### 问题 2: 磁盘空间不足

**错误信息**:
```
no space left on device
```

**解决方法**:
```bash
# 1. 查看 Docker 磁盘使用情况
docker system df

# 2. 清理未使用的镜像、容器、卷
docker system prune -a

# 3. 清理特定资源
docker image prune -a  # 删除所有未使用的镜像
docker container prune  # 删除所有已停止的容器
docker volume prune     # 删除所有未使用的卷

# 4. 如果仍然空间不足，添加新磁盘并迁移 Docker 数据目录
sudo systemctl stop docker
sudo mv /var/lib/docker /new/path/docker
sudo ln -s /new/path/docker /var/lib/docker
sudo systemctl start docker
```

### 8.3 容器运行问题

#### 问题 1: 容器内无法访问网络

**错误信息**:
```
curl: (6) Could not resolve host
```

**解决方法**:
1. 检查 Docker DNS 配置
   ```bash
   # 查看 Docker DNS 配置
   docker run --rm busybox nslookup google.com
   
   # 如果失败，配置 DNS
   sudo tee /etc/docker/daemon.json <<-'EOF'
   {
     "dns": ["8.8.8.8", "114.114.114.114"]
   }
   EOF
   sudo systemctl daemon-reload
   sudo systemctl restart docker
   ```

#### 问题 2: 挂载目录失败 (权限问题)

**错误信息**:
```
permission denied
```

**解决方法**:
1. 检查 SELinux 状态 (Debian 默认不启用，但如果是 RHEL/CentOS)
   ```bash
   getenforce
   # 如果是 Enforcing，临时关闭
   sudo setenforce 0
   # 永久关闭（需要重启）
   sudo sed -i 's/SELINUX=enforcing/SELINUX=disabled/g' /etc/selinux/config
   ```

2. 使用 `--privileged` 参数运行容器
   ```bash
   docker run -it --privileged --name mycontainer myimage:latest /bin/bash
   ```

3. 检查宿主机目录权限
   ```bash
   # 确保当前用户有权限访问挂载的目录
   sudo chown -R $USER:$USER /home/user/Server_2015021
   chmod -R 755 /home/user/Server_2015021
   ```

---

## 9. 附录

### 9.1 Dockerfile 最佳实践

1. **使用 .dockerignore 文件**
   ```
   # .dockerignore
   .git
   .gitignore
   *.md
   build/
   Bin/
   .vscode/
   ```

2. **合并 RUN 指令减少镜像层数**
   ```dockerfile
   # 不推荐
   RUN apt-get update
   RUN apt-get install -y wget
   RUN apt-get install -y curl
   
   # 推荐
   RUN apt-get update && apt-get install -y \
       wget \
       curl \
       && rm -rf /var/lib/apt/lists/*
   ```

3. **使用多阶段构建减小镜像大小**
   ```dockerfile
   # 第一阶段: 编译
   FROM ubuntu:18.04 AS builder
   RUN apt-get update && apt-get install -y build-essential
   COPY . /app
   WORKDIR /app
   RUN make
   
   # 第二阶段: 运行
   FROM ubuntu:18.04
   COPY --from=builder /app/executable /usr/local/bin/
   CMD ["executable"]
   ```

### 9.2 环境变量说明

| 环境变量 | 说明 | 示例 |
|---------|------|------|
| `ServerRoot` | 项目根目录 | `/workspace/Server_2015021` |
| `Platform` | 平台 (x64) | `x64` |
| `Configuration` | 配置 (Debug/Release) | `Debug` |
| `CompilerSetting` | 编译器 (gcc) | `gcc` |
| `BOOST_ROOT` | Boost 安装目录 | `/usr/local/boost-1.55` |
| `PROTOBUF_ROOT` | Protobuf 安装目录 | `/usr/local/protobuf-2.6.1` |
| `MYSQL_CONNECTOR_ROOT` | MySQL Connector/C 目录 | `/usr/local/mysql-connector-c-6.1.11` |
| `ICE_ROOT` | ZeroC Ice 目录 | `/usr` |
| `CURL_ROOT` | libcurl 目录 | `/usr/local/curl-7.38.0` |
| `OPENSSL_ROOT` | OpenSSL 目录 | `/usr/local/openssl-1.0.2` |
| `TCMALLOC_ROOT` | gperftools 目录 | `/usr/local/gperftools-2.2.1` |
| `LD_LIBRARY_PATH` | 动态库搜索路径 | `$BOOST_ROOT/lib:$LD_LIBRARY_PATH` |
| `PATH` | 可执行文件搜索路径 | `$PROTOBUF_ROOT/bin:$PATH` |

### 9.3 参考文档

| 文档 | 链接 |
|-----|------|
| Docker 官方文档 | https://docs.docker.com/ |
| Docker Compose 文档 | https://docs.docker.com/compose/ |
| Ubuntu 18.04 文档 | https://docs.ubuntu.com/18.04/ |
| CMake 文档 | https://cmake.org/documentation/ |
| Boost 文档 | https://www.boost.org/doc/libs/1_55_0/ |
| Protocol Buffers 文档 | https://developers.google.com/protocol-buffers/docs/cpptutorial |
| ZeroC Ice 文档 | https://doc.zeroc.com/ice/3.5/ |

### 9.4 联系信息

如有问题，请联系：

- **项目负责人**: [姓名]
- **电子邮件**: [email]
- **技术支持**: [联系方式]

---

## 10. 总结

本文档详细介绍了在 Linux Debian 12 环境下使用 Docker (基于 Ubuntu 18.04 基础镜像) 搭建 LastWar Server 2015021 C++ 工程编译环境的方法，包括：

1. **Docker 环境搭建**: 在 Debian 12 上安装和配置 Docker CE
2. **Dockerfile 编写**: 基于 Ubuntu 18.04 构建完整的编译环境镜像
3. **使用 Docker 编译**: 交互式编译和自动化编译脚本
4. **Docker Compose**: 管理多个服务（编译环境、数据库、缓存、服务器）
5. **常用命令**: 提供了完整的 Docker 和 Docker Compose 命令参考
6. **常见问题**: 提供了 Docker 安装、镜像构建、容器运行常见问题的排查方法

通过本文档，开发者可以在 Debian 12 系统上快速搭建基于 Docker 的编译环境，顺利编译和运行项目。

---

**文档结束**

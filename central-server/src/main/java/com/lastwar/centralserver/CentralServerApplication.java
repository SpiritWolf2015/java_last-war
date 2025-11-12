package com.lastwar.centralserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * CentralServer应用程序主类
 * 负责协调各个游戏服务器之间的通信和数据同步
 */
@SpringBootApplication
public class CentralServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CentralServerApplication.class, args);
    }
}
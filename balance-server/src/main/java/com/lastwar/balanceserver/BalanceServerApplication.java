package com.lastwar.balanceserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * BalanceServer应用程序主类
 * 负责负载均衡和服务器资源分配
 */
@SpringBootApplication
public class BalanceServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(BalanceServerApplication.class, args);
    }
}
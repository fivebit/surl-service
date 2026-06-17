package com.fivebit;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 短链接服务启动入口
 *
 * Spring Boot 应用，集成 MyBatis、Redis（Jedis）、PostgreSQL。
 * 服务端口：8906（在 application.yml 中配置）
 */
@SpringBootApplication
@MapperScan("com.fivebit.dao")
@EnableConfigurationProperties
public class UrlApplication {

    public static void main(String[] args) {
        SpringApplication.run(UrlApplication.class, args);
    }
}

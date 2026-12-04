package com.boxtool;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 工具百宝箱服务端启动类。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class BoxServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(BoxServerApplication.class, args);
    }
}

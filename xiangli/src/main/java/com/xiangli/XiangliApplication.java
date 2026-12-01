package com.xiangli;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@MapperScan("com.xiangli.mapper")
@SpringBootApplication
public class XiangliApplication {

    public static void main(String[] args) {
        SpringApplication.run(XiangliApplication.class, args);
    }

}

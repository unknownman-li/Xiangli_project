package com.xiangli.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson客户端配置类
 */
@Configuration // 必须加，否则Spring不会扫描这个类，@Bean不生效
public class RedissonConfig {

    @Bean
    public RedissonClient redissonClient() {
        // 配置
        Config config = new Config();
        // 单机模式，地址和application.yaml里的spring.redis对应
        config.useSingleServer().setAddress("redis://127.0.0.1:6379");
        // 注意：这里要传上面配好的config，不能new新的Config！
        return Redisson.create(config);
    }
}

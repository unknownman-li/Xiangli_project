package com.xiangli;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;

/**
 * UV统计测试：模拟百万用户访问，验证HyperLogLog的统计效果
 * 可用 redis-cli 对比内存占用：memory usage hl2 / memory usage hl1(用Set存同样数据时)
 */
@SpringBootTest
class UVTest {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void testHyperLogLog() {
        // 每1000个用户为一批，批量写入
        String[] values = new String[1000];
        int j = 0;
        for (int i = 0; i < 1000000; i++) {
            j = i % 1000;
            values[j] = "user_" + i;
            if (j == 999) {
                // 发送这1000个user的访问记录到HyperLogLog
                stringRedisTemplate.opsForHyperLogLog().add("hl2", values);
            }
        }
        // 统计HyperLogLog中的UV量（100万用户的统计误差应在1%以内）
        Long count = stringRedisTemplate.opsForHyperLogLog().size("hl2");
        System.out.println("count = " + count);
    }
}

package com.xiangli;

import com.xiangli.entity.Shop;
import com.xiangli.service.impl.ShopServiceImpl;
import com.xiangli.utils.RedisIdWorker;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@SpringBootTest
class XiangliApplicationTests {

    @Resource
    private ShopServiceImpl shopService;
    @Resource
    StringRedisTemplate stringRedisTemplate;
    @Resource
    private RedisIdWorker redisIdWorker;

    /**
     * 线程池：并发测试用，300个线程对应下面300个任务
     */
    private final ExecutorService es = Executors.newFixedThreadPool(300);

    /**
     * 预热缓存：将商铺1以"逻辑过期"形式写入Redis，20秒后逻辑过期
     */
    @Test
    void testSaveShop() throws InterruptedException {
        shopService.saveShop2Redis(1L, 20L);
    }

    /**
     * 并发测试RedisIdWorker.nextId()生成全局唯一ID：
     * 300个线程 × 每个线程循环100次 = 共生成30000个ID，
     * 用CountDownLatch让主线程等所有子线程跑完后，统计总耗时。
     * 结果：所有ID应该都不重复（唯一性），且能感知生成速度。
     */
    @Test
    void testIdWorker() throws InterruptedException {
        // 1.创建"信号枪"：计数器初始值=300，表示要等300个任务全部完成
        CountDownLatch latch = new CountDownLatch(300);

        // 2.定义每个线程要执行的任务：
        //   循环100次调用nextId生成ID并打印，最后把计数器减1
        Runnable task = () -> {
            for (int i = 0; i < 100; i++) {
                long id = redisIdWorker.nextId("order");
                System.out.println("id = " + id);
            }
            // 任务结束，计数器-1（相当于放一枪）
            latch.countDown();
        };

        // 3.记录开始时间
        long begin = System.currentTimeMillis();

        // 4.提交300个任务到线程池，让它们并发执行
        for (int i = 0; i < 300; i++) {
            es.submit(task);
        }

        // 5.主线程阻塞等待，直到计数器归零（300个任务全部执行完）
        latch.await();

        // 6.记录结束时间，打印总耗时
        long end = System.currentTimeMillis();
        System.out.println("time = " + (end - begin));
    }

    @Test
    void loadShopData(){
        // 查询所有店铺
        List<Shop> list = shopService.list();
        // 按店铺类型分组
        Map<Long, List<Shop>> map = list.stream().collect(Collectors.groupingBy(Shop::getTypeId));
        // 写入 Redis GEO
        for (Map.Entry<Long, List<Shop>> entry : map.entrySet()) {
            // GEO Key：shop:geo:typeId
            Long typeId = entry.getKey();
            String key = "shop:geo:" + typeId;
            List<Shop> value = entry.getValue();
            // GEOADD key 经度 纬度 member
            List<RedisGeoCommands.GeoLocation<String>> locations =
                    new ArrayList<>(value.size());
            for (Shop shop : value) {
                locations.add(
                        new RedisGeoCommands.GeoLocation<>(
                                shop.getId().toString(),
                                new Point(shop.getX(), shop.getY())
                        )
                );
            }
            // 批量添加店铺坐标到 Redis GEO
            stringRedisTemplate.opsForGeo().add(key, locations);
        }
    }
}

package com.xiangli.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.google.common.util.concurrent.RateLimiter;
import com.xiangli.dto.Result;
import com.xiangli.entity.SeckillVoucher;
import com.xiangli.entity.VoucherOrder;
import com.xiangli.mapper.VoucherOrderMapper;
import com.xiangli.mq.MQSender;
import com.xiangli.service.ISeckillVoucherService;
import com.xiangli.service.IVoucherOrderService;
import com.xiangli.utils.RedisIdWorker;
import com.xiangli.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static com.xiangli.utils.RedisConstants.SECKILL_STOCK_KEY;

@Slf4j
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private RedisIdWorker redisIdWorker;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private MQSender mqSender;

    // 令牌桶限流：每秒生成10个令牌，突发流量直接快速失败
    private final RateLimiter rateLimiter = RateLimiter.create(10);

    // 加载Lua脚本：原子判断库存 + 一人一单 + 扣库存
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        // 0.令牌桶限流：最多1秒内拿不到令牌就拒绝（防止瞬时流量打垮服务）
        if (!rateLimiter.tryAcquire(1000, TimeUnit.MILLISECONDS)) {
            return Result.fail("目前网络正忙，请重试");
        }
        // 1.查券+判断秒杀时间（这步Lua做不了，放Java里）
        SeckillVoucher voucher = seckillVoucherService.getById(voucherId);
        if (voucher == null) {
            return Result.fail("优惠券不存在");
        }
        if (voucher.getBeginTime().isAfter(LocalDateTime.now())) {
            return Result.fail("秒杀尚未开始！");
        }
        if (voucher.getEndTime().isBefore(LocalDateTime.now())) {
            return Result.fail("秒杀已经结束！");
        }
        // 1.5.兜底：Redis 重启或被清空后库存 key 会丢，Lua 里 tonumber(nil) 会直接抛错
        //     这里按数据库库存回填一次，保证脚本拿到的一定是数字
        String stockKey = SECKILL_STOCK_KEY + voucherId;
        if (!Boolean.TRUE.equals(stringRedisTemplate.hasKey(stockKey))) {
            stringRedisTemplate.opsForValue().setIfAbsent(stockKey, String.valueOf(voucher.getStock()));
            log.warn("秒杀库存 key 缺失，已按数据库库存回填：{} = {}", stockKey, voucher.getStock());
        }
        // 2.执行Lua脚本：Redis原子判断库存+一人一单+扣库存
        //    返回1=库存不足，2=重复下单，0=成功
        Long userId = UserHolder.getUser().getId();
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(), userId.toString());
        if (result == null || result.intValue() != 0) {
            int r = result == null ? 1 : result.intValue();
            return Result.fail(r == 1 ? "库存不足" : "不能重复下单");
        }
        // 3.有购买资格：组装订单，发送MQ消息异步写库
        VoucherOrder voucherOrder = new VoucherOrder();
        long orderId = redisIdWorker.nextId("order");
        voucherOrder.setId(orderId);
        voucherOrder.setUserId(userId);
        voucherOrder.setVoucherId(voucherId);
        mqSender.sendSeckillMessage(JSONUtil.toJsonStr(voucherOrder));
        // 4.返回订单id（消息由MQ消费者异步落库）
        return Result.ok(orderId);
    }
}

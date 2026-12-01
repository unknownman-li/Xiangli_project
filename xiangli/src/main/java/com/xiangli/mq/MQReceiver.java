package com.xiangli.mq;

import cn.hutool.json.JSONUtil;
import com.xiangli.config.RabbitMQTopicConfig;
import com.xiangli.entity.VoucherOrder;
import com.xiangli.service.ISeckillVoucherService;
import com.xiangli.service.IVoucherOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;

/**
 * 消息消费者：接收秒杀消息并异步下单
 */
@Slf4j
@Service
public class MQReceiver {

    @Resource
    private IVoucherOrderService voucherOrderService;

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    /**
     * 接收秒杀信息并下单（扣库存+建单，同一事务）
     *
     * @param msg 订单JSON字符串
     */
    @Transactional
    @RabbitListener(queues = RabbitMQTopicConfig.QUEUE)
    public void receiveSeckillMessage(String msg) {
        log.info("接收到消息：" + msg);
        VoucherOrder voucherOrder = JSONUtil.toBean(msg, VoucherOrder.class);

        Long voucherId = voucherOrder.getVoucherId();
        Long userId = voucherOrder.getUserId();
        // 一人一单兜底（防止Redis和DB数据不一致）
        int count = voucherOrderService.query().eq("user_id", userId).eq("voucher_id", voucherId).count();
        if (count > 0) {
            // 用户已经购买过了
            log.error("该用户已购买过");
            return;
        }
        // 扣减库存（CAS乐观锁：stock>0才扣，防超卖）
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherId)
                .gt("stock", 0)
                .update();
        if (!success) {
            log.error("库存不足");
            return;
        }
        // 保存订单
        voucherOrderService.save(voucherOrder);
    }
}

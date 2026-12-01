package com.xiangli.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 短信发送通道。
 * <p>
 * 当前没有接入真实网关，{@link #send} 只把验证码打到日志里，模拟一次发送。
 * 接入阿里云/腾讯云短信时，替换这一个方法的实现即可，调用方无需改动。
 */
@Slf4j
@Component
public class SmsSender {

    /**
     * 发送登录验证码短信
     *
     * @param phone 手机号
     * @param code  验证码
     */
    public void send(String phone, String code) {
        log.info("[模拟短信] 手机号 {} 的登录验证码：{}（{} 分钟内有效）", phone, code, RedisConstants.LOGIN_CODE_TTL);
    }
}

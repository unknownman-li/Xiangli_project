package com.xiangli.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 短信通道配置。
 * <p>
 * 项目没有接入真实短信网关（阿里云/腾讯云短信需要企业账号、签名与模板报备），
 * 手机号登录走模拟通道：验证码打印到后端日志，不发真实短信。
 */
@Data
@Component
@ConfigurationProperties(prefix = "xiangli.sms")
public class SmsProperties {

    /**
     * 是否把验证码直接放进接口响应，方便本地和演示环境自测。
     * <p>
     * 生产环境必须置为 false：否则任何人只要知道手机号就能直接拿到验证码登录。
     */
    private boolean exposeCode = true;
}

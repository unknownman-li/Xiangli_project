package com.xiangli.utils;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.mail.Authenticator;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

/**
 * 邮箱验证码工具：发送邮件 + 生成验证码
 * SMTP账号信息在 application.yaml 的 xiangli.mail 下配置
 */
@Component
public class MailUtils {

    @Value("${xiangli.mail.host}")
    private String host;

    @Value("${xiangli.mail.port}")
    private String port;

    @Value("${xiangli.mail.username}")
    private String username;

    @Value("${xiangli.mail.password}")
    private String password;

    /**
     * 发送验证码邮件
     *
     * @param email 收件人邮箱
     * @param code  验证码
     */
    public void sendtoMail(String email, String code) throws MessagingException {
        // 创建Properties 类用于记录邮箱的一些属性
        Properties props = new Properties();
        // 表示SMTP发送邮件，必须进行身份验证
        props.put("mail.smtp.auth", "true");
        // 此处填写SMTP服务器
        props.put("mail.smtp.host", host);
        // 端口号，QQ邮箱端口587（STARTTLS加密）
        props.put("mail.smtp.port", port);
        // 开启STARTTLS加密，QQ邮箱587端口不加会报530
        props.put("mail.smtp.starttls.enable", "true");
        // 超时设置，避免SMTP不可用时请求长时间挂起
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        // 此处填写写信人的账号
        props.put("mail.user", username);
        // 此处填写授权码（QQ邮箱设置->账户->POP3/SMTP服务->生成授权码，不是登录密码）
        props.put("mail.password", password);
        // 构建授权信息，用于进行SMTP进行身份验证
        Authenticator authenticator = new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                // 用户名、密码
                String userName = props.getProperty("mail.user");
                String pwd = props.getProperty("mail.password");
                return new PasswordAuthentication(userName, pwd);
            }
        };
        // 使用环境属性和授权信息，创建邮件会话
        Session mailSession = Session.getInstance(props, authenticator);
        // 创建邮件消息
        MimeMessage message = new MimeMessage(mailSession);
        // 设置发件人
        InternetAddress form = new InternetAddress(props.getProperty("mail.user"));
        message.setFrom(form);
        // 设置收件人的邮箱
        InternetAddress to = new InternetAddress(email);
        message.setRecipient(MimeMessage.RecipientType.TO, to);
        // 设置邮件标题
        message.setSubject("验证码");
        // 设置邮件的内容体
        message.setContent("尊敬的用户:你好!\n注册验证码为:" + code + "(有效期为一分钟,请勿告知他人)", "text/html;charset=UTF-8");
        // 发送邮件
        Transport.send(message);
    }

    /**
     * 生成一个随机验证码（剔除数字1、0和字母O、l，避免混淆）
     */
    public static String achieveCode() {
        String[] beforeShuffle = new String[]{"2", "3", "4", "5", "6", "7", "8", "9", "A", "B", "C", "D", "E", "F",
                "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z", "a",
                "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v",
                "w", "x", "y", "z"};
        List<String> list = Arrays.asList(beforeShuffle);
        // 打乱顺序（Arrays.asList是数组的视图，shuffle会对数组元素重排）
        Collections.shuffle(list);
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            sb.append(s);
        }
        return sb.substring(3, 8);
    }
}

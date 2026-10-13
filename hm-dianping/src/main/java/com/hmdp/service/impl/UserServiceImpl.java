package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.RegexUtils;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import javax.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.*;
import static com.hmdp.utils.SystemConstants.USER_NICK_NAME_PREFIX;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Override
    public Result sendCode(String phone, HttpSession session) {
        //1.校验手机号
        if(RegexUtils.isPhoneInvalid(phone)){
            //2.如果不符合。返回错误信息
            return Result.fail("手机号格式错误！");
        }
        //3.符合，生成验证码
        String code = RandomUtil.randomNumbers(6);
        //4.保存验证码到redis
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY+phone,code,LOGIN_CODE_TTL, TimeUnit.MINUTES);
            //5.发送验证码
        log.debug("发送验证码成功，验证码为：{}",code);
        return Result.ok();
    }

    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        //1.校验手机号
        String phone = loginForm.getPhone();
        if(RegexUtils.isPhoneInvalid(phone)){
           //2.如果不符合，返回错误信息
            return Result.fail("手机号格式错误！");
        }
        //3.从redis获取验证码并校验验证码
        String cachecode= stringRedisTemplate.opsForValue().get(LOGIN_CODE_KEY+phone);
        String code = loginForm.getCode();
        if(cachecode==null||!cachecode.toString().equals(code)){
          //不一致报错
            return Result.fail("验证码错误");
        }
        //4.一致 根据手机号查询用户
         User user =query().eq("phone",phone).one();
        //5.判断用户是否存在
        if(user==null){
            //6.不存在，创建新用户并保存
            user =createUserWithPhone(phone);
        }
        //7.保存用户信息到session
            //7.1 随机生成token。作为登录令牌
        String token= UUID.randomUUID().toString();
            //7.2 将user对象转为hash存储
        UserDTO userDTO = BeanUtil.copyProperties(user,UserDTO.class);
        //这里的原因时：userdto 中的user对象的long ID 在转为string时发生错误，不能强制转，所以此处进行了转换。
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(),
                CopyOptions.create()
                        .setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString()))    ;       //7.3存储
        String tokenKey=LOGIN_USER_KEY+token;
        stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY+token,userMap);
            //7.4 设置token有效期
        stringRedisTemplate.expire(tokenKey,LOGIN_USER_TTL,TimeUnit.MINUTES);


        //8.返回token
        return Result.ok(token);
    }

    @Override
    public Result sign() {
        //1.获取当前用户
       Long userId= UserHolder.getUser().getId();
        //2.获取日期
        LocalDateTime now=LocalDateTime.now();
        //3拼接key
        String keySuffix=now.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String key=USER_SIGN_KEY+userId+":"+keySuffix;
        //4.获取今天是本月的第几天
        int dayOfMonth= now.getDayOfMonth();
        //5.写入redis
        stringRedisTemplate.opsForValue().setBit(key,dayOfMonth-1,true);
        return Result.ok();
    }

    @Override
    public Result signcount() {
        // 1. 获取当前登录用户
        Long userId = UserHolder.getUser().getId();
        // 2. 获取当前时间
        LocalDateTime now = LocalDateTime.now();
        // 3. 拼接签到Key，格式：sign:用户id:202409
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        // 4. 获取今天是本月第几天
        int dayOfMonth = now.getDayOfMonth();
        // 5. 获取本月截止今天为止的所有的签到记录，返回的是一个十进制的数字 BITFIELD sign:5:202203 GET u14 0
        List<Long> result = stringRedisTemplate.opsForValue().bitField(
                key,
                BitFieldSubCommands.create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0)
        );
        if (result == null || result.isEmpty()) {
            // 没有任何签到结果
            return Result.ok(0);
        }
        Long num = result.get(0);
        if (num == null || num == 0) {
            return Result.ok(0);
        }
        // 6. 定义计数器，用于统计连续签到天数
        int count = 0;
        // 循环遍历数字的每一个 bit 位（从最低位/今天开始向前统计）
        while (true) {
            // 6.1 让这个数字与 1 做与运算（& 1），得到该数字二进制形式下的最后一个 bit 位
            if ((num & 1) == 0) {
                // 如果为 0，说明当天未签到，连续签到中断，直接跳出循环
                break;
            } else {
                // 如果不为 0（即为 1），说明当天已签到，连续签到天数 +1
                count++;
            }
            // 6.2 把数字无符号右移一位（>>> 1），抛弃已经判断过的最后一个 bit 位
            num >>>= 1;
        }
        // 7. 返回最终统计出的连续签到天数
        return Result.ok(count);
    }


    private User createUserWithPhone(String phone){
       //创建用户
        User user = new User();
        user.setPhone(phone);
        user.setNickName(USER_NICK_NAME_PREFIX+RandomUtil.randomString(10));
        //保存用户
        save(user);
        return user;
    }
}

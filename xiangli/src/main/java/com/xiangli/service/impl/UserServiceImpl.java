package com.xiangli.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiangli.config.SmsProperties;
import com.xiangli.dto.LoginFormDTO;
import com.xiangli.dto.Result;
import com.xiangli.dto.UserDTO;
import com.xiangli.dto.UserProfileDTO;
import com.xiangli.entity.Blog;
import com.xiangli.entity.Follow;
import com.xiangli.entity.User;
import com.xiangli.entity.UserInfo;
import com.xiangli.mapper.BlogMapper;
import com.xiangli.mapper.FollowMapper;
import com.xiangli.mapper.UserMapper;
import com.xiangli.service.IUserInfoService;
import com.xiangli.service.IUserService;
import com.xiangli.utils.MailUtils;
import com.xiangli.utils.RegexUtils;
import com.xiangli.utils.SmsSender;
import com.xiangli.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import javax.mail.MessagingException;
import javax.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static com.xiangli.utils.RedisConstants.*;
import static com.xiangli.utils.SystemConstants.USER_NICK_NAME_PREFIX;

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
    @Resource
    private MailUtils mailUtils;
    @Resource
    private SmsSender smsSender;
    @Resource
    private SmsProperties smsProperties;
    @Resource
    private IUserInfoService userInfoService;
    @Resource
    private FollowMapper followMapper;
    @Resource
    private BlogMapper blogMapper;

    @Override
    public Result sendCode(String account, HttpSession session) {
        //0.邮箱和手机号都支持，先判断输入属于哪一种
        boolean isEmail = !RegexUtils.isEmailInvalid(account);
        boolean isPhone = !RegexUtils.isPhoneInvalid(account);
        if (!isEmail && !isPhone) {
            return Result.fail("请输入正确的邮箱或手机号");
        }
        //1.判断是否在一级限制条件内（5分钟内连发5次的封禁）
        Boolean oneLevelLimit = stringRedisTemplate.opsForSet().isMember(ONE_LEVEL_LIMIT_KEY + account, "1");
        if (Boolean.TRUE.equals(oneLevelLimit)) {
            //在一级限制内，不能发送验证码
            return Result.fail("您需要等5分钟后再请求");
        }
        //2.判断是否在二级限制条件内（20分钟封禁）
        Boolean twoLevelLimit = stringRedisTemplate.opsForSet().isMember(TWO_LEVEL_LIMIT_KEY + account, "1");
        if (Boolean.TRUE.equals(twoLevelLimit)) {
            //在二级限制内，不能发送验证码
            return Result.fail("您需要等20分钟后再请求");
        }
        long now = System.currentTimeMillis();
        //3.检查过去1分钟内发送验证码的次数（ZSet滑动窗口：score为发送时间戳）
        long oneMinuteAgo = now - 60 * 1000;
        Long countOneMinute = stringRedisTemplate.opsForZSet().count(SENDCODE_SENDTIME_KEY + account, oneMinuteAgo, now);
        if (countOneMinute != null && countOneMinute >= 1) {
            //过去1分钟内已经发送过1次，不能再发送
            return Result.fail("距离上次发送时间不足1分钟，请1分钟后重试");
        }
        //4.检查过去5分钟内发送验证码的次数
        long fiveMinutesAgo = now - 5 * 60 * 1000;
        Long countFiveMinute = stringRedisTemplate.opsForZSet().count(SENDCODE_SENDTIME_KEY + account, fiveMinutesAgo, now);
        long count5 = countFiveMinute == null ? 0 : countFiveMinute;
        if (count5 % 3 == 2 && count5 > 5) {
            //5分钟内发满8、11、14...次，进入二级限制（20分钟）
            stringRedisTemplate.opsForSet().add(TWO_LEVEL_LIMIT_KEY + account, "1");
            stringRedisTemplate.expire(TWO_LEVEL_LIMIT_KEY + account, 20, TimeUnit.MINUTES);
            return Result.fail("接下来如需再发送，请等20分钟后再请求");
        } else if (count5 == 5) {
            //5分钟内已经发送了5次，进入一级限制（5分钟）
            stringRedisTemplate.opsForSet().add(ONE_LEVEL_LIMIT_KEY + account, "1");
            stringRedisTemplate.expire(ONE_LEVEL_LIMIT_KEY + account, 5, TimeUnit.MINUTES);
            return Result.fail("5分钟内已经发送了5次，接下来如需再发送请等待5分钟后重试");
        }
        //5.生成验证码（5位字母数字，剔除易混淆字符）
        String code = MailUtils.achieveCode();
        //6.保存验证码到redis
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY + account, code, LOGIN_CODE_TTL, TimeUnit.MINUTES);
        log.debug("生成登录验证码：{} -> {}", account, code);
        //7.按通道发送：邮箱走 SMTP，手机号走短信（当前未接真实网关，为模拟通道）
        if (isEmail) {
            try {
                mailUtils.sendtoMail(account, code);
            } catch (MessagingException e) {
                log.error("验证码邮件发送失败", e);
                return Result.fail("验证码发送失败，请稍后重试");
            }
        } else {
            smsSender.send(account, code);
        }
        //8.记录本次发送时间（ZSet滑动窗口统计用）
        stringRedisTemplate.opsForZSet().add(SENDCODE_SENDTIME_KEY + account, String.valueOf(now), now);
        //9.发送记录保留1天即可（最长的限制窗口为20分钟）
        stringRedisTemplate.expire(SENDCODE_SENDTIME_KEY + account, 1, TimeUnit.DAYS);
        //10.模拟短信通道下把验证码带回，便于自测；生产环境把 xiangli.sms.expose-code 置为 false
        if (!isEmail && smsProperties.isExposeCode()) {
            return Result.ok(code);
        }
        return Result.ok();
    }

    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        //1.账号字段（DTO 里叫 phone，实际兼容邮箱与手机号）
        String account = loginForm.getPhone();
        if (RegexUtils.isEmailInvalid(account) && RegexUtils.isPhoneInvalid(account)) {
            //2.既不是邮箱也不是手机号
            return Result.fail("请输入正确的邮箱或手机号");
        }
        //3.从redis获取验证码并校验验证码
        String cachecode= stringRedisTemplate.opsForValue().get(LOGIN_CODE_KEY+account);
        String code = loginForm.getCode();
        if(cachecode==null||!cachecode.toString().equals(code)){
          //不一致报错
            return Result.fail("验证码错误");
        }
        //4.一致 根据手机号查询用户
         User user =query().eq("phone",account).one();
        //5.判断用户是否存在
        if(user==null){
            //6.不存在，创建新用户并保存
            user =createUserWithPhone(account);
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
            //7.5 登录成功，删除验证码（一次性使用，防止复用）
        stringRedisTemplate.delete(LOGIN_CODE_KEY+account);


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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result updateProfile(Long userId, UserProfileDTO dto) {
        //1.昵称与头像在主表，为 null 表示这次不改
        User patch = new User();
        patch.setId(userId);

        if (dto.getNickName() != null) {
            String nickName = StrUtil.trim(dto.getNickName());
            if (StrUtil.isBlank(nickName)) {
                return Result.fail("昵称不能为空");
            }
            if (nickName.length() > 20) {
                return Result.fail("昵称最多 20 个字");
            }
            patch.setNickName(nickName);
        }
        if (dto.getIcon() != null) {
            String icon = StrUtil.trim(dto.getIcon());
            if (icon.length() > 255) {
                return Result.fail("头像地址过长");
            }
            patch.setIcon(icon);
        }
        if (patch.getNickName() != null || patch.getIcon() != null) {
            updateById(patch);
        }

        //2.城市与简介在扩展表 tb_user_info，首次编辑时可能还没有这一行
        if (dto.getCity() != null || dto.getIntroduce() != null) {
            String city = dto.getCity() == null ? null : StrUtil.trim(dto.getCity());
            String introduce = dto.getIntroduce() == null ? null : StrUtil.trim(dto.getIntroduce());
            if (introduce != null && introduce.length() > 128) {
                return Result.fail("简介最多 128 个字");
            }
            UserInfo info = userInfoService.getById(userId);
            if (info == null) {
                info = new UserInfo();
                info.setUserId(userId);
                info.setCity(city);
                info.setIntroduce(introduce);
                userInfoService.save(info);
            } else {
                if (city != null) {
                    info.setCity(city);
                }
                if (introduce != null) {
                    info.setIntroduce(introduce);
                }
                userInfoService.updateById(info);
            }
        }

        //3.返回更新后的用户信息，调用方据此刷新登录态缓存
        return Result.ok(BeanUtil.copyProperties(getById(userId), UserDTO.class));
    }

    @Override
    public UserInfo queryUserInfo(Long userId) {
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            info = new UserInfo();
            info.setUserId(userId);
        }
        // tb_user_info 的 fans / followee 是冗余列，follow() 从来没维护过，
        // 直接按 tb_follow 现算，既不会漂移，也能把历史数据一起纠正过来
        info.setFollowee(followMapper.selectCount(
                new QueryWrapper<Follow>().eq("user_id", userId)));
        info.setFans(followMapper.selectCount(
                new QueryWrapper<Follow>().eq("follow_user_id", userId)));

        // 笔记数与总获赞同理，按 tb_blog 现算，避免再加两个会漂移的冗余列
        List<Map<String, Object>> rows = blogMapper.selectMaps(
                new QueryWrapper<Blog>()
                        .select("COUNT(*) AS blog_count", "IFNULL(SUM(liked), 0) AS liked_count")
                        .eq("user_id", userId));
        Map<String, Object> row = rows.isEmpty() ? null : rows.get(0);
        info.setBlogCount(row == null ? 0 : ((Number) row.get("blog_count")).intValue());
        info.setLikedCount(row == null ? 0 : ((Number) row.get("liked_count")).intValue());
        return info;
    }
}

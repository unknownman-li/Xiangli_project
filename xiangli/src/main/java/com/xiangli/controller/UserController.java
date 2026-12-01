package com.xiangli.controller;


import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.xiangli.dto.LoginFormDTO;
import com.xiangli.dto.Result;
import com.xiangli.dto.UserDTO;
import com.xiangli.dto.UserProfileDTO;
import com.xiangli.entity.User;
import com.xiangli.entity.UserInfo;
import com.xiangli.service.IUserInfoService;
import com.xiangli.service.IUserService;
import com.xiangli.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.xiangli.utils.RedisConstants.LOGIN_USER_KEY;
import static com.xiangli.utils.RedisConstants.UV_KEY;

/**
 * <p>
 * 前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private IUserService userService;

    @Resource
    private IUserInfoService userInfoService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 发送手机验证码
     */
    @PostMapping("code")
    public Result sendCode(@RequestParam("phone") String phone, HttpSession session) {
        // TODO 发送短信验证码并保存验证码
        return userService. sendCode(phone,session);
    }

    /**
     * 登录功能
     * @param loginForm 登录参数，包含手机号、验证码；或者手机号、密码
     */
    @PostMapping("/login")
    public Result login(@RequestBody LoginFormDTO loginForm, HttpSession session) {
        // TODO 实现登录功能
        return userService.login(loginForm, session);

    }    /**
     * 登出功能：删除 Redis 中的登录态，token 立即失效
     */
    @PostMapping("/logout")
    public Result logout(HttpServletRequest request) {
        String token = request.getHeader("authorization");
        if (StrUtil.isNotBlank(token)) {
            stringRedisTemplate.delete(LOGIN_USER_KEY + token);
        }
        return Result.ok();
    }

    @GetMapping("/me")
    public Result me(){
        // TODO 获取当前登录的用户并返回
        UserDTO user=UserHolder.getUser();
        return Result.ok(user);
    }

    /**
     * 编辑个人资料：昵称、头像、城市、简介（只更新传上来的字段）
     */
    @PutMapping("/profile")
    public Result updateProfile(@RequestBody UserProfileDTO dto, HttpServletRequest request) {
        UserDTO me = UserHolder.getUser();
        if (me == null) {
            return Result.fail("请先登录");
        }
        Result result = userService.updateProfile(me.getId(), dto);
        // 登录态是 Redis Hash，改完资料必须同步刷新，
        // 否则要等下次登录（或 token 过期重建）新昵称/头像才生效
        if (Boolean.TRUE.equals(result.getSuccess()) && result.getData() instanceof UserDTO) {
            String token = request.getHeader("authorization");
            if (StrUtil.isNotBlank(token)) {
                UserDTO updated = (UserDTO) result.getData();
                Map<String, Object> patch = new HashMap<>();
                if (dto.getNickName() != null) {
                    patch.put("nickName", updated.getNickName());
                }
                if (dto.getIcon() != null) {
                    patch.put("icon", updated.getIcon() == null ? "" : updated.getIcon());
                }
                if (!patch.isEmpty()) {
                    stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, patch);
                }
            }
        }
        return result;
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId){
        // 查询详情
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            // 没有详情，应该是第一次查看详情
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);
        // 返回
        return Result.ok(info);
    }


// UserController 根据id查询用户

    @GetMapping("/{id}")
    public Result queryUserById(@PathVariable("id") Long userId){
        // 查询详情
        User user = userService.getById(userId);
        if (user == null) {
            return Result.ok();
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        // 返回
        return Result.ok(userDTO);
    }
    @PostMapping("/sign")
    public  Result sign(){
        return  userService.sign();
    }

    @GetMapping("/sign/count")
    public  Result signcount(){
        return  userService.signcount();
    }

    /**
     * 记录当前用户访问，返回今日网站UV（HyperLogLog去重统计）
     */
    @GetMapping("/uv")
    public Result uv(){
        // 0.未登录直接返回 0，避免空指针
        UserDTO currentUser = UserHolder.getUser();
        if (currentUser == null) {
            return Result.ok(0);
        }
        // 1.拼接当日UV的key：uv:yyyyMMdd
        String key = UV_KEY + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        // 2.把当前访客加入HyperLogLog（同一用户重复访问自动去重）
        Long userId = currentUser.getId();
        stringRedisTemplate.opsForHyperLogLog().add(key, userId.toString());
        // 3.设置31天过期，避免历史UV数据无限堆积
        stringRedisTemplate.expire(key, 31, TimeUnit.DAYS);
        // 4.统计并返回今日UV
        Long uv = stringRedisTemplate.opsForHyperLogLog().size(key);
        return Result.ok(uv);
    }
}

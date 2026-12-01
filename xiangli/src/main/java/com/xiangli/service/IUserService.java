package com.xiangli.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xiangli.dto.LoginFormDTO;
import com.xiangli.dto.Result;
import com.xiangli.dto.UserProfileDTO;
import com.xiangli.entity.User;
import com.xiangli.entity.UserInfo;

import javax.servlet.http.HttpSession;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IUserService extends IService<User> {

    Result sendCode(String phone, HttpSession session);

    Result  login(LoginFormDTO loginForm, HttpSession session);

    Result sign();

    Result signcount();

    /**
     * 更新个人资料（昵称、头像、城市、简介），只更新传上来的字段
     *
     * @return 成功时 data 为更新后的 UserDTO
     */
    Result updateProfile(Long userId, UserProfileDTO dto);

    /**
     * 查询用户详情，其中 fans / followee 按 tb_follow 实时统计（这两个冗余列没有代码维护）
     *
     * @return 即使 tb_user_info 没有记录也会返回一个带计数的对象，不会返回 null
     */
    UserInfo queryUserInfo(Long userId);
}

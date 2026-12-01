package com.xiangli.service;

import com.xiangli.dto.Result;
import com.xiangli.entity.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IFollowService extends IService<Follow> {

    Result follow(Long followUserId, Boolean isFollow);

    Result isFollow(Long followUserId);

    Result followCommons(Long id);

    /**
     * 某用户的关注列表或粉丝列表
     *
     * @param userId  目标用户
     * @param type    followee=TA关注的人（默认），fans=关注TA的人
     * @param current 页码，从 1 开始
     */
    Result follows(Long userId, String type, Integer current);
}

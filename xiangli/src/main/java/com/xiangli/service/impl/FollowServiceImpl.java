package com.xiangli.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiangli.dto.Result;
import com.xiangli.dto.UserDTO;
import com.xiangli.entity.Follow;
import com.xiangli.entity.User;
import com.xiangli.mapper.FollowMapper;
import com.xiangli.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiangli.service.IUserService;
import com.xiangli.utils.SystemConstants;
import com.xiangli.utils.UserHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import javax.swing.*;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    @Resource
    StringRedisTemplate stringRedisTemplate;
    @Resource
    private IUserService userService;

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
       //1.获取登录用户
        Long userId= UserHolder.getUser().getId();
        if (userId.equals(followUserId)) {
            return Result.fail("不能关注自己");
        }
        String key="follows"+userId;
        //2.判断到底是关注还是取关
       if(isFollow){
           //关注：幂等，已关注过就不再插一条，否则关注列表会出现重复
           Integer exists = query().eq("user_id", userId).eq("follow_user_id", followUserId).count();
           if (exists == null || exists == 0) {
               Follow follow=new Follow();
               follow.setUserId(userId);
               follow.setFollowUserId(followUserId);
               save(follow);
           }
           //把关注用户的id放入redis 集合中，sadd userId followerUserID
           stringRedisTemplate.opsForSet().add(key,followUserId.toString());
       }else {
           //3取关，删除delete from tb_follow where user_id =? and follow_user_id=?
           boolean isSuccess= remove(new QueryWrapper<Follow>().eq("user_id",userId).eq("follow_user_id",followUserId));
           if (isSuccess) {
               //把关注用户的id从redis 集合中移除
               stringRedisTemplate.opsForSet().remove(key,followUserId.toString());
           }
       }
        return Result.ok();
    }

    @Override
    public Result isFollow(Long followUserId) {
        //1.获取登录用户
        Long userId= UserHolder.getUser().getId();
        //2.查询是否关注select count（*） from tb_follow where user_id =? and follow_user_id=?
        Integer count=query().eq("user_id",userId).eq("follow_user_id",followUserId).count();
        //3.判断
        return Result.ok(count>0    );
    }

    @Override
    public Result followCommons(Long id) {
        //1.获取当前用户
        Long userId=UserHolder.getUser().getId();
        String key="follows"+userId;
        //2.求交集
        String key2="follows"+id;
        Set<String> intersect=stringRedisTemplate.opsForSet().intersect(key,key2);
        if(intersect==null||intersect.isEmpty()){
            //无交集，无共同好友
            return  Result.ok(Collections.emptyList());
        }
        //3.解析id集合
        List<Long> ids=intersect.stream().map(Long::valueOf).collect(Collectors.toList());
        //4.查询用户
        List<UserDTO> users=userService.listByIds(ids).stream().map(user -> BeanUtil.copyProperties(user,UserDTO.class)).collect(Collectors.toList());
        return  Result.ok(users);
    }

    @Override
    public Result follows(Long userId, String type, Integer current) {
        // fans=关注TA的人（取 user_id），其余按 followee 处理（取 follow_user_id）
        boolean isFans = "fans".equalsIgnoreCase(type);
        Page<Follow> page = query()
                .eq(isFans ? "follow_user_id" : "user_id", userId)
                .orderByDesc("create_time")
                .page(new Page<>(current == null || current < 1 ? 1 : current,
                        SystemConstants.MAX_PAGE_SIZE));
        List<Follow> records = page.getRecords();
        if (records.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = records.stream()
                .map(f -> isFans ? f.getUserId() : f.getFollowUserId())
                .collect(Collectors.toList());
        Map<Long, UserDTO> userMap = userService.listByIds(ids).stream()
                .collect(Collectors.toMap(User::getId,
                        u -> BeanUtil.copyProperties(u, UserDTO.class)));
        // listByIds 不保证顺序，按关注时间重排，并过滤掉已被删除的用户
        List<UserDTO> list = ids.stream()
                .map(userMap::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        return Result.ok(list);
    }
}

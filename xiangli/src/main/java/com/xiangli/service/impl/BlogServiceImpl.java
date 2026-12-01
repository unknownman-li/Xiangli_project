package com.xiangli.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiangli.dto.Result;
import com.xiangli.dto.ScrollResult;
import com.xiangli.dto.UserDTO;
import com.xiangli.entity.Blog;
import com.xiangli.entity.Follow;
import com.xiangli.entity.User;
import com.xiangli.mapper.BlogMapper;
import com.xiangli.service.IBlogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiangli.service.IFollowService;
import com.xiangli.service.IUserService;
import com.xiangli.utils.SystemConstants;
import com.xiangli.utils.UserHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.xiangli.utils.RedisConstants.BLOG_LIKED_KEY;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IUserService userService;
    @Resource
    IFollowService followService;
    @Override
    public Result queryBlogById(Long id) {
        // 1.根据id查询探店笔记
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("笔记不存在！");
        }
        // 2.查询笔记关联的博主信息（昵称、头像），补充到blog上
        queryBlogUser(blog);
        //3查询blog是否被点赞
        isBlogLiked(blog);
        return Result.ok(blog);
    }
    private void isBlogLiked(Blog blog) {
        //1.获取登录用户
        UserDTO user = UserHolder.getUser();
        if(user==null){
            //用户未登录，无需查询是否点赞
            return;
        }
        Long userId= UserHolder.getUser().getId();
        //2.判断当前登录用户是否点赞
        String key="blog:liked:"+blog.getId();
        Double score= stringRedisTemplate.opsForZSet().score(key,userId.toString());
        blog.setIsLike(score!=null);
    }
    /**
     * 给blog补充博主昵称、头像（name/icon是Blog里@TableField(exist=false)的展示字段，不在数据库表里）
     */
    private void queryBlogUser(Blog blog) {
        Long userId = blog.getUserId();
        User user = userService.getById(userId);
        blog.setName(user.getNickName());
        blog.setIcon(user.getIcon());
    }


    @Override
    public Result queryHotById(Integer current) {
        // 1.按点赞数降序分页查询热门笔记
        Page<Blog> page = query()
                .orderByDesc("liked")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        // 2.获取当前页数据
        List<Blog> records = page.getRecords();
        // 3.给每条笔记补充博主昵称、头像
        records.forEach(blog->{
            this.queryBlogUser(blog);
            this.isBlogLiked(blog);
        });
        return Result.ok(records);
    }

    @Override
    public Result likeBlog(Long id) {
        //1.获取登录用户
       Long userId= UserHolder.getUser().getId();
        //2.判断当前登录用户是否点赞
        String key=BLOG_LIKED_KEY+id;
        Double score= stringRedisTemplate.opsForZSet().score(key,userId.toString());
        if(score==null){
            //3.如果未点赞，可以点赞
            //3.1数据库 点赞数+1
            boolean isSuccess=update().setSql("liked=liked+1").eq("id",id).update();
            //3.2保存用户到Redis的set集合
            if(isSuccess){
                stringRedisTemplate.opsForZSet().add(key,userId.toString(),System.currentTimeMillis());
            }
        }else {
            //4.如果已点赞，取消点赞
            //4.1数据库点赞数-1
            boolean isSuccess=update().setSql("liked=liked-1").eq("id",id).update();
            //4.2把用户从Redis的set结合移除
            stringRedisTemplate.opsForZSet().remove(key,userId.toString());

        }
        return Result.ok();
    }

    @Override
    public Result queryBlogLikes(Long id) {
        String key =BLOG_LIKED_KEY+id;
        //1.查询top5的点赞用户 zrange key 0  4
        Set<String> top5=stringRedisTemplate.opsForZSet().range(key,0,4);
        if(top5==null||top5.isEmpty()){
            return Result.ok(Collections.emptyList());
        }
        //2.解析出其中的用户id
         List<Long> ids=top5.stream().map(Long::valueOf).collect(Collectors.toList());
        String  idStr= StrUtil.join(",",ids);
        //3.根据用户id集合批量查询用户信息 SQL: ORDER BY FIELD(id, 5, 1)
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids)
                .last("ORDER BY FIELD(id," + idStr + ")")
                .list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        //4.返回
        return Result.ok(userDTOS);
    }

    @Override
    public Result saveBlog(Blog blog) {
        // 1. 获取登录用户
        UserDTO user = UserHolder.getUser();
        blog.setUserId(user.getId());
        // 2. 保存探店笔记
        boolean isSuccess = save(blog);
        if(!isSuccess){
            return Result.fail("新增笔记失败!");
        }
        // 3. 查询笔记作者的所有粉丝 select * from tb_follow where follow_user_id = ?
        List<Follow> follows = followService.query().eq("follow_user_id", user.getId()).list();
        // 4. 推送笔记id给所有粉丝
        for (Follow follow : follows) {
            // 4.1. 获取粉丝id
            Long userId = follow.getUserId();
            // 4.2. 推送
            String key = "feed:" + userId;
            stringRedisTemplate.opsForZSet().add(key, blog.getId().toString(), System.currentTimeMillis());
        }
        // 5. 返回id
        return Result.ok(blog.getId());

    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        // 1.获取当前登录用户
        Long userId = UserHolder.getUser().getId();
        // 2.查询收件箱（ZSet）：ZREVRANGEBYSCORE feed:userId max 0 LIMIT offset count
        //    按时间戳倒序取，max是上一页最小时间戳，offset是同时间戳下跳过的条数
        String key = "feed:" + userId;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(key, 0, max, offset, 2);
        // 3.没有消息就返回空
        if (typedTuples == null || typedTuples.isEmpty()) {
            return Result.ok();
        }
        // 4.解析数据：blogId列表、本页最小时间戳minTime、下次要跳过的条数os
        List<Long> ids = new ArrayList<>(typedTuples.size());
        long minTime = 0;
        int os = 1;
        for (ZSetOperations.TypedTuple<String> tuple : typedTuples) {
            // 4.1.blogId
            ids.add(Long.valueOf(tuple.getValue()));
            // 4.2.score就是发笔记的时间戳
            long time = tuple.getScore().longValue();
            if (time == minTime) {
                // 和上一条时间戳相同，同批次条数+1
                os++;
            } else {
                minTime = time;
                os = 1;
            }
        }
        // 如果本页最小时间戳就是max（说明第一页之后还有同时间戳的数据），os要加上offset
        os = minTime == max ? os : os + offset;
        // 5.根据id批量查blog，并按ZSet里的顺序排序（ORDER BY FIELD）
        String idStr = StrUtil.join(",", ids);
        List<Blog> blogs = query().in("id", ids)
                .last("ORDER BY FIELD(id," + idStr + ")")
                .list();
        // 5.1.补充博主昵称头像、是否点赞
        for (Blog blog : blogs) {
            queryBlogUser(blog);
            isBlogLiked(blog);
        }
        // 6.封装滚动分页结果返回
        ScrollResult r = new ScrollResult();
        r.setList(blogs);
        r.setMinTime(minTime);
        r.setOffset(os);
        return Result.ok(r);
    }
}

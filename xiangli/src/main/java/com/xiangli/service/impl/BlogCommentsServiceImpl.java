package com.xiangli.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xiangli.dto.Result;
import com.xiangli.dto.UserDTO;
import com.xiangli.entity.BlogComments;
import com.xiangli.entity.User;
import com.xiangli.mapper.BlogCommentsMapper;
import com.xiangli.service.IBlogCommentsService;
import com.xiangli.service.IBlogService;
import com.xiangli.service.IUserService;
import com.xiangli.utils.UserHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

    @Resource
    private IUserService userService;

    @Resource
    private IBlogService blogService;

    @Override
    @Transactional
    public Result saveComments(BlogComments comments) {
        // 1.校验参数
        if (comments.getBlogId() == null) {
            return Result.fail("笔记id不能为空");
        }
        if (StrUtil.isBlank(comments.getContent())) {
            return Result.fail("评论内容不能为空");
        }
        // 2.补齐字段：评论人取自登录用户，不信任前端传入
        comments.setUserId(UserHolder.getUser().getId());
        // 3.一级评论parentId为0；未指定回复对象时默认回复所挂载的评论
        if (comments.getParentId() == null) {
            comments.setParentId(0L);
        }
        if (comments.getAnswerId() == null) {
            comments.setAnswerId(comments.getParentId());
        }
        comments.setLiked(0);
        comments.setStatus(false);
        // 4.保存评论
        save(comments);
        // 5.笔记评论数+1（comments字段默认NULL，用ifnull兜底）
        blogService.update()
                .setSql("comments = ifnull(comments, 0) + 1")
                .eq("id", comments.getBlogId())
                .update();
        return Result.ok(comments.getId());
    }

    @Override
    public Result queryCommentsByBlogId(Long blogId) {
        // 1.查询该笔记下所有正常状态的评论：点赞数降序、时间降序
        List<BlogComments> comments = query()
                .eq("blog_id", blogId)
                .eq("status", false)
                .orderByDesc("liked")
                .orderByDesc("create_time")
                .list();
        if (comments.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        // 2.收集涉及的用户id：评论人 + 被回复人
        Map<Long, BlogComments> commentMap = comments.stream()
                .collect(Collectors.toMap(BlogComments::getId, c -> c));
        Set<Long> userIds = new HashSet<>();
        for (BlogComments comment : comments) {
            userIds.add(comment.getUserId());
            BlogComments answered = commentMap.get(comment.getAnswerId());
            if (answered != null) {
                userIds.add(answered.getUserId());
            }
        }
        // 3.批量查询用户信息，避免N+1查询
        Map<Long, UserDTO> userMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, user -> BeanUtil.copyProperties(user, UserDTO.class)));
        // 4.填充评论人昵称头像、被回复人昵称（answerId在一级评论中为0，取不到即为普通评论）
        for (BlogComments comment : comments) {
            UserDTO user = userMap.get(comment.getUserId());
            if (user != null) {
                comment.setName(user.getNickName());
                comment.setIcon(user.getIcon());
            }
            BlogComments answered = commentMap.get(comment.getAnswerId());
            if (answered != null) {
                UserDTO answerUser = userMap.get(answered.getUserId());
                if (answerUser != null) {
                    comment.setAnswerName(answerUser.getNickName());
                }
            }
        }
        return Result.ok(comments);
    }
}

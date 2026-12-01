package com.xiangli.controller;


import com.xiangli.dto.Result;
import com.xiangli.entity.BlogComments;
import com.xiangli.service.IBlogCommentsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@RestController
@RequestMapping("/blog-comments")
public class BlogCommentsController {

    @Resource
    private IBlogCommentsService blogCommentsService;

    /**
     * 发表评论/回复
     * 一级评论：parentId传0（或不传）
     * 回复一级评论：parentId=该评论id（answerId不传则默认回复该评论）
     * 回复二级评论：parentId=其所属一级评论id，answerId=被回复的二级评论id
     */
    @PostMapping
    public Result saveComments(@RequestBody BlogComments comments) {
        return blogCommentsService.saveComments(comments);
    }

    /**
     * 查询笔记的评论列表（含评论人昵称头像、被回复人昵称）
     */
    @GetMapping("/{blogId}")
    public Result queryCommentsByBlogId(@PathVariable("blogId") Long blogId) {
        return blogCommentsService.queryCommentsByBlogId(blogId);
    }
}

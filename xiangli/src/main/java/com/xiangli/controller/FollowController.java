package com.xiangli.controller;


import com.xiangli.dto.Result;
import com.xiangli.service.IFollowService;
import org.springframework.web.bind.annotation.*;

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
@RequestMapping("/follow")
public class FollowController {

    @Resource IFollowService followService;
    @PutMapping("/{id}/{isFollow}")
    public Result follow(@PathVariable("id") Long followUserId,@PathVariable( "isFollow") Boolean isFollow){
        return followService.follow(followUserId,isFollow);
    }

    @GetMapping("/or/not/{id}")
    public Result isFollow(@PathVariable("id") Long followUserId){
        return  followService.isFollow(followUserId);
    }

    @GetMapping("/common/{id}")
    public Result followCommons(@PathVariable("id") Long id){
        return  followService.followCommons(id);
    }

    /**
     * 关注列表 / 粉丝列表
     *
     * @param type followee（默认，TA 关注的人）或 fans（关注 TA 的人）
     */
    @GetMapping("/list/{id}")
    public Result follows(@PathVariable("id") Long id,
                          @RequestParam(value = "type", defaultValue = "followee") String type,
                          @RequestParam(value = "current", defaultValue = "1") Integer current) {
        return followService.follows(id, type, current);
    }
}

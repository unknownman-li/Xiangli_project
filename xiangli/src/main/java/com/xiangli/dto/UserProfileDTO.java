package com.xiangli.dto;

import lombok.Data;

/**
 * 编辑个人资料的入参。
 * 字段为 null 表示不修改，只有传上来的字段才会被更新。
 */
@Data
public class UserProfileDTO {

    /** 昵称 */
    private String nickName;

    /** 头像地址（上传接口返回的相对路径，如 /avatars/3/a/uuid.png） */
    private String icon;

    /** 城市 */
    private String city;

    /** 个人简介 */
    private String introduce;
}

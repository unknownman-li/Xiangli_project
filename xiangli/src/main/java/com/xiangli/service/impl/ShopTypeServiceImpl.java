package com.xiangli.service.impl;

import cn.hutool.json.JSONUtil;
import com.xiangli.entity.ShopType;
import com.xiangli.mapper.ShopTypeMapper;
import com.xiangli.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.xiangli.utils.RedisConstants.SHOP_TYPE_KEY;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public List<ShopType> queryTypeList() {
        String key = SHOP_TYPE_KEY;
        // 1.从Redis查询店铺类型缓存（ZSet，score为sort字段，取出来天然按顺序排列）
        Set<String> typeJsonSet = stringRedisTemplate.opsForZSet().range(key, 0, -1);
        // 2.缓存命中，反序列化后直接返回
        if (typeJsonSet != null && !typeJsonSet.isEmpty()) {
            return typeJsonSet.stream()
                    .map(json -> JSONUtil.toBean(json, ShopType.class))
                    .collect(Collectors.toList());
        }
        // 3.缓存未命中，查询数据库
        List<ShopType> typeList = query().orderByAsc("sort").list();
        // 4.数据库为空，返回空列表
        if (typeList.isEmpty()) {
            return Collections.emptyList();
        }
        // 5.写入Redis缓存：member为JSON字符串，score为sort字段
        for (ShopType type : typeList) {
            stringRedisTemplate.opsForZSet().add(key, JSONUtil.toJsonStr(type), type.getSort());
        }
        // 6.返回查询结果
        return typeList;
    }
}

package com.evalart.franchises.admin.view;

import com.evalart.franchises.cache.CacheKeyInfo;
import com.evalart.franchises.cache.CacheStatistics;
import java.util.List;

public record RedisView(RedisState state, CacheStatistics statistics, List<CacheKeyInfo> keys) {

    public boolean usable() {
        return state == RedisState.UP;
    }
}

package com.evalart.franchises.admin.view;

import com.evalart.franchises.audit.AuditAction;
import com.evalart.franchises.audit.AuditLogService;
import com.evalart.franchises.cache.FranchiseCache;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class CacheFlushService {

    public static final String ENTITY_TYPE = "Cache";

    private final FranchiseCache cache;
    private final AuditLogService audit;

    public CacheFlushService(FranchiseCache cache, AuditLogService audit) {
        this.cache = cache;
        this.audit = audit;
    }

    public Mono<Long> flush() {
        return cache.flush().flatMap(removed -> audit.record(
                        AuditAction.PURGE,
                        ENTITY_TYPE,
                        FranchiseCache.KEY_PATTERN,
                        FranchiseCache.KEY_PATTERN,
                        Map.of("keysRemoved", removed))
                .thenReturn(removed));
    }
}

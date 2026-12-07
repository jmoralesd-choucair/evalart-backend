package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.view.AuditFilter;
import com.evalart.franchises.admin.view.AuditQueryService;
import com.evalart.franchises.admin.view.PageParams;
import com.evalart.franchises.audit.AuditAction;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.reactive.result.view.Rendering;

@Controller
@RequestMapping("/admin/audit")
class AuditAdminController {

    private static final List<String> ENTITY_TYPES = List.of("Franchise", "Branch", "Product", "Cache");

    private final AuditQueryService audit;

    AuditAdminController(AuditQueryService audit) {
        this.audit = audit;
    }

    @GetMapping
    Rendering list(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) Integer page) {
        AuditFilter filter = new AuditFilter(entityType, action, actor, entityId);
        return Rendering.view("admin/audit")
                .modelAttribute("filter", filter)
                .modelAttribute("entityTypes", ENTITY_TYPES)
                .modelAttribute("actions", AuditAction.values())
                .modelAttribute("result", audit.search(filter, PageParams.of(page, null)))
                .build();
    }
}

package com.evalart.franchises.admin.web;

import com.evalart.franchises.admin.view.DashboardService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.reactive.result.view.Rendering;

@Controller
@RequestMapping("/admin")
class DashboardController {

    private final DashboardService dashboard;

    DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping({"", "/"})
    Rendering dashboard() {
        return Rendering.view("admin/dashboard").modelAttribute("dashboard", dashboard.build()).build();
    }
}

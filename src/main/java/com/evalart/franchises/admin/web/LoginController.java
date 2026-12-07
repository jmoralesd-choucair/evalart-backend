package com.evalart.franchises.admin.web;

import com.evalart.franchises.config.AdminProperties;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.reactive.result.view.Rendering;

@Controller
@RequestMapping("/admin/login")
class LoginController {

    private final AdminProperties admin;

    LoginController(AdminProperties admin) {
        this.admin = admin;
    }

    @GetMapping
    Rendering loginPage() {
        return admin.authEnabled() ? Rendering.view("admin/login").build() : Rendering.redirectTo("/admin").build();
    }
}

package com.evalart.franchises.admin.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin/login")
class LoginController {

    @GetMapping
    String loginPage() {
        return "admin/login";
    }
}

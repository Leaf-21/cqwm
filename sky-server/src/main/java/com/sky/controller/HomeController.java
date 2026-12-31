package com.sky.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 根路径跳转到 Knife4j 接口文档，避免直接访问根路径出现 Whitelabel 404
 */
@Controller
public class HomeController {

    @GetMapping({"/", "/index.html", "/swagger-ui.html"})
    public void home(HttpServletResponse response) throws IOException {
        response.sendRedirect("/doc.html");
    }
}

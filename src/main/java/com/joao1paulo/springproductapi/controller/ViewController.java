package com.joao1paulo.springproductapi.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class ViewController {

    private final boolean demoBannerEnabled;

    public ViewController(@Value("${app.demo-banner-enabled:false}") boolean demoBannerEnabled) {
        this.demoBannerEnabled = demoBannerEnabled;
    }

    @GetMapping("/")
    public String index() {
        return "index.html";
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("demoBannerEnabled", demoBannerEnabled);
        return "login.html";
    }
}
package com.rosterly.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * When the web app is bundled into the jar (the single-image demo build), deep links such
 * as /week or /approvals load the app, which then routes in the browser. Every page in
 * frontend/src/app/app.routes.ts belongs here and in SecurityConfig, or reloading it fails.
 */
@Controller
@ConditionalOnResource(resources = "classpath:static/index.html")
class SpaForwardController {

    @GetMapping({"/today", "/week", "/coverage", "/leave", "/approvals", "/hours", "/activity", "/sign-in"})
    String app() {
        return "forward:/index.html";
    }
}

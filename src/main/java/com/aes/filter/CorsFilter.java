package com.aes.filter;

import javax.servlet.*;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.*;
import java.io.IOException;

/**
 * CorsFilter.java
 * ---------------
 * Allows React dev server (localhost:5173) to call Java API (localhost:8080).
 * Without this, browser blocks all cross-origin API requests.
 *
 * Connected to: ALL /api/* routes — runs before every API servlet.
 */
@WebFilter("/api/*")
public class CorsFilter implements Filter {

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest  request  = (HttpServletRequest)  req;
        HttpServletResponse response = (HttpServletResponse) res;

        // Allow React dev server origin — change to your production domain in prod
        response.setHeader("Access-Control-Allow-Origin",      "http://localhost:5173");
        response.setHeader("Access-Control-Allow-Credentials", "true"); // required for cookies/session
        response.setHeader("Access-Control-Allow-Methods",     "GET, POST, PUT, DELETE, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers",     "Content-Type, Authorization");
        response.setHeader("Access-Control-Max-Age",           "3600");

        // Handle browser preflight OPTIONS request
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }

        chain.doFilter(req, res);
    }

    @Override public void init(FilterConfig cfg) {}
    @Override public void destroy() {}
}


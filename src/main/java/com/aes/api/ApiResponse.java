package com.aes.api;

import com.google.gson.*;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * ApiResponse.java
 * ----------------
 * Utility that sends consistent JSON responses from all API servlets.
 *
 * Response format:
 * {
 *   "success": true | false,
 *   "message": "...",
 *   "data": { ... } | null
 * }
 *
 * Used by: AuthApiServlet, UploadApiServlet, HistoryApiServlet, PdfApiServlet
 */
public class ApiResponse {

    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    /** Send a full response with custom status, data and message. */
    public static void send(HttpServletResponse res, int status, boolean success,
                            Object data, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");

        JsonObject body = new JsonObject();
        body.addProperty("success", success);
        body.addProperty("message", message);
        body.add("data", data != null ? GSON.toJsonTree(data) : JsonNull.INSTANCE);

        res.getWriter().write(GSON.toJson(body));
    }

    /** 200 OK with data. */
    public static void ok(HttpServletResponse res, Object data) throws IOException {
        send(res, 200, true, data, "OK");
    }

    /** 200 OK with data and custom message. */
    public static void ok(HttpServletResponse res, Object data, String msg) throws IOException {
        send(res, 200, true, data, msg);
    }

    /** 201 Created. */
    public static void created(HttpServletResponse res, Object data) throws IOException {
        send(res, 201, true, data, "Created successfully.");
    }

    /** Generic error. */
    public static void error(HttpServletResponse res, int status, String message) throws IOException {
        send(res, status, false, null, message);
    }

    /** 401 Unauthorized — not logged in. */
    public static void unauthorized(HttpServletResponse res) throws IOException {
        error(res, 401, "Not authenticated. Please login.");
    }

    /** 403 Forbidden — logged in but no access. */
    public static void forbidden(HttpServletResponse res) throws IOException {
        error(res, 403, "Access denied.");
    }

    /** 400 Bad Request. */
    public static void badRequest(HttpServletResponse res, String msg) throws IOException {
        error(res, 400, msg);
    }

    /** 500 Internal Server Error. */
    public static void serverError(HttpServletResponse res, String msg) throws IOException {
        error(res, 500, msg);
    }
}

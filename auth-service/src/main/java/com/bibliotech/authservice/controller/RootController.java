package com.bibliotech.authservice.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class RootController {

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String homeHtml() {
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Bibliotech Authentication Service</title>
                <style>
                    body {
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
                        background: #0f172a;
                        color: #f8fafc;
                        display: flex;
                        justify-content: center;
                        align-items: center;
                        min-height: 100vh;
                        margin: 0;
                        padding: 20px;
                    }
                    .card {
                        background: #1e293b;
                        border: 1px solid #334155;
                        border-radius: 16px;
                        padding: 36px;
                        max-width: 580px;
                        width: 100%;
                        box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.5);
                    }
                    .badge {
                        display: inline-flex;
                        align-items: center;
                        gap: 8px;
                        background: #064e3b;
                        color: #34d399;
                        padding: 6px 14px;
                        border-radius: 9999px;
                        font-size: 13px;
                        font-weight: 600;
                        margin-bottom: 20px;
                    }
                    .dot {
                        width: 8px;
                        height: 8px;
                        background: #10b981;
                        border-radius: 50%;
                        animation: pulse 2s infinite;
                    }
                    @keyframes pulse {
                        0%, 100% { opacity: 1; transform: scale(1); }
                        50% { opacity: 0.4; transform: scale(1.2); }
                    }
                    h1 { margin: 0 0 10px 0; font-size: 24px; font-weight: 700; color: #ffffff; }
                    p { color: #94a3b8; line-height: 1.6; margin: 0 0 24px 0; }
                    .info-box {
                        background: #0f172a;
                        border: 1px solid #334155;
                        border-radius: 10px;
                        padding: 16px;
                        margin-bottom: 20px;
                    }
                    .info-row {
                        display: flex;
                        justify-content: space-between;
                        padding: 8px 0;
                        border-bottom: 1px solid #1e293b;
                        font-size: 14px;
                    }
                    .info-row:last-child { border-bottom: none; }
                    .info-label { color: #94a3b8; }
                    .info-value { color: #f8fafc; font-weight: 500; font-family: monospace; }
                    .endpoints {
                        list-style: none;
                        padding: 0;
                        margin: 0;
                    }
                    .endpoint-item {
                        background: #0f172a;
                        border: 1px solid #334155;
                        border-radius: 8px;
                        padding: 10px 14px;
                        margin-bottom: 8px;
                        font-family: monospace;
                        font-size: 13px;
                        display: flex;
                        align-items: center;
                        gap: 10px;
                    }
                    .method {
                        background: #2563eb;
                        color: #ffffff;
                        padding: 2px 8px;
                        border-radius: 4px;
                        font-size: 11px;
                        font-weight: 700;
                    }
                </style>
            </head>
            <body>
                <div class="card">
                    <div class="badge"><span class="dot"></span> Online & Operational</div>
                    <h1>Bibliotech Auth Service</h1>
                    <p>Authentication and JWT authorization microservice deployed on Render.</p>
                    
                    <div class="info-box">
                        <div class="info-row"><span class="info-label">Service:</span><span class="info-value">auth-service (Spring Boot 3.2.5)</span></div>
                        <div class="info-row"><span class="info-label">Database:</span><span class="info-value">Supabase PostgreSQL (Connected)</span></div>
                        <div class="info-row"><span class="info-label">Discovery:</span><span class="info-value">Eureka Client Active</span></div>
                    </div>

                    <div style="font-size: 13px; color: #94a3b8; margin-bottom: 8px; font-weight: 600;">AVAILABLE API ENDPOINTS</div>
                    <ul class="endpoints">
                        <li class="endpoint-item"><span class="method">POST</span> /auth/register</li>
                        <li class="endpoint-item"><span class="method">POST</span> /auth/login</li>
                    </ul>
                </div>
            </body>
            </html>
            """;
    }

    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of(
            "status", "UP",
            "service", "auth-service",
            "database", "Supabase PostgreSQL",
            "endpoints", List.of("/auth/login", "/auth/register")
        ));
    }
}

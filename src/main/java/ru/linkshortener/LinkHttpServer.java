package ru.linkshortener;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

final class LinkHttpServer {
    private static final int PORT = 8080;
    private static final int MAX_URL_BYTES = 8192;
    private final LinkService service;

    LinkHttpServer(LinkService service) {
        this.service = service;
    }

    void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        // Стандартный исполнитель обрабатывает запросы по очереди.
        server.createContext("/", this::handle);
        server.start();
        System.out.println("HTTP-сервис запущен на порту " + PORT);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            if ("/health".equals(path) && "GET".equals(method)) {
                respond(exchange, 200, "OK\n");
            } else if ("/links".equals(path) && "POST".equals(method)) {
                create(exchange);
            } else if (path.matches("/[a-zA-Z0-9]{8}") && "GET".equals(method)) {
                redirect(exchange, path.substring(1));
            } else {
                respond(exchange, 404, "Маршрут не найден.\n");
            }
        }
    }

    private void create(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_URL_BYTES + 1);
        if (body.length > MAX_URL_BYTES) {
            respond(exchange, 413, "URL слишком длинный.\n");
            return;
        }
        ShortLink link;
        try {
            link = service.create(new String(body, StandardCharsets.UTF_8).trim(), null);
        } catch (IllegalArgumentException e) {
            respond(exchange, 400, e.getMessage() + "\n");
            return;
        }
        String path = "/" + link.getCode();
        exchange.getResponseHeaders().set("Location", path);
        respond(exchange, 201, path + "\n");
    }

    private void redirect(HttpExchange exchange, String code) throws IOException {
        ShortLink link;
        try {
            link = service.getForVisit(code);
        } catch (IllegalArgumentException e) {
            respond(exchange, 404, e.getMessage() + "\n");
            return;
        } catch (IllegalStateException e) {
            respond(exchange, 410, e.getMessage() + "\n");
            return;
        }
        service.registerVisit(link);
        exchange.getResponseHeaders().set("Location", link.getOriginalUrl());
        exchange.sendResponseHeaders(302, -1);
    }

    private void respond(HttpExchange exchange, int status, String message) throws IOException {
        byte[] body = message.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}

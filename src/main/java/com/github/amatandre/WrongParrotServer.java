package com.github.amatandre;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public final class WrongParrotServer implements AutoCloseable {
    private static final int MAX_BODY_BYTES = 8192;
    private static final String HOME_PAGE = """
            <!doctype html>
            <html lang="ru">
            <head><meta charset="utf-8"><title>Неправильный попугай</title></head>
            <body>
              <h1>Неправильный попугай</h1>
              <form id="parrot-form">
                <input id="message" name="message" placeholder="Напишите что-нибудь" autofocus>
                <button type="submit">Отправить</button>
              </form>
              <p id="answer" role="status"></p>
              <script>
                document.getElementById('parrot-form').addEventListener('submit', async (event) => {
                  event.preventDefault();
                  const response = await fetch('/api/parrot', {
                    method: 'POST',
                    body: document.getElementById('message').value
                  });
                  document.getElementById('answer').textContent = await response.text();
                });
              </script>
            </body>
            </html>
            """;

    private final HttpServer server;

    public WrongParrotServer(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/health", this::handleHealth);
        server.createContext("/api/parrot", this::handleParrot);
        server.createContext("/", this::handleHome);
    }

    public void start() {
        server.start();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }
        sendText(exchange, 200, "OK");
    }

    private void handleParrot(HttpExchange exchange) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }
        byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            sendText(exchange, 413, "Request body is too large");
            return;
        }
        String input = new String(body, StandardCharsets.UTF_8);
        sendText(exchange, 200, WrongParrot.answerFor(input));
    }

    private void handleHome(HttpExchange exchange) throws IOException {
        if (!"/".equals(exchange.getRequestURI().getPath())) {
            sendText(exchange, 404, "Not Found");
            return;
        }
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendText(exchange, 405, "Method Not Allowed");
            return;
        }
        byte[] body = HOME_PAGE.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}

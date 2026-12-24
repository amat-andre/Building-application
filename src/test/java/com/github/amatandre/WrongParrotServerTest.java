package com.github.amatandre;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WrongParrotServerTest {
    private WrongParrotServer server;
    private HttpClient client;
    private URI baseUri;

    @BeforeEach
    void startServer() throws IOException {
        server = new WrongParrotServer(0);
        server.start();
        client = HttpClient.newHttpClient();
        baseUri = URI.create("http://127.0.0.1:" + server.getPort());
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    @Test
    void healthEndpointReturnsOk() throws Exception {
        HttpResponse<String> response = get("/health");
        assertEquals(200, response.statusCode());
        assertEquals("OK", response.body());
    }

    @Test
    void parrotApiAnswersTheUserMessage() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(baseUri.resolve("/api/parrot"))
                .POST(HttpRequest.BodyPublishers.ofString("Привет", StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = client.send(
                request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, response.statusCode());
        assertEquals("Попка-дурак!", response.body());
    }

    @Test
    void homePageContainsTheUserForm() throws Exception {
        HttpResponse<String> response = get("/");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("parrot-form"));
        assertTrue(response.body().contains("Неправильный попугай"));
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(baseUri.resolve(path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}

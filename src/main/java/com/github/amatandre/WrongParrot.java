package com.github.amatandre;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class WrongParrot {
    private static final String ANSWER = "Попка-дурак!";

    private WrongParrot() {
    }

    public static String answerFor(String input) {
        return ANSWER;
    }

    public static void main(String[] args) throws IOException {
        boolean httpMode = args.length > 0 && "--server".equals(args[0]);
        httpMode = httpMode || "http".equalsIgnoreCase(System.getenv("APP_MODE"));
        if (httpMode) {
            WrongParrotServer server = new WrongParrotServer(8080);
            Runtime.getRuntime().addShutdownHook(new Thread(server::close));
            server.start();
            System.out.println("Wrong Parrot is listening on 0.0.0.0:8080");
            return;
        }

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));

        System.out.print("Введите что-нибудь: ");
        System.out.flush();

        if (reader.readLine() != null) {
            System.out.println(ANSWER);
        }
    }
}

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
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));

        System.out.print("Введите что-нибудь: ");
        System.out.flush();

        if (reader.readLine() != null) {
            System.out.println(ANSWER);
        }
    }
}

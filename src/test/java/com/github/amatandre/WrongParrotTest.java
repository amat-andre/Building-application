package com.github.amatandre;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WrongParrotTest {
    @Test
    void answersWithTheSamePhrase() {
        assertEquals("Попка-дурак!", WrongParrot.answerFor("Привет"));
    }

    @Test
    void acceptsEmptyInput() {
        assertEquals("Попка-дурак!", WrongParrot.answerFor(""));
    }

    @Test
    void acceptsNumbersAsText() {
        assertEquals("Попка-дурак!", WrongParrot.answerFor("12345"));
    }
}

package io.github.suvalydey2171.codesense.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HelloTest {
    @Test
    void greetsName() {
        assertEquals("Hello, World", new Hello().greet("World"));
    }
}
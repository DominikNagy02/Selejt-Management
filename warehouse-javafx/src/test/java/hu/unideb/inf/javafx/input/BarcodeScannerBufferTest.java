package hu.unideb.inf.javafx.input;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BarcodeScannerBufferTest {

    private MutableClock clock;
    private BarcodeScannerBuffer scanner;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-10-20T10:00:00Z"));
        scanner = new BarcodeScannerBuffer(clock);
    }

    @Test
    void rejectsNullClockInConstructor() {
        assertThrows(NullPointerException.class, () -> new BarcodeScannerBuffer(null));
        assertThrows(NullPointerException.class, () -> new BarcodeScannerBuffer(clock, null));
        assertThrows(IllegalArgumentException.class, () -> new BarcodeScannerBuffer(clock, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new BarcodeScannerBuffer(clock, Duration.ofMillis(-5)));
    }

    @Test
    void customMaxKeystrokeGapEnforcesTighterThreshold() {
        BarcodeScannerBuffer tight = new BarcodeScannerBuffer(clock, Duration.ofMillis(40));
        tight.onCharacter('S');
        clock.advance(Duration.ofMillis(50));
        for (char c : "ABC".toCharArray()) {
            tight.onCharacter(c);
            clock.advance(Duration.ofMillis(20));
        }

        assertEquals(Optional.of("ABC"), tight.onEnter());
    }

    @Test
    void fastKeystrokesFollowedByEnterReturnBarcodeAndClearBuffer() {
        for (char c : "S-04-12".toCharArray()) {
            scanner.onCharacter(c);
            clock.advance(Duration.ofMillis(15));
        }

        assertEquals(Optional.of("S-04-12"), scanner.onEnter());
        assertTrue(scanner.onEnter().isEmpty());
    }

    @Test
    void controlCharactersAreFilteredOutOfBuffer() {
        scanner.onCharacter('\t');
        scanner.onCharacter('\r');
        scanner.onCharacter('\n');
        assertTrue(scanner.onEnter().isEmpty());

        for (char c : "S-\t04\r-12\n".toCharArray()) {
            scanner.onCharacter(c);
            clock.advance(Duration.ofMillis(10));
        }
        scanner.onCharacter('\u001B');

        assertEquals(Optional.of("S-04-12"), scanner.onEnter());
    }

    @Test
    void slowGapBetweenKeystrokesResetsPreviousInput() {
        scanner.onCharacter('X');
        clock.advance(Duration.ofMillis(200));

        for (char c : "EAN123".toCharArray()) {
            scanner.onCharacter(c);
            clock.advance(Duration.ofMillis(10));
        }

        assertEquals(Optional.of("EAN123"), scanner.onEnter());
    }

    @Test
    void expiredInputBeforeEnterReturnsEmpty() {
        for (char c : "EAN123".toCharArray()) {
            scanner.onCharacter(c);
            clock.advance(Duration.ofMillis(10));
        }
        clock.advance(Duration.ofMillis(200));

        assertTrue(scanner.onEnter().isEmpty());
    }

    @Test
    void emptyOrTooShortInputReturnsEmpty() {
        assertTrue(scanner.onEnter().isEmpty());

        scanner.onCharacter('A');
        scanner.onCharacter('B');
        assertTrue(scanner.onEnter().isEmpty());
    }

    @Test
    void simulateScanHandlesValidBlankNullAndShortValues() {
        assertEquals(Optional.of("5991234567890"), scanner.simulateScan("  5991234567890  "));
        assertTrue(scanner.simulateScan(null).isEmpty());
        assertTrue(scanner.simulateScan("   ").isEmpty());
        assertTrue(scanner.simulateScan("AB").isEmpty());
    }

    @Test
    void defaultConstructorWorks() {
        BarcodeScannerBuffer defaultScanner = new BarcodeScannerBuffer();

        assertEquals(Optional.of("S-01-01"), defaultScanner.simulateScan("S-01-01"));
    }

    private static class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant start) {
            this.current = start;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}

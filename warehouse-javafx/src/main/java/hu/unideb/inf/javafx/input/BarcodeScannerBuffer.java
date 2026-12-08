package hu.unideb.inf.javafx.input;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public class BarcodeScannerBuffer {

    private static final Duration DEFAULT_MAX_KEYSTROKE_GAP = Duration.ofMillis(80);
    private static final int MIN_BARCODE_LENGTH = 3;

    private final Clock clock;
    private final Duration maxKeystrokeGap;
    private final StringBuilder buffer = new StringBuilder();
    private Instant lastKeyTime;

    public BarcodeScannerBuffer() {
        this(Clock.systemUTC(), DEFAULT_MAX_KEYSTROKE_GAP);
    }

    public BarcodeScannerBuffer(Clock clock) {
        this(clock, DEFAULT_MAX_KEYSTROKE_GAP);
    }

    public BarcodeScannerBuffer(Clock clock, Duration maxKeystrokeGap) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        Objects.requireNonNull(maxKeystrokeGap, "maxKeystrokeGap must not be null");
        if (maxKeystrokeGap.isZero() || maxKeystrokeGap.isNegative()) {
            throw new IllegalArgumentException("maxKeystrokeGap must be positive");
        }
        this.maxKeystrokeGap = maxKeystrokeGap;
    }

    public void onCharacter(char ch) {
        if (Character.isISOControl(ch)) {
            return;
        }
        Instant now = clock.instant();
        if (lastKeyTime != null && Duration.between(lastKeyTime, now).compareTo(maxKeystrokeGap) > 0) {
            buffer.setLength(0);
        }
        buffer.append(ch);
        lastKeyTime = now;
    }

    public Optional<String> onEnter() {
        Instant now = clock.instant();
        boolean expired = lastKeyTime == null
                || Duration.between(lastKeyTime, now).compareTo(maxKeystrokeGap) > 0;

        String result = buffer.toString().trim();
        reset();

        if (expired || result.length() < MIN_BARCODE_LENGTH) {
            return Optional.empty();
        }
        return Optional.of(result);
    }

    public Optional<String> simulateScan(String barcode) {
        reset();
        if (barcode == null || barcode.isBlank()) {
            return Optional.empty();
        }
        for (char ch : barcode.trim().toCharArray()) {
            onCharacter(ch);
        }
        return onEnter();
    }

    public void reset() {
        buffer.setLength(0);
        lastKeyTime = null;
    }
}

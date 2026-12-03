package hu.unideb.inf.javafx.input;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShelfScanVerifierTest {

    private final ShelfScanVerifier verifier = new ShelfScanVerifier();

    @Test
    void matchesIgnoringCaseAndWhitespace() {
        var result = verifier.verify("S-04-12", "  s-04-12 ");

        assertTrue(result.matched());
        assertNull(result.errorMessage());
    }

    @Test
    void failsWithHungarianMessageWhenShelfDoesNotMatch() {
        var result = verifier.verify("S-04-12", "S-99-01");

        assertFalse(result.matched());
        assertTrue(result.errorMessage().contains("Hibás polc"));
        assertTrue(result.errorMessage().contains("S-04-12"));
        assertTrue(result.errorMessage().contains("S-99-01"));
    }

    @Test
    void failsWhenScannedCodeIsNullOrBlank() {
        assertFalse(verifier.verify("S-04-12", null).matched());
        assertFalse(verifier.verify("S-04-12", "   ").matched());
    }
    @Test
    void failsWhenExpectedShelfCodeIsNullOrBlank() {
        assertFalse(verifier.verify(null, "S-04-12").matched());
        assertFalse(verifier.verify("   ", "S-04-12").matched());
    }
}
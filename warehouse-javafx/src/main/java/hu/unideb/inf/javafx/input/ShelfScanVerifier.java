package hu.unideb.inf.javafx.input;

public class ShelfScanVerifier
{

    public record VerificationResult(boolean matched, String errorMessage)
    {
        public static VerificationResult ok()
        {
            return new VerificationResult(true, null);
        }

        public static VerificationResult fail(String message)
        {
            return new VerificationResult(false, message);
        }
    }

    public VerificationResult verify(String expectedShelfCode, String scannedShelfCode)
    {
        if (expectedShelfCode == null || expectedShelfCode.isBlank())
        {
            return VerificationResult.fail("Nincs megadva elvárt polckód.");
        }
        if (scannedShelfCode == null || scannedShelfCode.isBlank())
        {
            return VerificationResult.fail("Nincs beolvasott polckód.");
        }

        String expected = expectedShelfCode.trim();
        String scanned = scannedShelfCode.trim();

        if (!expected.equalsIgnoreCase(scanned))
        {
            return VerificationResult.fail(
                    "Hibás polc! Elvárt: " + expected + ", beolvasott: " + scanned
            );
        }
        return VerificationResult.ok();
    }
}
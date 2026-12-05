package hu.unideb.inf.javafx.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProblemDetailParserTest {

    private final ProblemDetailParser parser = new ProblemDetailParser();

    @Test
    void parses409CapacityConflictProblemDetail() {
        String json = """
                {
                  "type": "https://smartwms.hu/errors/shelf-capacity-exceeded",
                  "title": "Shelf Capacity Exceeded",
                  "status": 409,
                  "detail": "A polc (S-04-12) teherbírása meghaladná a maximális 500 kg-ot."
                }
                """;

        ApiProblemException ex = parser.parse(409, json);

        assertEquals(409, ex.getStatus());
        assertEquals("Shelf Capacity Exceeded", ex.getTitle());
        assertEquals("https://smartwms.hu/errors/shelf-capacity-exceeded", ex.getType());
        assertTrue(ex.getDetail().contains("S-04-12"));
        assertTrue(ex.getFieldErrors().isEmpty());
    }

    @Test
    void parses400ValidationProblemWithFieldErrors() {
        String json = """
                {
                  "title": "Validation Failed",
                  "status": 400,
                  "detail": "Hibás mezők",
                  "fieldErrors": {
                    "quantity": "Pozitív szám kell",
                    "batchNumber": "Kötelező mező"
                  }
                }
                """;

        ApiProblemException ex = parser.parse(400, json);

        assertEquals(400, ex.getStatus());
        assertEquals("Pozitív szám kell", ex.getFieldErrors().get("quantity"));
        assertEquals("Kötelező mező", ex.getFieldErrors().get("batchNumber"));
    }

    @Test
    void parsesErrorsKeyAndHandlesBlankOrInvalidJson() {
        String errorsJson = """
                { "status": 400, "title": "Bad Request", "errors": { "sku": "Nem található" } }
                """;
        ApiProblemException fromErrors = parser.parse(400, errorsJson);
        assertEquals("Nem található", fromErrors.getFieldErrors().get("sku"));

        ApiProblemException blank = parser.parse(500, "   ");
        assertEquals(500, blank.getStatus());
        assertTrue(blank.getTitle().contains("500"));

        ApiProblemException invalid = parser.parse(502, "<html>Bad Gateway</html>");
        assertEquals(502, invalid.getStatus());
        assertEquals("<html>Bad Gateway</html>", invalid.getDetail());
    }
}
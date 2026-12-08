package hu.unideb.inf.backend.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClockConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfig.class);

    @Test
    @DisplayName("Alapértelmezett időzóna Europe/Budapest a Spring kontextusban")
    void defaultsToEuropeBudapestInApplicationContext() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            Clock clock = context.getBean(Clock.class);
            assertEquals(ZoneId.of("Europe/Budapest"), clock.getZone());
        });
    }

    @Test
    @DisplayName("Egyedi wms.timezone tulajdonság (UTC) beállítja a Clock időzónáját")
    void supportsCustomUtcTimezoneProperty() {
        contextRunner
                .withPropertyValues("wms.timezone=UTC")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    Clock clock = context.getBean(Clock.class);
                    assertEquals(ZoneId.of("UTC"), clock.getZone());
                });
    }

    @Test
    @DisplayName("Null vagy üres időzóna esetén Europe/Budapest alapértéket használ, érvénytelennél kivételt dob")
    void handlesNullBlankTrimmedAndInvalidTimezones() {
        ClockConfig config = new ClockConfig();

        assertEquals(ZoneId.of("Europe/Budapest"), config.clock(null).getZone());
        assertEquals(ZoneId.of("Europe/Budapest"), config.clock("   ").getZone());
        assertEquals(ZoneId.of("UTC"), config.clock(" UTC ").getZone());
        assertThrows(DateTimeException.class, () -> config.clock("Invalid/Timezone"));
    }
}

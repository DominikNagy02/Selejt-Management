package hu.unideb.inf.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class ClockConfig {

    public static final String DEFAULT_TIMEZONE = "Europe/Budapest";

    @Bean
    public Clock clock(@Value("${wms.timezone:" + DEFAULT_TIMEZONE + "}") String timezone) {
        ZoneId zoneId = (timezone == null || timezone.isBlank())
                ? ZoneId.of(DEFAULT_TIMEZONE)
                : ZoneId.of(timezone.trim());
        return Clock.system(zoneId);
    }
}


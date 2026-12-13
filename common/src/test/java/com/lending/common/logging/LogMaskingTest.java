package com.lending.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.OutputStreamAppender;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The safety-net masks in logback-spring.xml really hide PAN, mobile numbers and JWTs. */
class LogMaskingTest {

    @Test
    void sensitiveValuesAreMaskedInJsonLogs() throws Exception {
        LoggerContext context = new LoggerContext();
        context.setMDCAdapter(new ch.qos.logback.classic.util.LogbackMDCAdapter());
        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(getClass().getResource("/logback-spring.xml"));
        OutputStreamAppender<ILoggingEvent> appender =
                (OutputStreamAppender<ILoggingEvent>) context.getLogger("ROOT").getAppender("JSON");

        ch.qos.logback.classic.Logger logger = context.getLogger("com.lending.test");
        LoggingEvent event = new LoggingEvent(getClass().getName(), logger, Level.INFO,
                "pan ABCDE1234F mobile 9876543210 token eyJhbGciOiJFUzI1NiJ9.eyJzdWIiOiJ4In0.c2ln", null, null);
        String json = new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
        context.stop();

        assertThat(json).contains("\"message\":\"pan **** mobile **** token ****\"");
    }
}

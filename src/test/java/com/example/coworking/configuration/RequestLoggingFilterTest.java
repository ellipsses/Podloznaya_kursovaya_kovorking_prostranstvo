package com.example.coworking.configuration;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestLoggingFilterTest {
    private final RequestLoggingFilter filter = new RequestLoggingFilter();
    private final Logger logger = (Logger) LoggerFactory.getLogger(RequestLoggingFilter.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Level originalLevel;

    @BeforeEach
    void captureLogs() {
        originalLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseAppender() {
        logger.detachAppender(appender);
        logger.setLevel(originalLevel);
        appender.stop();
    }

    @ParameterizedTest
    @CsvSource({"200, INFO", "401, WARN", "403, WARN", "500, ERROR"})
    void recordsFinalStatusWithoutRequestSecrets(int status, String level) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setQueryString("password=query-secret");
        request.addHeader("Authorization", "Bearer token-secret");
        request.setContent("{\"password\":\"body-secret\"}".getBytes());
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> response.setStatus(status));

        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.valueOf(level));
        assertThat(event.getFormattedMessage())
                .contains("POST /api/v1/auth/login", "status=" + status, "durationMs=")
                .doesNotContain("query-secret", "token-secret", "body-secret");
    }

    @Test
    void logsFailureAndPropagatesOriginalException() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/workspaces");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ServletException failure = new ServletException("sensitive exception details");

        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            throw failure;
        })).isSameAs(failure);

        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getFormattedMessage())
                .contains("status=500", "exception=ServletException")
                .doesNotContain("sensitive exception details");
    }

    @Test
    void passesStaticResourcesThroughWithoutRequestLog() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/style.css");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> response.setStatus(204));

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(appender.list).isEmpty();
    }
}

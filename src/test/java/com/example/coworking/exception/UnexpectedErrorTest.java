package com.example.coworking.exception;

import com.example.coworking.configuration.ApiExceptionFilter;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UnexpectedErrorTest {
    @RestController
    static class BrokenController {
        @GetMapping("/api/fail")
        public void fail() {
            throw new IllegalStateException("Internal database password=secret");
        }
    }

    @Test
    void unexpectedControllerExceptionHasSafeUniformResponse() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new BrokenController())
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        mvc.perform(get("/api/fail")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.statusCode").value(500))
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервера. Повторите попытку позже"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
        mvc.perform(post("/api/fail")).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.statusCode").value(405));
        mvc.perform(get("/missing")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void failureBeforeControllerUsesSameJsonFormat(boolean databaseUnavailable) throws Exception {
        var filter = new ApiExceptionFilter();
        var request = new MockHttpServletRequest("GET", "/api/v1/me");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            if (databaseUnavailable) throw new DataAccessResourceFailureException("private connection details");
            throw new IllegalStateException("private stack details");
        });
        assertThat(response.getStatus()).isEqualTo(databaseUnavailable ? 503 : 500);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).contains("\"statusCode\":", "\"message\":").doesNotContain("private");
    }

    @Test
    void databaseConstraintErrorsDoNotExposeSql() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var overlap = handler.dataConflict(new org.springframework.dao.DataIntegrityViolationException(
                "private SQL", new java.sql.SQLException("private query", "23P01")));
        assertThat(overlap.getStatusCode().value()).isEqualTo(409);
        assertThat(overlap.getBody().getMessage()).isEqualTo("Это время уже занято");
        var unique = handler.dataConflict(new org.springframework.dao.DataIntegrityViolationException(
                "private SQL", new java.sql.SQLException("private query", "23505")));
        var other = handler.dataConflict(new org.springframework.dao.DataIntegrityViolationException("private SQL"));
        assertThat(unique.getBody().getMessage()).isEqualTo(other.getBody().getMessage()).doesNotContain("private");
        assertThat(handler.versionConflict().getStatusCode().value()).isEqualTo(409);
    }

    @Test
    void preservesFrameworkStatusCodes() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        assertThat(handler.requestStatus(new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND))
                .getBody().getMessage()).isEqualTo("Адрес не найден");
        assertThat(handler.requestStatus(new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST))
                .getStatusCode().value()).isEqualTo(400);
        assertThat(handler.unexpected(new org.springframework.web.HttpMediaTypeNotSupportedException("private"))
                .getStatusCode().value()).isEqualTo(415);
        assertThat(handler.unexpected(new org.springframework.web.HttpMediaTypeNotAcceptableException("private"))
                .getStatusCode().value()).isEqualTo(406);
        assertThat(handler.databaseUnavailable(new org.springframework.transaction.CannotCreateTransactionException("private"))
                .getStatusCode().value()).isEqualTo(503);
    }

    @Test
    void filterSkipsStaticFilesAndHandlesUnavailableOrCommittedResponses() throws Exception {
        var filter = new ApiExceptionFilter();
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/images/office.png"), response,
                (req, res) -> res.getWriter().write("image"));
        assertThat(response.getContentAsString()).isEqualTo("image");
        var unavailable = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/me"), unavailable,
                (req, res) -> { throw new org.springframework.transaction.CannotCreateTransactionException("private"); });
        assertThat(unavailable.getStatus()).isEqualTo(503);
        var committed = new MockHttpServletResponse();
        committed.flushBuffer();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> filter.doFilter(
                new MockHttpServletRequest("GET", "/api/v1/me"), committed,
                (req, res) -> { throw new IllegalStateException("private"); }))
                .isInstanceOf(jakarta.servlet.ServletException.class);
    }
}

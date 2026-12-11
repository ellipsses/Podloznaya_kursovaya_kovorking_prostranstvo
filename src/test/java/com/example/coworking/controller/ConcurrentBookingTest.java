package com.example.coworking.controller;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Проверяет конкуренцию двух HTTP-запросов с отдельными соединениями и транзакциями PostgreSQL.
 */
@SpringBootTest(properties = {
        "coworking.demo=true",
        "spring.datasource.hikari.schema=test_schema",
        "spring.datasource.hikari.connection-init-sql=CREATE SCHEMA IF NOT EXISTS test_schema;",
        "spring.liquibase.default-schema=test_schema",
        "spring.liquibase.liquibase-schema=test_schema",
        "spring.liquibase.change-log=classpath:db/changelog/db.changelog-test.yaml"
})
class ConcurrentBookingTest {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    @Test
    void twoClientsCompetingForSameIntervalCreateExactlyOneBooking() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String email = "race-" + UUID.randomUUID() + "@example.com";
        Long clientId = null;
        Long workspaceId = null;
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        try {
            var registration = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"fullName\":\"Тест конкуренции\",\"password\":\"race-password\"}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            clientId = ((Number) JsonPath.read(registration, "$.id")).longValue();
            String manager = login(mvc, "manager@example.com", "manager-demo-21");
            String firstClient = login(mvc, "client@example.com", "client-demo-21");
            String secondClient = login(mvc, email, "race-password");
            String workspace = mvc.perform(post("/api/v1/workspaces/save").header("Authorization", manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"zoneId\":1,\"code\":\"RACE-" + UUID.randomUUID().toString().substring(0, 12)
                                    + "\",\"name\":\"Тест конкуренции\",\"type\":\"OPEN_DESK\",\"capacity\":1,\"pricePerHour\":100,\"active\":true,\"amenityIds\":[]}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            workspaceId = ((Number) JsonPath.read(workspace, "$.id")).longValue();
            LocalDate day = LocalDate.now(clock).plusDays(2);
            while (Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from holidays where holiday_date=?)",
                    Boolean.class, day))) day = day.plusDays(1);
            String body = "{\"workspaceId\":" + workspaceId + ",\"start\":\"" + day
                    + "T10:00\",\"end\":\"" + day + "T11:00\",\"guestsCount\":1}";
            var first = executor.submit(() -> compete(mvc, firstClient, body, ready, release));
            var second = executor.submit(() -> compete(mvc, secondClient, body, ready, release));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            release.countDown();
            assertThat(java.util.List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject("select count(*) from bookings where workspace_id=?", Long.class, workspaceId))
                    .isEqualTo(1L);
            assertThat(jdbc.queryForObject("""
                    select count(*) from audit_log where action='BOOKING_CREATED'
                    and entity_id in (select id from bookings where workspace_id=?)
                    """, Long.class, workspaceId)).isEqualTo(1L);
        } finally {
            release.countDown();
            executor.shutdownNow();
            if (!executor.awaitTermination(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Потоки бронирования не завершились");
            }
            if (workspaceId != null) {
                jdbc.update("delete from audit_log where action like 'BOOKING_%' and entity_id in (select id from bookings where workspace_id=?)", workspaceId);
                jdbc.update("delete from bookings where workspace_id=?", workspaceId);
                jdbc.update("delete from audit_log where action like 'WORKSPACE_%' and entity_id=?", workspaceId);
                jdbc.update("delete from workspace_amenities where workspace_id=?", workspaceId);
                jdbc.update("delete from workspaces where id=?", workspaceId);
            }
            if (clientId != null) {
                jdbc.update("delete from user_roles where user_id=?", clientId);
                jdbc.update("delete from users where id=?", clientId);
            }
        }
    }

    private int compete(MockMvc mvc, String token, String body, CountDownLatch ready, CountDownLatch release) throws Exception {
        ready.countDown();
        if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Не получен сигнал старта");
        return mvc.perform(post("/api/v1/bookings").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
    }

    private String login(MockMvc mvc, String email, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.token");
    }
}

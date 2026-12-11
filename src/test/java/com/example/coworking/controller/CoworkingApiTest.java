package com.example.coworking.controller;

import com.example.coworking.model.BookingStatus;
import com.example.coworking.repository.BookingRepository;
import com.example.coworking.repository.UserRepository;
import com.example.coworking.service.impl.BookingServiceImpl;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "coworking.demo=true",
        "spring.datasource.hikari.schema=test_schema",
        "spring.datasource.hikari.connection-init-sql=CREATE SCHEMA IF NOT EXISTS test_schema;",
        "spring.liquibase.default-schema=test_schema",
        "spring.liquibase.liquibase-schema=test_schema",
        "spring.liquibase.change-log=classpath:db/changelog/db.changelog-test.yaml"
})
@Transactional
class CoworkingApiTest {
    @Autowired WebApplicationContext context;
    @Autowired Clock clock;
    @Autowired UserRepository users;
    @Autowired BookingRepository bookings;
    @Autowired BookingServiceImpl bookingService;
    private MockMvc mvc;

    @BeforeEach
    void configureMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void registrationLoginProfileAndValidation() throws Exception {
        mvc.perform(get("/api/v1/workspaces")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        send(post("/api/v1/auth/register"), null, account("visitor@example.com"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.roles[0]").value("CLIENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
        send(post("/api/v1/auth/register"), null, account("Visitor@example.com")).andExpect(status().isConflict());
        send(post("/api/v1/auth/register"), null, "{\"email\":\"bad\"}").andExpect(status().isBadRequest());
        send(post("/api/v1/auth/login"), null, "{\"email\":\"visitor@example.com\",\"password\":\"incorrect\"}")
                .andExpect(status().isUnauthorized());
        String token = login("VISITOR@example.com", "visitor-password");
        send(put("/api/v1/me"), token, "{\"fullName\":\"Новое имя\",\"phone\":\"+79001234567\",\"password\":\"new-password\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Новое имя"));
        login("visitor@example.com", "new-password");
        mvc.perform(get("/api/v1/users").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/not-found").header("Authorization", token)).andExpect(status().isNotFound());
    }

    @Test
    void catalogSupportsCrudSearchAndCompoundFilters() throws Exception {
        String manager = staff("manager");
        String client = staff("client");
        String body = workspace("ZZ", "Тестовое место", true);
        send(post("/api/v1/workspaces/save"), client, body).andExpect(status().isForbidden());
        send(post("/api/v1/workspaces/save"), manager, body.replace("\"capacity\":2", "\"capacity\":0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("capacity")));
        int id = id(send(post("/api/v1/workspaces/save"), manager, body).andExpect(status().isCreated()));
        mvc.perform(get("/api/v1/workspaces/info/" + id).header("Authorization", client))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amenities.length()").value(2));
        mvc.perform(get("/api/v1/workspaces").header("Authorization", client)
                        .param("q", "ZZ").param("zoneId", "1").param("type", "OPEN_DESK").param("capacity", "2")
                        .param("maxPrice", "100").param("amenityIds", "1", "4").param("sort", "zone"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/v1/workspaces?sort=bad").header("Authorization", client)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/workspaces?page=-1").header("Authorization", client)).andExpect(status().isBadRequest());
        send(put("/api/v1/workspaces/" + id), manager, workspace("ZZ", "Обновлённое", false)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/workspaces/" + id).header("Authorization", client)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/workspaces/" + id).header("Authorization", manager)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/catalog").header("Authorization", client))
                .andExpect(status().isOk()).andExpect(jsonPath("$.zones.length()").value(3))
                .andExpect(jsonPath("$.tariffs.length()").value(3));
    }

    @Test
    void bookingOverlapOwnershipAndAvailability() throws Exception {
        String client = staff("client");
        String manager = staff("manager");
        send(post("/api/v1/auth/register"), null, account("other@example.com")).andExpect(status().isCreated());
        String other = login("other@example.com", "visitor-password");
        LocalDateTime start = start();
        int id = book(client, 1, start);
        send(post("/api/v1/bookings"), other, interval(1, start.plusMinutes(30), start.plusHours(2)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Это время уже занято"));
        book(other, 1, start.plusHours(1));
        mvc.perform(get("/api/v1/bookings/" + id).header("Authorization", other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/bookings/my?sort=created").header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/workspaces/1/availability").header("Authorization", client).param("date", start.toLocalDate().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].client").doesNotExist());
        mvc.perform(get("/api/v1/workspaces").header("Authorization", client)
                        .param("q", "OS-01").param("freeFrom", start.toString()).param("freeTo", start.plusHours(1).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        mvc.perform(delete("/api/v1/workspaces/1").header("Authorization", manager)).andExpect(status().isConflict());
        send(put("/api/v1/workspaces/1"), manager, workspace("OS-01", "Стол", false)).andExpect(status().isConflict());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"REJECT_REQUEST", "APPROVE_FREE", "APPROVE_WITH_PENALTY"})
    void cancellationDecisionNotifiesOnlyOwnerAndCanBeRead(String decision) throws Exception {
        String client = staff("client");
        String manager = staff("manager");
        send(post("/api/v1/auth/register"), null, account("notification-other@example.com"))
                .andExpect(status().isCreated());
        String other = login("notification-other@example.com", "visitor-password");
        int bookingId = book(client, 1, start());
        action(client, bookingId, 0, "REQUEST_CANCEL", "Изменились планы").andExpect(status().isOk());
        mvc.perform(get("/api/v1/notifications").header("Authorization", client))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        action(manager, bookingId, 1, decision, "").andExpect(status().isOk());
        String reentered = staff("client");
        String response = mvc.perform(get("/api/v1/notifications").header("Authorization", reentered))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$[0].decision").value(decision))
                .andReturn().getResponse().getContentAsString();
        int notificationId = JsonPath.read(response, "$[0].id");
        mvc.perform(get("/api/v1/notifications").header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(patch("/api/v1/notifications/" + notificationId + "/read").header("Authorization", other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notifications").header("Authorization", manager)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/notifications/" + notificationId + "/read").header("Authorization", reentered))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notifications").header("Authorization", reentered))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        if (decision.equals("REJECT_REQUEST")) {
            action(client, bookingId, 2, "REQUEST_CANCEL", "Новая заявка").andExpect(status().isOk());
            action(manager, bookingId, 3, "APPROVE_FREE", "").andExpect(status().isOk());
            mvc.perform(get("/api/v1/notifications").header("Authorization", reentered))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].decision").value("APPROVE_FREE"));
        }
    }

    @Test
    void databaseRejectsOverlapsEvenWithoutServiceValidation() throws Exception {
        LocalDateTime start = start();
        int id = book(staff("client"), 1, start);
        var jdbc = context.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        String sql = """
                insert into bookings (user_id, workspace_id, start_at, end_at, guests_count, status,
                    price_per_hour, discount_percent, total_price, created_at, version)
                select user_id, workspace_id, start_at, end_at, guests_count, status,
                    price_per_hour, discount_percent, total_price, created_at, version
                from bookings where id = ?
                """;
        String state = jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<String>) connection -> {
            var savepoint = connection.setSavepoint();
            try (var statement = connection.prepareStatement(sql)) {
                statement.setInt(1, id);
                statement.executeUpdate();
                return null;
            } catch (java.sql.SQLException exception) {
                return exception.getSQLState();
            } finally {
                connection.rollback(savepoint);
                connection.releaseSavepoint(savepoint);
            }
        });
        org.assertj.core.api.Assertions.assertThat(state).isEqualTo("23P01");
    }

    @Test
    void versionedMoveConfirmationAndCancellationRequest() throws Exception {
        String client = staff("client");
        String manager = staff("manager");
        LocalDateTime start = start();
        int id = book(client, 2, start);
        send(put("/api/v1/bookings/" + id), client, "{\"version\":0,\"booking\":" + interval(2, start.plusHours(2), start.plusHours(3)) + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        action(manager, id, 0, "CONFIRM", "").andExpect(status().isConflict());
        action(manager, id, 1, "CONFIRM", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        action(client, id, 2, "CANCEL", "").andExpect(status().isConflict());
        action(client, id, 2, "REQUEST_CANCEL", "").andExpect(status().isBadRequest());
        action(client, id, 2, "REQUEST_CANCEL", "Изменились планы").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCEL_REQUESTED"));
        action(manager, id, 3, "REJECT_REQUEST", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        action(client, id, 4, "REQUEST_CANCEL", "Изменились планы").andExpect(status().isOk());
        action(manager, id, 5, "APPROVE_FREE", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.penaltyAmount").value(0));
        mvc.perform(get("/api/v1/audit").header("Authorization", staff("admin")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].action").value("BOOKING_APPROVE_FREE"));
    }

    @Test
    void invalidBookingAndDirectCancellation() throws Exception {
        String client = staff("client");
        LocalDateTime start = start();
        send(post("/api/v1/bookings"), client, interval(1, start, start.plusMinutes(30))).andExpect(status().isBadRequest());
        send(post("/api/v1/bookings"), client, interval(1, start.plusMinutes(5), start.plusHours(1))).andExpect(status().isBadRequest());
        send(post("/api/v1/bookings"), client, interval(1, start.minusDays(8), start.minusDays(8).plusHours(1))).andExpect(status().isBadRequest());
        send(post("/api/v1/bookings"), client, interval(1, start.withHour(6), start.withHour(7))).andExpect(status().isBadRequest());
        send(post("/api/v1/bookings"), client, interval(1, start, start.plusHours(1)).replace("guestsCount\":1", "guestsCount\":99"))
                .andExpect(status().isBadRequest());
        int id = book(client, 1, start);
        action(client, id, 0, "CANCEL", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void managerBooksWithAssignedTariffAndSeesStatistics() throws Exception {
        String manager = staff("manager");
        Long clientId = userId("client");
        send(patch("/api/v1/users/" + clientId + "/tariff"), manager, "{\"tariffId\":3,\"until\":\"" + start().toLocalDate() + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.tariffId").value(3));
        send(post("/api/v1/bookings/for-client"), manager,
                "{\"clientId\":" + clientId + ",\"booking\":" + interval(1, start(), start().plusHours(1)) + "}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.discountPercent").value(20)).andExpect(jsonPath("$.totalPrice").value(200.0));
        mvc.perform(get("/api/v1/bookings?status=CONFIRMED&sort=price&clientId=" + clientId).header("Authorization", manager))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/stats").header("Authorization", manager)).andExpect(status().isOk())
                .andExpect(jsonPath("$.averageMinutes").value(60)).andExpect(jsonPath("$.bookingsByStatus.CONFIRMED").value(1));
        mvc.perform(get("/api/v1/stats").header("Authorization", staff("admin"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(3));
        mvc.perform(get("/api/v1/stats").header("Authorization", staff("client"))).andExpect(status().isForbidden());
    }

    @Test
    void adminUpdatesAccessImmediatelyAndManagesAccounts() throws Exception {
        String admin = staff("admin");
        String client = staff("client");
        Long clientId = userId("client");
        int bookingId = book(client, 1, start());
        String blocked = "{\"role\":\"CLIENT\",\"blocked\":true}";
        send(put("/api/v1/users/" + userId("admin")), admin, blocked).andExpect(status().isConflict());
        send(put("/api/v1/users/" + clientId), admin, blocked).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me").header("Authorization", client)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/bookings/" + bookingId).header("Authorization", staff("manager")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.penaltyAmount").value(0));
        int createdId = id(send(post("/api/v1/users/save"), admin, "{\"account\":" + account("new@example.com") + ",\"role\":\"MANAGER\"}")
                .andExpect(status().isCreated()));
        mvc.perform(get("/api/v1/users?q=new&role=MANAGER&blocked=false").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        String oldToken = login("new@example.com", "visitor-password");
        mvc.perform(delete("/api/v1/users/" + createdId).header("Authorization", admin)).andExpect(status().isNoContent());
        send(post("/api/v1/auth/register"), null, account("new@example.com")).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/me").header("Authorization", oldToken)).andExpect(status().isUnauthorized());
    }

    @Test
    void schedulerClosesExpiredBookings() throws Exception {
        String client = staff("client");
        String manager = staff("manager");
        int pending = book(client, 1, start());
        int confirmed = book(client, 2, start());
        action(manager, confirmed, 0, "CONFIRM", "").andExpect(status().isOk());
        for (Long id : new Long[]{(long) pending, (long) confirmed}) {
            var booking = bookings.findById(id).orElseThrow();
            booking.setStartAt(clock.instant().minusSeconds(7200));
            booking.setEndAt(clock.instant().minusSeconds(3600));
        }
        bookings.flush();
        bookingService.refreshStatuses();
        org.assertj.core.api.Assertions.assertThat(bookings.findById((long) pending).orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
        org.assertj.core.api.Assertions.assertThat(bookings.findById((long) confirmed).orElseThrow().getStatus()).isEqualTo(BookingStatus.COMPLETED);
    }

    @Test
    void servesFrontendAndSwagger() throws Exception {
        String home = mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(home).contains("Каталог");
        String about = mvc.perform(get("/about.html")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(about).contains("ТРПО24-4");
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/bookings']").exists());
    }


    @Test
    void catalogRejectsInvalidPageSizesAndMissingIntervalEnd() throws Exception {
        String client = staff("client");
        for (String size : new String[]{"0", "101"}) {
            mvc.perform(get("/api/v1/workspaces").param("size", size).header("Authorization", client))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/workspaces").param("freeTo", start().plusHours(1).toString())
                .header("Authorization", client)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/workspaces").param("freeFrom", "2026-12-31T10:00")
                .param("freeTo", "2026-12-31T11:00").header("Authorization", client))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void bookingHistoryFiltersKeepOnlyMatchingRows() throws Exception {
        send(post("/api/v1/auth/register"), null, account("history-filters@example.com")).andExpect(status().isCreated());
        String client = login("history-filters@example.com", "visitor-password");
        String manager = staff("manager");
        LocalDateTime start = start();
        int first = book(client, 1, start);
        int second = book(client, 2, start);
        action(manager, second, 0, "CONFIRM", "").andExpect(status().isOk());
        mvc.perform(get("/api/v1/bookings/my").header("Authorization", client)
                .param("status", "NEW").param("workspaceId", "1")
                .param("from", start.toLocalDate().toString()).param("to", start.toLocalDate().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(first));
        mvc.perform(get("/api/v1/bookings/my").header("Authorization", client)
                .param("from", start.plusDays(1).toLocalDate().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/bookings/my").header("Authorization", client)
                .param("to", start.minusDays(1).toLocalDate().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/bookings/my").header("Authorization", client).param("workspaceId", "99999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/bookings").header("Authorization", manager).param("clientId", "99999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/bookings/my").header("Authorization", client).param("sort", "invalid"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/bookings/my").header("Authorization", client)
                .param("from", "2027-01-02").param("to", "2027-01-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsExpiredTariffsAndNonClientRecipients() throws Exception {
        String manager = staff("manager");
        send(patch("/api/v1/users/" + userId("manager") + "/tariff"), manager, "{\"tariffId\":1}")
                .andExpect(status().isBadRequest());
        send(patch("/api/v1/users/" + userId("client") + "/tariff"), manager,
                "{\"tariffId\":1,\"until\":\"" + LocalDate.now(clock).minusDays(1) + "\"}")
                .andExpect(status().isBadRequest());
        send(patch("/api/v1/users/" + userId("client") + "/tariff"), manager, "{\"tariffId\":99999}")
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/stats").header("Authorization", manager)
                .param("from", "2027-01-02").param("to", "2027-01-01")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/stats").header("Authorization", manager)
                .param("from", "2025-01-01").param("to", "2027-01-01")).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/users/" + userId("admin")).header("Authorization", staff("admin")))
                .andExpect(status().isConflict());
    }

    private ResultActions action(String token, int id, int version, String command, String reason) throws Exception {
        return send(patch("/api/v1/bookings/" + id + "/status"), token,
                "{\"version\":" + version + ",\"command\":\"" + command + "\",\"reason\":\"" + reason + "\"}");
    }

    private int book(String token, int workspace, LocalDateTime start) throws Exception {
        return id(send(post("/api/v1/bookings"), token, interval(workspace, start, start.plusHours(1)))
                .andExpect(status().isCreated()));
    }

    private String interval(int workspace, LocalDateTime start, LocalDateTime end) {
        return "{\"workspaceId\":" + workspace + ",\"start\":\"" + start + "\",\"end\":\"" + end + "\",\"guestsCount\":1}";
    }

    private LocalDateTime start() {
        LocalDate date = LocalDate.now(clock).plusDays(3);
        if (date.equals(LocalDate.of(2026, 12, 31)) || date.equals(LocalDate.of(2027, 1, 1))) date = date.plusDays(2);
        return date.atTime(LocalTime.of(10, 0));
    }

    private String workspace(String code, String name, boolean active) {
        return "{\"zoneId\":1,\"code\":\"" + code + "\",\"name\":\"" + name
                + "\",\"type\":\"OPEN_DESK\",\"capacity\":2,\"pricePerHour\":100,\"active\":" + active + ",\"amenityIds\":[1,4]}";
    }

    private String account(String email) {
        return "{\"email\":\"" + email + "\",\"fullName\":\"Посетитель\",\"password\":\"visitor-password\"}";
    }

    private Long userId(String role) {
        return users.findByEmail(role + "@example.com").orElseThrow().getId();
    }

    private String staff(String role) throws Exception {
        return login(role + "@example.com", role + "-demo-21");
    }

    private String login(String email, String password) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        return "Bearer " + JsonPath.read(send(post("/api/v1/auth/login"), null, body).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
    }

    private int id(ResultActions response) throws Exception {
        return JsonPath.read(response.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        if (token != null) request.header("Authorization", token);
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }
}

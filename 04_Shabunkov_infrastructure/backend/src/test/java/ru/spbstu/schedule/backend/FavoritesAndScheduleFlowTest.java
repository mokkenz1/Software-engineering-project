package ru.spbstu.schedule.backend;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import ru.spbstu.schedule.common.model.Lesson;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class FavoritesAndScheduleFlowTest {

    private static final String SCHEDULE_JSON = """
            {"week":{"date_start":"2026.12.28","date_end":"2027.01.03","is_odd":true},
             "days":[
               {"weekday":1,"date":"2026-12-28","lessons":[
                 {"subject":"Математический анализ","typeObj":{"abbr":"лек"},
                  "time_start":"10:00","time_end":"11:30",
                  "teachers":[{"id":1,"full_name":"Иванов Иван Иванович"}],
                  "auditories":[{"id":10,"name":"215","building":{"id":3,"name":"Гидрокорпус-1"}}]}]},
               {"weekday":3,"date":"2026-12-30","lessons":[
                 {"subject":"Физика","typeObj":{"abbr":"пр"},
                  "time_start":"12:00","time_end":"13:30","teachers":[],"auditories":[]}]}
             ]}
            """;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    static final WireMockServer ruz = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        ruz.start();
    }

    @DynamicPropertySource
    static void ruzUrl(DynamicPropertyRegistry registry) {
        registry.add("ruz.base-url", () -> "http://localhost:" + ruz.port());
    }

    @AfterAll
    static void stopRuz() {
        ruz.stop();
    }

    @Autowired
    TestRestTemplate rest;

    @BeforeEach
    void resetRuz() {
        ruz.resetAll();
    }

    private ResponseEntity<FavoriteService.Favorite> addGroup(long telegramId, long externalId) {
        return rest.postForEntity("/api/v1/users/{tg}/favorites/group",
                Map.of("externalId", externalId, "name", "group-" + externalId),
                FavoriteService.Favorite.class, telegramId);
    }

    @Test
    void userAddsGroupToFavoritesAndGetsWeekSchedule() {
        ruz.stubFor(get(urlPathEqualTo("/scheduler/35376")).willReturn(okJson(SCHEDULE_JSON)));

        ResponseEntity<FavoriteService.Favorite> added = addGroup(111, 35376);
        assertEquals(HttpStatus.CREATED, added.getStatusCode());
        assertTrue(added.getBody().primary(), "первая закладка типа должна стать основной");

        FavoriteService.Favorite[] favorites = rest.getForObject(
                "/api/v1/users/{tg}/favorites?type=group", FavoriteService.Favorite[].class, 111);
        assertEquals(1, favorites.length);
        assertEquals(35376L, favorites[0].externalId());

        Lesson[] week = rest.getForObject(
                "/api/v1/schedule?type=group&externalId={id}&range=week&date=2026-12-28", Lesson[].class, favorites[0].externalId());
        assertEquals(2, week.length);
        assertEquals("Математический анализ", week[0].subject());
        assertEquals("Гидрокорпус-1", week[0].building());
        assertEquals("215", week[0].room());
        assertEquals("Физика", week[1].subject());

        ruz.verify(getRequestedFor(urlPathEqualTo("/scheduler/35376"))
                .withQueryParam("date", equalTo("2026-12-28")));
    }

    @Test
    void secondFavoriteIsNotPrimaryAndPrimaryCanBeSwitched() {
        assertTrue(addGroup(222, 1).getBody().primary());
        assertFalse(addGroup(222, 2).getBody().primary());

        rest.exchange("/api/v1/users/{tg}/favorites/group/2/primary", HttpMethod.PUT, null, Void.class, 222);

        FavoriteService.Favorite[] favorites = rest.getForObject(
                "/api/v1/users/{tg}/favorites?type=group", FavoriteService.Favorite[].class, 222);
        assertEquals(2, favorites.length);
        assertEquals(2L, favorites[0].externalId(), "основная закладка идёт первой");
        assertTrue(favorites[0].primary());
        assertFalse(favorites[1].primary());
    }

    @Test
    void removingPrimaryPromotesAnotherFavorite() {
        addGroup(444, 1);
        addGroup(444, 2);

        rest.delete("/api/v1/users/{tg}/favorites/group/1", 444);

        FavoriteService.Favorite[] favorites = rest.getForObject(
                "/api/v1/users/{tg}/favorites?type=group", FavoriteService.Favorite[].class, 444);
        assertEquals(1, favorites.length);
        assertTrue(favorites[0].primary());
    }

    @Test
    void limitOfFiveFavoritesPerTypeIsEnforced() {
        for (long id = 1; id <= 5; id++) {
            assertEquals(HttpStatus.CREATED, addGroup(333, id).getStatusCode());
        }
        assertEquals(HttpStatus.CONFLICT, addGroup(333, 6).getStatusCode());
    }

    @Test
    void ruzOutageIsReportedAsBadGateway() {
        ruz.stubFor(get(urlPathEqualTo("/scheduler/35376")).willReturn(aResponse().withStatus(500)));

        ResponseEntity<String> response = rest.getForEntity(
                "/api/v1/schedule?type=group&externalId=35376&range=week&date=2026-12-28", String.class);

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
    }
    @Test
    void teacherAndGroupFavoritesHaveSeparatePrimaryFlags() {
        assertTrue(addGroup(555, 1).getBody().primary());
        var teacher = rest.postForEntity("/api/v1/users/555/favorites/teacher",
                Map.of("externalId", 1, "name", "teacher-1"), FavoriteService.Favorite.class);
        assertEquals(HttpStatus.CREATED, teacher.getStatusCode());
        assertTrue(teacher.getBody().primary());
        assertEquals(HttpStatus.CONFLICT, addGroup(555, 1).getStatusCode());
    }

    @Test
    void logicalRuzErrorReturnsBadGateway() {
        ruz.stubFor(get(urlPathEqualTo("/scheduler/35376")).willReturn(okJson("{\"error\":true}")));
        var response = rest.getForEntity(
                "/api/v1/schedule?type=group&externalId=35376&range=week&date=2026-12-28", String.class);
        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
    }
}

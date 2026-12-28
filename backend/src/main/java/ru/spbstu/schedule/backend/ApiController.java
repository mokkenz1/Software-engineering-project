package ru.spbstu.schedule.backend;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import ru.spbstu.schedule.common.model.Lesson;
import ru.spbstu.schedule.common.model.SubjectType;
import ru.spbstu.schedule.common.ruz.RuzClient;
import ru.spbstu.schedule.common.ruz.RuzSubject;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ApiController {

    public record UserRequest(long telegramId) {
    }

    public record UserResponse(long id, long telegramId) {
    }

    public record AddFavoriteRequest(long externalId, String name) {
    }

    private final RuzClient ruz;
    private final ScheduleService schedule;
    private final FavoriteService favorites;

    ApiController(RuzClient ruz, ScheduleService schedule, FavoriteService favorites) {
        this.ruz = ruz;
        this.schedule = schedule;
        this.favorites = favorites;
    }

    @PostMapping("/users")
    public UserResponse upsertUser(@RequestBody UserRequest req) {
        if (req.telegramId() <= 0) throw new IllegalArgumentException("telegramId");
        return new UserResponse(favorites.ensureUser(req.telegramId()), req.telegramId());
    }

    @GetMapping("/search")
    public List<RuzSubject> search(@RequestParam String q, @RequestParam String type) {
        if (q.trim().length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Запрос слишком короткий");
        }
        try {
            return ruz.search(SubjectType.parse(type), q.trim());
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "ruz.spbstu.ru недоступен", e);
        }
    }

    @GetMapping("/schedule")
    public List<Lesson> schedule(@RequestParam String type,
                                 @RequestParam long externalId,
                                 @RequestParam(defaultValue = "today") String range,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (externalId <= 0) throw new IllegalArgumentException("externalId");
        return schedule.get(SubjectType.parse(type), externalId,
                ScheduleService.Range.valueOf(range.toUpperCase()), date);
    }

    @GetMapping("/users/{telegramId}/favorites")
    public List<FavoriteService.Favorite> listFavorites(@PathVariable long telegramId, @RequestParam String type) {
        return favorites.list(telegramId, SubjectType.parse(type));
    }

    @PostMapping("/users/{telegramId}/favorites/{type}")
    @ResponseStatus(HttpStatus.CREATED)
    public FavoriteService.Favorite addFavorite(@PathVariable long telegramId, @PathVariable String type,
                                                @RequestBody AddFavoriteRequest req) {
        if (telegramId <= 0 || req.externalId() <= 0 || req.name() == null || req.name().isBlank()) {
            throw new IllegalArgumentException("telegramId, externalId или name");
        }
        return favorites.add(telegramId, SubjectType.parse(type), req.externalId(), req.name());
    }

    @DeleteMapping("/users/{telegramId}/favorites/{type}/{externalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFavorite(@PathVariable long telegramId, @PathVariable String type, @PathVariable long externalId) {
        favorites.remove(telegramId, SubjectType.parse(type), externalId);
    }

    @PutMapping("/users/{telegramId}/favorites/{type}/{externalId}/primary")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void makePrimary(@PathVariable long telegramId, @PathVariable String type, @PathVariable long externalId) {
        favorites.setPrimary(telegramId, SubjectType.parse(type), externalId);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public java.util.Map<String, String> badValue(IllegalArgumentException e) {
        return java.util.Map.of("error", "Некорректное значение параметра: " + e.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<java.util.Map<String, String>>
    handleStatusException(ResponseStatusException e) {
        return org.springframework.http.ResponseEntity
                .status(e.getStatusCode())
                .body(java.util.Map.of(
                        "error", e.getReason() == null
                                ? "Ошибка запроса" : e.getReason()));
    }
}

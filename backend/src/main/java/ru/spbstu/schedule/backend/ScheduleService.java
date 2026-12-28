package ru.spbstu.schedule.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import ru.spbstu.schedule.common.model.Lesson;
import ru.spbstu.schedule.common.model.SubjectType;
import ru.spbstu.schedule.common.ruz.RuzClient;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;

@Service
public class ScheduleService {

    public enum Range { TODAY, TOMORROW, DAY, WEEK }

    private final RuzClient ruz;
    private final Clock clock;
    private final ZoneId zone;

    ScheduleService(RuzClient ruz, Clock clock, @Value("${app.zone}") String zone) {
        this.ruz = ruz;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    /**
     * @param date используется только для DAY и WEEK; для TODAY и TOMORROW игнорируется
     */
    public List<Lesson> get(SubjectType type, long externalId, Range range, LocalDate date) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate anchor = switch (range) {
            case TODAY -> today;
            case TOMORROW -> today.plusDays(1);
            case DAY, WEEK -> {
                if (date == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Для range=day|week нужен параметр date");
                }
                yield date;
            }
        };

        List<Lesson> week;
        try {
            week = ruz.weekSchedule(type, externalId, anchor);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "ruz.spbstu.ru недоступен", e);
        }

        LocalDate from = range == Range.WEEK ? anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : anchor;
        LocalDate to = range == Range.WEEK ? from.plusDays(6) : anchor;

        return week.stream()
                .filter(l -> !l.date().isBefore(from) && !l.date().isAfter(to))
                .sorted(Comparator.comparing(Lesson::date).thenComparing(Lesson::timeStart))
                .toList();
    }
}

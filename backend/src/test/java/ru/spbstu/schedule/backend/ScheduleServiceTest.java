package ru.spbstu.schedule.backend;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import ru.spbstu.schedule.backend.ScheduleService.Range;
import ru.spbstu.schedule.common.model.Lesson;
import ru.spbstu.schedule.common.model.SubjectType;
import ru.spbstu.schedule.common.ruz.RuzClient;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScheduleServiceTest {

    // Среда, 23.12.2026, 22:30 UTC = четверг 24.12 01:30 по Москве
    private static final Clock LATE_EVENING_UTC =
            Clock.fixed(Instant.parse("2026-12-23T22:30:00Z"), ZoneOffset.UTC);

    private static Lesson lesson(String date, String start, String subject) {
        return new Lesson(LocalDate.parse(date), LocalTime.parse(start), LocalTime.parse(start).plusMinutes(90),
                subject, "лек", "", "101", "", "");
    }

    private final RuzClient ruz = mock(RuzClient.class);
    private final List<Lesson> week = List.of(
            lesson("2026-12-21", "10:00", "Пн"),
            lesson("2026-12-24", "12:00", "Чт-2"),
            lesson("2026-12-24", "10:00", "Чт-1"),
            lesson("2026-12-25", "10:00", "Пт"));

    private ScheduleService service() {
        return new ScheduleService(ruz, LATE_EVENING_UTC, "Europe/Moscow");
    }

    @Test
    void todayIsComputedInMoscowTimeNotUtc() {
        when(ruz.weekSchedule(any(), anyLong(), any())).thenReturn(week);

        List<Lesson> result = service().get(SubjectType.GROUP, 1, Range.TODAY, null);

        // по UTC ещё среда, по Москве уже четверг, значит ожидаем пары четверга
        assertEquals(List.of("Чт-1", "Чт-2"), result.stream().map(Lesson::subject).toList());
        verify(ruz).weekSchedule(eq(SubjectType.GROUP), eq(1L), eq(LocalDate.of(2026, 12, 24)));
    }

    @Test
    void tomorrowReturnsNextDayOnly() {
        when(ruz.weekSchedule(any(), anyLong(), any())).thenReturn(week);

        List<Lesson> result = service().get(SubjectType.TEACHER, 5, Range.TOMORROW, null);

        assertEquals(List.of("Пт"), result.stream().map(Lesson::subject).toList());
    }

    @Test
    void weekIsSortedAndCoversMondayToSunday() {
        when(ruz.weekSchedule(any(), anyLong(), any())).thenReturn(week);

        List<Lesson> result = service().get(SubjectType.GROUP, 1, Range.WEEK, LocalDate.of(2026, 12, 24));

        assertEquals(List.of("Пн", "Чт-1", "Чт-2", "Пт"), result.stream().map(Lesson::subject).toList());
    }

    @Test
    void dayRangeRequiresDate() {
        var e = assertThrows(ResponseStatusException.class,
                () -> service().get(SubjectType.GROUP, 1, Range.DAY, null));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void ruzOutageIsReportedAsBadGateway() {
        when(ruz.weekSchedule(any(), anyLong(), any())).thenThrow(new ResourceAccessException("timeout"));

        var e = assertThrows(ResponseStatusException.class,
                () -> service().get(SubjectType.GROUP, 1, Range.TODAY, null));
        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatusCode());
    }
}

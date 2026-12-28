package ru.spbstu.schedule.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.spbstu.schedule.common.model.SubjectType;

import java.util.List;

@Service
public class FavoriteService {

    public record Favorite(long id, String type, long externalId, String name, boolean primary) {
    }

    private final JdbcTemplate jdbc;
    private final int maxPerType;

    FavoriteService(JdbcTemplate jdbc, @Value("${app.max-favorites-per-type}") int maxPerType) {
        this.jdbc = jdbc;
        this.maxPerType = maxPerType;
    }

    /** Создаёт пользователя при первом обращении и возвращает его внутренний id. */
    @Transactional
    public long ensureUser(long telegramId) {
        return jdbc.queryForObject("""
                INSERT INTO users (telegram_id) VALUES (?)
                ON CONFLICT (telegram_id) DO UPDATE SET telegram_id = EXCLUDED.telegram_id
                RETURNING id
                """, Long.class, telegramId);
    }

    public List<Favorite> list(long telegramId, SubjectType type) {
        return jdbc.query("""
                SELECT f.id, s.type, s.external_id, s.name, f.is_primary
                FROM favorites f
                JOIN users u ON u.id = f.user_id
                JOIN subjects s ON s.id = f.subject_id
                WHERE u.telegram_id = ? AND s.type = ?
                ORDER BY f.is_primary DESC, f.created_at, f.id
                """,
                (rs, i) -> new Favorite(rs.getLong("id"), rs.getString("type"),
                        rs.getLong("external_id"), rs.getString("name"), rs.getBoolean("is_primary")),
                telegramId, type.name());
    }

    /** Первая закладка каждого типа автоматически становится основной. */
    @Transactional
    public Favorite add(long telegramId, SubjectType type, long externalId, String name) {
        long userId = ensureUser(telegramId);

        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM favorites WHERE user_id = ? AND subject_type = ?
                """, Integer.class, userId, type.name());
        if (count != null && count >= maxPerType) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Лимит избранного для типа " + type + ": " + maxPerType);
        }

        long subjectId = jdbc.queryForObject("""
                INSERT INTO subjects (type, external_id, name) VALUES (?, ?, ?)
                ON CONFLICT (type, external_id) DO UPDATE SET name = EXCLUDED.name
                RETURNING id
                """, Long.class, type.name(), externalId, name);

        boolean first = count == null || count == 0;
        int inserted = jdbc.update("""
                INSERT INTO favorites (user_id, subject_id, subject_type, is_primary)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (user_id, subject_id) DO NOTHING
                """, userId, subjectId, type.name(), first);
        if (inserted == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Уже в избранном");
        }
        return list(telegramId, type).stream()
                .filter(f -> f.externalId() == externalId)
                .findFirst().orElseThrow();
    }

    @Transactional
    public void remove(long telegramId, SubjectType type, long externalId) {
        // Сериализуем изменения избранного одного пользователя (add/setPrimary также блокируют users).
        jdbc.query("SELECT id FROM users WHERE telegram_id = ? FOR UPDATE",
                rs -> rs.next() ? rs.getLong(1) : null, telegramId);
        Boolean wasPrimary = jdbc.query("""
                DELETE FROM favorites f USING users u, subjects s
                WHERE f.user_id = u.id AND f.subject_id = s.id
                  AND u.telegram_id = ? AND s.type = ? AND s.external_id = ?
                RETURNING f.is_primary, f.user_id
                """, rs -> rs.next() ? rs.getBoolean(1) : null, telegramId, type.name(), externalId);
        if (wasPrimary == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Нет в избранном");
        }
        if (wasPrimary) {
            // основная удалена: назначаем основной самую раннюю из оставшихся
            jdbc.update("""
                    UPDATE favorites SET is_primary = TRUE
                    WHERE id = (
                        SELECT f.id FROM favorites f JOIN users u ON u.id = f.user_id
                        WHERE u.telegram_id = ? AND f.subject_type = ?
                        ORDER BY f.created_at, f.id LIMIT 1)
                    """, telegramId, type.name());
        }
    }

    @Transactional
    public void setPrimary(long telegramId, SubjectType type, long externalId) {
        long userId = ensureUser(telegramId);
        Long favoriteId = jdbc.query("""
                SELECT f.id FROM favorites f JOIN subjects s ON s.id = f.subject_id
                WHERE f.user_id = ? AND s.type = ? AND s.external_id = ?
                """, rs -> rs.next() ? rs.getLong(1) : null, userId, type.name(), externalId);
        if (favoriteId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Нет в избранном");
        }
        // сначала снимаем флаг: частичный уникальный индекс не допускает двух основных
        jdbc.update("UPDATE favorites SET is_primary = FALSE WHERE user_id = ? AND subject_type = ? AND is_primary",
                userId, type.name());
        jdbc.update("UPDATE favorites SET is_primary = TRUE WHERE id = ?", favoriteId);
    }
}

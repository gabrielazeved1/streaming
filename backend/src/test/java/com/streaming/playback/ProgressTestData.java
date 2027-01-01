package com.streaming.playback;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

// o user_id do progresso é chave estrangeira, então os tokens dos testes precisam apontar para contas criadas aqui
public final class ProgressTestData {

    private static final String EMAIL_DOMAIN = "@progresso.test";

    private final JdbcTemplate jdbc;

    public ProgressTestData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // só as contas desta classe, para não apagar as de outras classes que dividem o banco
    public void clear() {
        jdbc.update("delete from watch_progress");
        jdbc.update("delete from users where email like ?", "%" + EMAIL_DOMAIN);
    }

    public long user(String name, String role) {
        return jdbc.queryForObject("""
                insert into users (name, email, password_hash, role)
                values (?, ?, 'hash-de-teste', ?) returning id""", Long.class,
                name, email(name), role);
    }

    public String email(String name) {
        return name.toLowerCase(Locale.ROOT) + EMAIL_DOMAIN;
    }

    public void progress(long userId, long movieId, int positionSeconds, boolean completed, Instant updatedAt) {
        jdbc.update("""
                insert into watch_progress (user_id, movie_id, position_seconds, completed, updated_at)
                values (?, ?, ?, ?, ?)""", userId, movieId, positionSeconds, completed, Timestamp.from(updatedAt));
    }

    public Map<String, Object> progressRow(long userId, long movieId) {
        return jdbc.queryForMap("""
                select position_seconds, completed, updated_at from watch_progress
                where user_id = ? and movie_id = ?""", userId, movieId);
    }

    public int progressCount() {
        return jdbc.queryForObject("select count(*) from watch_progress", Integer.class);
    }
}

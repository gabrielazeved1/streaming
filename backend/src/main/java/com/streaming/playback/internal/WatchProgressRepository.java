package com.streaming.playback.internal;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface WatchProgressRepository extends JpaRepository<WatchProgress, WatchProgressId> {

    // uma instrução só: buscar e depois salvar faria dois inserts quando dois envios chegam juntos
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into watch_progress (user_id, movie_id, position_seconds, completed, updated_at)
            values (:userId, :movieId, :positionSeconds, :completed, :updatedAt)
            on conflict (user_id, movie_id) do update
            set position_seconds = excluded.position_seconds,
                completed = excluded.completed,
                updated_at = excluded.updated_at""")
    void upsert(@Param("userId") long userId, @Param("movieId") long movieId,
            @Param("positionSeconds") int positionSeconds, @Param("completed") boolean completed,
            @Param("updatedAt") Instant updatedAt);

    // o movie_id desempata gravações no mesmo instante, para a ordem da faixa ser estável
    @Query("""
            select p from WatchProgress p
            where p.userId = :userId and p.completed = false and p.positionSeconds > 0
            order by p.updatedAt desc, p.movieId desc""")
    List<WatchProgress> findInProgress(@Param("userId") long userId);
}

package com.streaming.catalog.internal;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

// as transições do ciclo de vida são updates condicionais: o banco decide a corrida entre dois envios (research r3)
interface MovieRepository extends JpaRepository<Movie, Long>, JpaSpecificationExecutor<Movie> {

    boolean existsByTitle(String title);

    @Query("select m.status from Movie m where m.id = :id")
    Optional<MovieStatus> findStatusById(long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Movie m set m.status = com.streaming.catalog.internal.MovieStatus.PROCESSING,
                m.originalPath = :originalPath, m.failureMessage = null, m.updatedAt = :now
            where m.id = :id and m.status in (com.streaming.catalog.internal.MovieStatus.DRAFT,
                com.streaming.catalog.internal.MovieStatus.FAILED)""")
    int startProcessing(long id, String originalPath, Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Movie m set m.status = com.streaming.catalog.internal.MovieStatus.READY, m.hlsPath = :hlsPath,
                m.durationSeconds = :durationSeconds, m.failureMessage = null, m.updatedAt = :now
            where m.id = :id and m.status = com.streaming.catalog.internal.MovieStatus.PROCESSING""")
    int markReady(long id, String hlsPath, int durationSeconds, Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Movie m set m.status = com.streaming.catalog.internal.MovieStatus.FAILED,
                m.failureMessage = :message, m.updatedAt = :now
            where m.id = :id and m.status = com.streaming.catalog.internal.MovieStatus.PROCESSING""")
    int markFailed(long id, String message, Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Movie m set m.status = com.streaming.catalog.internal.MovieStatus.FAILED,
                m.failureMessage = :message, m.updatedAt = :now
            where m.status = com.streaming.catalog.internal.MovieStatus.PROCESSING""")
    int failAllProcessing(String message, Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Movie m set m.coverPath = :coverPath, m.updatedAt = :now where m.id = :id")
    int updateCover(long id, String coverPath, Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from Movie m
            where m.id = :id and m.status <> com.streaming.catalog.internal.MovieStatus.PROCESSING""")
    int deleteUnlessProcessing(long id);

    // trava a linha para dois envios de capa não deixarem um arquivo órfão
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Movie m where m.id = :id")
    Optional<Movie> findForUpdate(long id);
}

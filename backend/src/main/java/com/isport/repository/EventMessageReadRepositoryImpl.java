package com.isport.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.time.LocalDateTime;

import javax.sql.DataSource;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

public class EventMessageReadRepositoryImpl implements EventMessageReadRepositoryCustom {

    private static final String POSTGRESQL_UPSERT = """
        insert into event_message_reads
            (event_id, user_id, last_read_at, last_read_message_id)
        values
            (:eventId, :userId, CAST(:lastReadAt AS timestamp), :lastReadMessageId)
        on conflict (event_id, user_id) do update set
            last_read_at = case
                when excluded.last_read_at > event_message_reads.last_read_at
                    or (excluded.last_read_at = event_message_reads.last_read_at
                        and (event_message_reads.last_read_message_id is null
                             or excluded.last_read_message_id
                                > event_message_reads.last_read_message_id))
                then excluded.last_read_at
                else event_message_reads.last_read_at
            end,
            last_read_message_id = case
                when excluded.last_read_at > event_message_reads.last_read_at
                    or (excluded.last_read_at = event_message_reads.last_read_at
                        and (event_message_reads.last_read_message_id is null
                             or excluded.last_read_message_id
                                > event_message_reads.last_read_message_id))
                then excluded.last_read_message_id
                else event_message_reads.last_read_message_id
            end
        """;

    private static final String H2_MERGE = """
        merge into event_message_reads
            (event_id, user_id, last_read_at, last_read_message_id)
        key(event_id, user_id)
        select
            :eventId,
            :userId,
            CAST(:lastReadAt AS timestamp),
            :lastReadMessageId
        where not exists (
            select 1
            from event_message_reads r
            where r.event_id = :eventId
              and r.user_id = :userId
              and (
                  r.last_read_at > CAST(:lastReadAt AS timestamp)
                  or (
                      r.last_read_at = CAST(:lastReadAt AS timestamp)
                      and r.last_read_message_id is not null
                      and r.last_read_message_id >= :lastReadMessageId
                  )
              )
        )
        """;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final String databaseProductName;
    private final TransactionTemplate h2TransactionTemplate;

    public EventMessageReadRepositoryImpl(DataSource dataSource,
                                          PlatformTransactionManager transactionManager) {
        this.dataSource = dataSource;
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
        this.h2TransactionTemplate = new TransactionTemplate(transactionManager);
        this.h2TransactionTemplate.setPropagationBehavior(
            TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try (Connection connection = dataSource.getConnection()) {
            this.databaseProductName = connection.getMetaData().getDatabaseProductName();
        } catch (SQLException e) {
            throw new IllegalStateException("Impossible de déterminer le type de base de données", e);
        }
    }

    @Override
    public int markRead(Long eventId, Long userId,
                        LocalDateTime lastReadAt, Long lastReadMessageId) {
        String sql;
        if ("PostgreSQL".equalsIgnoreCase(databaseProductName)) {
            sql = POSTGRESQL_UPSERT;
        } else if ("H2".equalsIgnoreCase(databaseProductName)) {
            sql = H2_MERGE;
        } else {
            throw new IllegalStateException(
                "Base de données non prise en charge : " + databaseProductName);
        }

        MapSqlParameterSource parameters = new MapSqlParameterSource()
            .addValue("eventId", eventId)
            .addValue("userId", userId)
            .addValue("lastReadAt", lastReadAt)
            .addValue("lastReadMessageId", lastReadMessageId);
        if ("H2".equalsIgnoreCase(databaseProductName)) {
            return executeH2WithSavepointAndRetry(sql, parameters);
        }
        return jdbcTemplate.update(sql, parameters);
    }

    private int executeH2WithSavepointAndRetry(
            String sql, MapSqlParameterSource parameters) {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        Savepoint savepoint;
        try {
            savepoint = connection.setSavepoint();
        } catch (SQLException e) {
            DataSourceUtils.releaseConnection(connection, dataSource);
            throw new IllegalStateException("Impossible de créer le savepoint H2", e);
        }

        try {
            return jdbcTemplate.update(sql, parameters);
        } catch (DataAccessException failure) {
            try {
                connection.rollback(savepoint);
            } catch (SQLException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            return executeH2Retry(sql, parameters, failure);
        } finally {
            try {
                connection.releaseSavepoint(savepoint);
            } catch (SQLException e) {
                throw new IllegalStateException("Impossible de libérer le savepoint H2", e);
            } finally {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        }
    }

    private int executeH2Retry(String sql, MapSqlParameterSource parameters,
                               DataAccessException initialFailure) {
        DataAccessException lastFailure = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                Integer result = h2TransactionTemplate.execute(
                    status -> jdbcTemplate.update(sql, parameters));
                return result == null ? 0 : result;
            } catch (DataAccessException e) {
                lastFailure = e;
            }
        }
        if (lastFailure != null) {
            lastFailure.addSuppressed(initialFailure);
            throw lastFailure;
        }
        throw initialFailure;
    }
}

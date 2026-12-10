/*
 * Copyright 2023-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.ai.agent.checkpoint.jdbc;

import javax.sql.DataSource;

import org.jspecify.annotations.Nullable;

import org.springframework.ai.agent.ResumeState;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.ai.agent.checkpoint.JsonResumeStateSerializer;
import org.springframework.ai.agent.checkpoint.ResumeStateSerializer;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.Assert;

/**
 * JDBC {@link CheckpointStore} keeping the latest {@link ResumeState} snapshot of each
 * run in the {@code AI_AGENT_CHECKPOINT} table, so that a run resumes after a restart or
 * on another instance of the application.
 *
 * <p>
 * The table is not created by the store: use the {@code schema-postgresql.sql} or
 * {@code schema-h2.sql} script of this package, or a migration of your own. A row is
 * keyed by the session and run identifiers, and records when it was last updated, so that
 * the snapshots of runs that never complete can be cleaned up.
 *
 * <p>
 * Snapshots are serialized as JSON, unless a {@link ResumeStateSerializer} is given, for
 * example one that encrypts them. Concurrent saves for the same run are not supported,
 * like with the other stores: a run executes on one thread at a time.
 *
 * @author Rene Gielen
 */
public final class JdbcCheckpointStore implements CheckpointStore {

	private static final String UPDATE = """
			UPDATE AI_AGENT_CHECKPOINT SET snapshot = ?, updated_at = CURRENT_TIMESTAMP
			WHERE session_id = ? AND run_id = ?""";

	private static final String INSERT = """
			INSERT INTO AI_AGENT_CHECKPOINT (session_id, run_id, snapshot, updated_at)
			VALUES (?, ?, ?, CURRENT_TIMESTAMP)""";

	private static final String SELECT = """
			SELECT snapshot FROM AI_AGENT_CHECKPOINT WHERE session_id = ? AND run_id = ?""";

	private static final String DELETE = """
			DELETE FROM AI_AGENT_CHECKPOINT WHERE session_id = ? AND run_id = ?""";

	private final JdbcClient jdbcClient;

	private final ResumeStateSerializer serializer;

	private JdbcCheckpointStore(JdbcClient jdbcClient, ResumeStateSerializer serializer) {
		this.jdbcClient = jdbcClient;
		this.serializer = serializer;
	}

	@Override
	public void save(RunIdentification runId, ResumeState snapshot) {
		byte[] serialized = this.serializer.serialize(runId, snapshot);
		if (update(runId, serialized) == 0) {
			try {
				this.jdbcClient.sql(INSERT).params(runId.sessionId(), runId.runId(), serialized).update();
			}
			catch (DuplicateKeyException ex) {
				// Inserted in the meantime, for example by a retried save
				update(runId, serialized);
			}
		}
	}

	private int update(RunIdentification runId, byte[] serialized) {
		return this.jdbcClient.sql(UPDATE).params(serialized, runId.sessionId(), runId.runId()).update();
	}

	@Override
	public @Nullable ResumeState getLatestSnapshot(RunIdentification runId) {
		return this.jdbcClient.sql(SELECT)
			.params(runId.sessionId(), runId.runId())
			.query(byte[].class)
			.optional()
			.map(serialized -> this.serializer.deserialize(runId, serialized))
			.orElse(null);
	}

	@Override
	public void delete(RunIdentification runId) {
		this.jdbcClient.sql(DELETE).params(runId.sessionId(), runId.runId()).update();
	}

	/**
	 * Create a builder of a {@link JdbcCheckpointStore}.
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Builder of a {@link JdbcCheckpointStore}.
	 */
	public static final class Builder {

		private @Nullable JdbcClient jdbcClient;

		private ResumeStateSerializer serializer = new JsonResumeStateSerializer();

		private Builder() {
		}

		/**
		 * Use the given data source.
		 */
		public Builder dataSource(DataSource dataSource) {
			Assert.notNull(dataSource, "dataSource must not be null");
			this.jdbcClient = JdbcClient.create(dataSource);
			return this;
		}

		/**
		 * Use the given client, for example one shared with the rest of the application.
		 */
		public Builder jdbcClient(JdbcClient jdbcClient) {
			Assert.notNull(jdbcClient, "jdbcClient must not be null");
			this.jdbcClient = jdbcClient;
			return this;
		}

		/**
		 * Serialize the snapshots with the given serializer instead of plain JSON.
		 */
		public Builder serializer(ResumeStateSerializer serializer) {
			Assert.notNull(serializer, "serializer must not be null");
			this.serializer = serializer;
			return this;
		}

		/**
		 * Build the store.
		 * @throws IllegalArgumentException if no data source nor client was given
		 */
		public JdbcCheckpointStore build() {
			Assert.notNull(this.jdbcClient, "a dataSource or a jdbcClient is required");
			return new JdbcCheckpointStore(this.jdbcClient, this.serializer);
		}

	}

}

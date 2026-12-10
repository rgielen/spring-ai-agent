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

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

/**
 * {@link JdbcCheckpointStore} tests on an embedded H2 database.
 *
 * @author Rene Gielen
 */
class H2JdbcCheckpointStoreTests extends AbstractJdbcCheckpointStoreTests {

	private static EmbeddedDatabase database;

	@BeforeAll
	static void createDatabase() {
		database = new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2)
			.generateUniqueName(true)
			.addScript("org/springframework/ai/agent/checkpoint/jdbc/schema-h2.sql")
			.build();
	}

	@AfterAll
	static void shutdownDatabase() {
		database.shutdown();
	}

	@Override
	protected DataSource dataSource() {
		return database;
	}

}

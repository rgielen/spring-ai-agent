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

import org.junit.jupiter.api.BeforeAll;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * {@link JdbcCheckpointStore} tests on PostgreSQL, skipped without Docker.
 *
 * @author Rene Gielen
 */
@Testcontainers(disabledWithoutDocker = true)
class PostgresJdbcCheckpointStoreTests extends AbstractJdbcCheckpointStoreTests {

	@Container
	static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

	private static DataSource dataSource;

	@BeforeAll
	static void createSchema() {
		dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
		new ResourceDatabasePopulator(
				new ClassPathResource("org/springframework/ai/agent/checkpoint/jdbc/schema-postgresql.sql"))
			.execute(dataSource);
	}

	@Override
	protected DataSource dataSource() {
		return dataSource;
	}

}

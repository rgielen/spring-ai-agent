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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

import org.springframework.ai.agent.Agent;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.ResumeState;
import org.springframework.ai.agent.RunException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.CheckpointFeature;
import org.springframework.ai.agent.checkpoint.JsonResumeStateSerializer;
import org.springframework.ai.agent.checkpoint.ResumeStateSerializer;
import org.springframework.ai.agent.graph.ModelGraphAgent;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.agent.test.ScriptedChatModel;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Tests of {@link JdbcCheckpointStore}, run against each supported database.
 *
 * @author Rene Gielen
 */
abstract class AbstractJdbcCheckpointStoreTests {

	/**
	 * A data source on a database where the schema script of this module was run.
	 */
	protected abstract DataSource dataSource();

	private JdbcCheckpointStore store() {
		return JdbcCheckpointStore.builder().dataSource(dataSource()).build();
	}

	@Test
	void returnsTheLatestSnapshot() {
		JdbcCheckpointStore checkpointStore = store();
		RunIdentification runId = RunIdentification.random();

		checkpointStore.save(runId, snapshot("first"));
		checkpointStore.save(runId, snapshot("second"));

		assertThat(checkpointStore.getLatestSnapshot(runId)).extracting(ResumeState::getName).isEqualTo("second");
		assertThat(rows(runId)).isEqualTo(1);
	}

	@Test
	void returnsNullForARunWithoutSnapshot() {
		assertThat(store().getLatestSnapshot(RunIdentification.random())).isNull();
	}

	@Test
	void runsOfDifferentSessionsDoNotShareARow() {
		JdbcCheckpointStore checkpointStore = store();
		String runId = RunIdentification.random().runId();

		checkpointStore.save(new RunIdentification("session-a", runId), snapshot("a"));

		assertThat(checkpointStore.getLatestSnapshot(new RunIdentification("session-b", runId))).isNull();
	}

	@Test
	void deletesTheSnapshotOfARun() {
		JdbcCheckpointStore checkpointStore = store();
		RunIdentification runId = RunIdentification.random();
		RunIdentification otherRunId = RunIdentification.random();
		checkpointStore.save(runId, snapshot("first"));
		checkpointStore.save(otherRunId, snapshot("other"));

		checkpointStore.delete(runId);
		checkpointStore.delete(RunIdentification.random());

		assertThat(checkpointStore.getLatestSnapshot(runId)).isNull();
		assertThat(checkpointStore.getLatestSnapshot(otherRunId)).extracting(ResumeState::getName).isEqualTo("other");
		assertThat(rows(runId)).isZero();
	}

	@Test
	void usesTheGivenSerializer() {
		ResumeStateSerializer prefixing = new PrefixingSerializer();
		RunIdentification runId = RunIdentification.random();

		JdbcCheckpointStore.builder()
			.dataSource(dataSource())
			.serializer(prefixing)
			.build()
			.save(runId, snapshot("step"));

		assertThat(new String(storedBytes(runId), StandardCharsets.UTF_8)).startsWith(runId.runId() + ":");
		assertThat(JdbcCheckpointStore.builder()
			.dataSource(dataSource())
			.serializer(prefixing)
			.build()
			.getLatestSnapshot(runId)).extracting(ResumeState::getName).isEqualTo("step");
	}

	@Test
	void resumesARunWithAStoreBuiltAgainAfterACrash() {
		AtomicBoolean fail = new AtomicBoolean(true);
		Node<AssistantMessage, String> mayFail = AgentNodes.builder("mayFail")
			.inputType(AssistantMessage.class)
			.outputType(String.class)
			.action(reply -> {
				if (fail.get()) {
					throw new IllegalStateException("simulated failure");
				}
				return reply.getText();
			})
			.build();
		Graph<String, String> graph = Graph.sequence()
			.inputType(String.class)
			.then(AgentNodes.callModel("llm"))
			.then(mayFail)
			.build();
		ScriptedChatModel chatModel = new ScriptedChatModel().reply("Sunny in Paris");
		// A new store and a new agent after the crash, as on another instance
		Supplier<Agent<String, String>> agents = () -> ModelGraphAgent.builder(graph, chatModel)
			.enable(new CheckpointFeature(store()))
			.build();
		RunException e = assertThatExceptionOfType(RunException.class)
			.isThrownBy(() -> agents.get().result("Weather in Paris?"))
			.actual();
		assertThat(rows(e.getRunId())).isEqualTo(1);

		fail.set(false);

		assertThat(agents.get().result("Weather in Paris?", e.getRunId()).output()).isEqualTo("Sunny in Paris");
		// The model was called once, before the crash
		assertThat(chatModel.getPrompts()).hasSize(1);
		assertThat(rows(e.getRunId())).isZero();
	}

	@Test
	void resumesAnInterruptedRunWithAStoreBuiltAgain() {
		Graph<String, Boolean> graph = Graph.sequence()
			.inputType(String.class)
			.then(AgentNodes.callModel("draft"))
			.transform(AssistantMessage::getText)
			.then(AgentNodes.interrupt("approve", String.class, Boolean.class,
					draft -> "Publish '%s'?".formatted(draft)))
			.build();
		ScriptedChatModel chatModel = new ScriptedChatModel().reply("Petals wake");
		Supplier<Agent<String, Boolean>> agents = () -> ModelGraphAgent.builder(graph, chatModel)
			.enable(new CheckpointFeature(store()))
			.build();
		InteractionRequiredException e = assertThatExceptionOfType(InteractionRequiredException.class)
			.isThrownBy(() -> agents.get().result("Write a poem").output())
			.actual();
		assertThat(e.getPayload()).isEqualTo("Publish 'Petals wake'?");

		assertThat(agents.get().resumeResult(e.getRunId(), true).output()).isTrue();
		assertThat(chatModel.getPrompts()).hasSize(1);
	}

	private long rows(RunIdentification runId) {
		return JdbcClient.create(dataSource())
			.sql("SELECT COUNT(*) FROM AI_AGENT_CHECKPOINT WHERE session_id = ? AND run_id = ?")
			.params(runId.sessionId(), runId.runId())
			.query(Long.class)
			.single();
	}

	private byte[] storedBytes(RunIdentification runId) {
		return JdbcClient.create(dataSource())
			.sql("SELECT snapshot FROM AI_AGENT_CHECKPOINT WHERE session_id = ? AND run_id = ?")
			.params(runId.sessionId(), runId.runId())
			.query(byte[].class)
			.single();
	}

	private static ResumeState snapshot(String name) {
		return ResumeState.forLeaf(name, List.of(), Map.of(), null);
	}

	/**
	 * Stands for an encrypting serializer bound to the run: the stored bytes start with
	 * the run id.
	 */
	private static final class PrefixingSerializer implements ResumeStateSerializer {

		private final JsonResumeStateSerializer json = new JsonResumeStateSerializer();

		@Override
		public byte[] serialize(RunIdentification runId, ResumeState snapshot) {
			String json = new String(this.json.serialize(runId, snapshot), StandardCharsets.UTF_8);
			return (runId.runId() + ":" + json).getBytes(StandardCharsets.UTF_8);
		}

		@Override
		public ResumeState deserialize(RunIdentification runId, byte[] serialized) {
			String text = new String(serialized, StandardCharsets.UTF_8);
			assertThat(text).startsWith(runId.runId() + ":");
			return this.json.deserialize(runId,
					text.substring(runId.runId().length() + 1).getBytes(StandardCharsets.UTF_8));
		}

	}

}

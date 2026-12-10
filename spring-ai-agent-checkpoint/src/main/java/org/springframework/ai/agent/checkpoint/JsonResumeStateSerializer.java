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

package org.springframework.ai.agent.checkpoint;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.agent.ResumeState;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.util.Assert;

/**
 * {@link ResumeStateSerializer} writing the snapshot as JSON, the default of the
 * {@link CheckpointStore} implementations.
 *
 * @author Rene Gielen
 */
public final class JsonResumeStateSerializer implements ResumeStateSerializer {

	private final JsonMapper jsonMapper;

	/**
	 * Create a serializer with a default {@link JsonMapper}.
	 */
	public JsonResumeStateSerializer() {
		this(JsonMapper.builder().build());
	}

	/**
	 * Create a serializer with the given {@link JsonMapper}.
	 */
	public JsonResumeStateSerializer(JsonMapper jsonMapper) {
		Assert.notNull(jsonMapper, "jsonMapper must not be null");
		this.jsonMapper = jsonMapper;
	}

	@Override
	public byte[] serialize(RunIdentification runId, ResumeState snapshot) {
		return this.jsonMapper.writerFor(ResumeState.class).writeValueAsBytes(snapshot);
	}

	@Override
	public ResumeState deserialize(RunIdentification runId, byte[] serialized) {
		return this.jsonMapper.readValue(serialized, ResumeState.class);
	}

}

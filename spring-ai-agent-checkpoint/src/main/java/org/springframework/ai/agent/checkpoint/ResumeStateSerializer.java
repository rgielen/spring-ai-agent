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

import org.springframework.ai.agent.ResumeState;
import org.springframework.ai.agent.RunIdentification;

/**
 * Turn the {@link ResumeState} snapshot of a run into the bytes a durable
 * {@link CheckpointStore} keeps, and back.
 *
 * <p>
 * A snapshot holds the conversation of the run, so a store that keeps it outside the
 * process can be given a serializer that encrypts or compresses it, typically by
 * decorating a {@link JsonResumeStateSerializer}. The run identification is passed to
 * both methods, for example to bind an encrypted snapshot to its run.
 *
 * @author Rene Gielen
 * @see JsonResumeStateSerializer
 */
public interface ResumeStateSerializer {

	/**
	 * Serialize the snapshot of the given run.
	 */
	byte[] serialize(RunIdentification runId, ResumeState snapshot);

	/**
	 * Deserialize a snapshot of the given run, as returned by
	 * {@link #serialize(RunIdentification, ResumeState)}.
	 */
	ResumeState deserialize(RunIdentification runId, byte[] serialized);

}

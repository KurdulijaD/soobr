package com.soobr.lvimport.importing.job;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
@RequiredArgsConstructor
public class ImportJobRepository {

	private static final Duration TIME_TO_LIVE = Duration.ofHours(24);
	private static final Duration CLAIM_TIME_TO_LIVE = Duration.ofMinutes(5);
	private final StringRedisTemplate redis;
	private final JsonMapper json;

	public ImportJob save(ImportJob job) {
		redis.opsForValue().set(key(job.id()), json.writeValueAsString(job), TIME_TO_LIVE);
		return job;
	}

	public Optional<ImportJob> findById(UUID id) {
		return Optional.ofNullable(redis.opsForValue().get(key(id)))
			.map(value -> json.readValue(value, ImportJob.class));
	}

	public boolean claim(UUID id) {
		return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(claimKey(id), "", CLAIM_TIME_TO_LIVE));
	}

	public void release(UUID id) {
		redis.delete(claimKey(id));
	}

	private static String key(UUID id) {
		return "import-job:" + id;
	}

	private static String claimKey(UUID id) {
		return key(id) + ":commit";
	}

}

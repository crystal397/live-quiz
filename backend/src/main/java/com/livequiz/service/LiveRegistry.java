package com.livequiz.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * 메모리에만 두는 "지금 이 순간" 정보.
 *
 * <p>참가자 휴대폰은 1초마다 상태를 물어본다(폴링). 단계가 바뀔 때만 버전 번호가 올라가고,
 * 휴대폰이 가진 버전과 같으면 서버는 DB 를 읽지 않고 204 만 돌려준다.
 */
@Component
public class LiveRegistry {

    /** 서버를 재시작해도 휴대폰이 가진 옛 버전과 겹치지 않도록 시작 시각에서 출발한다. */
    private final long base = System.currentTimeMillis();
    private final Map<Long, AtomicLong> versions = new ConcurrentHashMap<>();
    private final Map<String, Long> codeToId = new ConcurrentHashMap<>();
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    public long version(long gameId) {
        return versions.computeIfAbsent(gameId, k -> new AtomicLong(base)).get();
    }

    public void bump(long gameId) {
        versions.computeIfAbsent(gameId, k -> new AtomicLong(base)).incrementAndGet();
    }

    /** 한 게임의 상태 변경(단계 이동, 답 제출)은 한 번에 하나씩 처리한다. */
    public Object lock(long gameId) {
        return locks.computeIfAbsent(gameId, k -> new Object());
    }

    public Optional<Long> cachedGameId(String code) {
        return Optional.ofNullable(codeToId.get(code));
    }

    public void cacheGameId(String code, long gameId) {
        codeToId.put(code, gameId);
    }

    public void forget(String code, long gameId) {
        codeToId.remove(code);
        versions.remove(gameId);
        locks.remove(gameId);
    }
}

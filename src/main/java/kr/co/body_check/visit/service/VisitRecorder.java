package kr.co.body_check.visit.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import kr.co.body_check.global.web.RaterKey;
import kr.co.body_check.visit.domain.DailyVisit;
import kr.co.body_check.visit.repository.DailyVisitRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * 일별 방문자를 기록한다. 같은 브라우저는 하루에 한 번만 DB 에 남긴다.
 *
 * 요청마다 DB 를 확인하면 느려지므로, 오늘 이미 기록한 식별값은 메모리에 기억해 두고 건너뛴다.
 * 서버를 다시 켜면 이 기억은 사라지지만, DB 의 유니크 제약이 있어서 같은 줄이 두 번 들어가지는 않는다.
 */
@Component
public class VisitRecorder {

	private static final Logger log = LoggerFactory.getLogger(VisitRecorder.class);
	private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
	/** 메모리에 기억해 둘 식별값의 최대 수. 넘으면 비우고 다시 쌓는다 (DB 확인으로 대신한다). */
	private static final int MAX_REMEMBERED = 100_000;

	private final DailyVisitRepository dailyVisitRepository;

	private final Set<String> seenToday = ConcurrentHashMap.newKeySet();
	private volatile LocalDate seenDate;

	public VisitRecorder(DailyVisitRepository dailyVisitRepository) {
		this.dailyVisitRepository = dailyVisitRepository;
	}

	/**
	 * 방문을 기록한다. 식별값이 없거나 형식이 틀리면 세지 않는다.
	 * 기록에 실패해도 예외를 밖으로 내보내지 않는다 (통계 때문에 사용자의 요청이 실패하면 안 된다).
	 */
	public void record(String rawVisitorKey) {
		RaterKey.parse(rawVisitorKey).ifPresent(this::recordOncePerDay);
	}

	private void recordOncePerDay(String visitorKey) {
		LocalDate today = LocalDate.now(KOREA);
		resetIfDateChanged(today);
		if (!seenToday.add(visitorKey)) {
			return;
		}
		try {
			if (!dailyVisitRepository.existsByVisitDateAndVisitorKey(today, visitorKey)) {
				dailyVisitRepository.saveAndFlush(DailyVisit.of(today, visitorKey));
			}
		}
		catch (DataIntegrityViolationException e) {
			// 같은 브라우저의 요청 두 개가 동시에 들어와 다른 쪽이 먼저 기록했다. 이미 기록됐으니 할 일이 없다.
		}
		catch (RuntimeException e) {
			// 기록하지 못했으니 다음 요청에서 다시 시도하도록 기억에서 뺀다.
			seenToday.remove(visitorKey);
			log.warn("failed to record visit", e);
		}
	}

	private void resetIfDateChanged(LocalDate today) {
		if (!today.equals(seenDate) || seenToday.size() > MAX_REMEMBERED) {
			synchronized (this) {
				if (!today.equals(seenDate) || seenToday.size() > MAX_REMEMBERED) {
					seenToday.clear();
					seenDate = today;
				}
			}
		}
	}

	/** 메모리의 기억을 지운다. 테스트에서 DB 를 비운 뒤 맞춰 줄 때 쓴다. */
	public void clearCache() {
		seenToday.clear();
	}
}

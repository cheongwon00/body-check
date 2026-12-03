package kr.co.body_check.ranking.controller;

import java.util.List;
import kr.co.body_check.ranking.dto.RankingCardRequest;
import kr.co.body_check.ranking.dto.RankingCardResponse;
import kr.co.body_check.ranking.dto.RankingResponse;
import kr.co.body_check.ranking.service.RankingService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rankings")
public class RankingController {

	private final RankingService rankingService;

	public RankingController(RankingService rankingService) {
		this.rankingService = rankingService;
	}

	/**
	 * 랭킹 TOP 20. 요청할 때마다 최신 순위를 계산해 돌려준다.
	 * 화면은 일정 간격(예: 20초)으로 다시 불러와 "실시간"처럼 보여 준다.
	 */
	@GetMapping
	public List<RankingResponse> getTop() {
		return rankingService.getTop();
	}

	/**
	 * 닉네임으로 순위 상세 조회. 예: GET /api/rankings/nickname/쇠질중독
	 * 응답 모양은 TOP 20 의 한 줄과 같다. 랭킹 대상이 아니면 rank 가 null 이다.
	 */
	@GetMapping("/nickname/{nickname}")
	public RankingResponse getByNickname(@PathVariable("nickname") String nickname) {
		return rankingService.getByNickname(nickname);
	}

	/**
	 * 랭킹 카드에 넣을 값 조회. JSON 본문으로 nickname, password 를 받아 본인인지 확인한다.
	 *
	 * 조회인데 POST 인 이유: 비밀번호를 주소에 실으면 서버 로그와 브라우저 기록에 남는다.
	 */
	@PostMapping(value = "/card", consumes = MediaType.APPLICATION_JSON_VALUE)
	public RankingCardResponse getCard(@RequestBody RankingCardRequest request) {
		return rankingService.getCard(request.nickname(), request.password());
	}
}

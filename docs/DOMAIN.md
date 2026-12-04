# 몸생몸사 도메인 설계서

2026-12-02 기준

## 개요

몸생몸사는 얼굴을 뺀 몸 사진을 올리면 다른 사용자가 1~5점으로 평가하고, 평균 점수로 랭킹을 매기는 서비스다. 도메인은 사진(image), 평가(rating), 문의(inquiry), 운영자(admin) 네 개다.

설계 원칙은 세 가지다.

- **로그인 없음**: 일반 사용자 계정이 없다. 사진을 올릴 때 닉네임과 비밀번호만 받고, 이 둘이 사진에 붙는다. 사진 한 장이 곧 참여자 한 명이다.
- **평가자는 기기로 구분**: 회원 번호 대신 브라우저가 만든 식별값(`rater_key`)으로 같은 사람의 중복 평가를 막는다.
- **원본과 집계를 나눠 저장**: 평가 한 건마다 rating에 남기고(원본), 사진에는 합계·개수·평균을 따로 저장한다(집계). 원본은 정확성과 조작 대응에, 집계는 랭킹 조회 속도에 쓴다.

기술 기준은 Java 21, Spring Boot 4.2, Spring Data JPA, Spring Security, MySQL이다. 기본 패키지는 `kr.co.body_check`.

## 도메인 구성

도메인마다 패키지 하나를 두고, 그 안을 `domain`(엔티티), `repository`, 이후 `service`, `controller`, `dto`로 나눈다. 랭킹은 테이블이 없고 image를 읽어 만든다.

| 패키지 | 책임 | 주요 기능 | 테이블 |
| --- | --- | --- | --- |
| `image` | 사진 등록과 조회 | 업로드, 삭제, 닉네임 조회, 랜덤 조회, 최신순 목록 | image |
| `rating` | 평가 기록과 집계 반영 | 점수 입력, 넘기기, 평균 갱신 | rating |
| `ranking` | 순위 계산 | TOP 20, 닉네임 상세 조회, 랭킹 카드 | 없음 (image를 읽음) |
| `inquiry` | 문의 접수 | 문의 남기기 | inquiry |
| `admin` | 운영자 인증과 처리 | 로그인, 이미지 승인·삭제, 문의 처리 상태 변경 | admin |
| `visit` | 방문 기록 | 일별 방문자 기록 | daily_visit |
| `global` | 공통 | 보안 설정, 예외 처리, 오류 응답, 등록 일시 자동 입력 | 없음 |

## ERD와 관계

```mermaid
erDiagram
  IMAGE ||--o{ RATING : "image_id"
  ADMIN |o--o{ IMAGE : "reviewed_by"
  ADMIN |o--o{ INQUIRY : "processed_by"
  IMAGE {
    bigint id PK
    varchar nickname UK
    varchar password
    varchar image_url
    varchar status
    int rating_sum
    int rating_count
    decimal avg_score
    datetime created_at
    datetime reviewed_at
    bigint reviewed_by FK
  }
  RATING {
    bigint id PK
    bigint image_id FK
    varchar rater_key
    tinyint score
    datetime created_at
  }
  INQUIRY {
    bigint id PK
    text content
    varchar status
    datetime created_at
    datetime processed_at
    bigint processed_by FK
  }
  ADMIN {
    bigint id PK
    varchar login_id UK
    varchar password
    datetime created_at
  }
```

실제 외래키 관계는 세 개다. image 1 : N rating이 핵심이고, `reviewed_by`와 `processed_by`는 운영자가 한 명이면 빼도 된다. `rater_key`는 다른 테이블을 가리키지 않는 값이라 평가자 테이블은 없다. rating은 image만 참조하는 단방향(`@ManyToOne`)으로 두어, 사진을 읽을 때 평가 목록을 함께 불러오지 않게 한다.

## 엔티티 상세

### image (사진)

로그인이 없어서 닉네임과 비밀번호가 사진에 붙는다. 사진 한 장이 곧 참여자 한 명이다.

| 칼럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | bigint | PK, 자동 증가 | 사진 번호 |
| nickname | varchar(20) | not null, unique | 닉네임 조회와 삭제의 기준 |
| password | varchar(100) | not null | BCrypt 암호화 값만 저장 |
| image_url | varchar(500) | not null | 저장소의 사진 주소 |
| status | varchar(20) | not null, 기본 PENDING | PENDING, APPROVED, DELETED |
| rating_sum | int | not null, 기본 0 | 받은 점수의 합계. 평균을 오차 없이 갱신하는 데 쓴다 |
| rating_count | int | not null, 기본 0 | 받은 평가 수 |
| avg_score | decimal(3,2) | not null, 기본 0 | 평균 점수. 랭킹 정렬과 인덱스에 쓴다 |
| created_at | datetime | not null | 업로드 일시 |
| reviewed_at | datetime | null 허용 | 운영자가 처리한 일시. 문의 대응과 처리 시간 측정 |
| reviewed_by | bigint | FK → admin.id, null 허용 | 처리한 운영자 |

### rating (평가)

평가 한 건의 원본 기록이다. 중복 평가 방지, 조작 평가 되돌리기, 집계 값 복구, 통계에 쓴다.

| 칼럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | bigint | PK, 자동 증가 | 평가 번호 |
| image_id | bigint | FK → image.id, not null | 평가 대상 사진 |
| rater_key | varchar(36) | not null | 브라우저가 만든 평가자 식별값(UUID). 중복 평가 방지, 평가한 사진 제외 |
| score | tinyint | not null, 1~5 | 점수 |
| created_at | datetime | not null | 평가 일시. 통계와 조작 탐지 |

### inquiry (문의)

| 칼럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | bigint | PK, 자동 증가 | 문의 번호 |
| content | text | not null | 문의 내용 |
| status | varchar(20) | not null, 기본 PENDING | PENDING, DONE |
| created_at | datetime | not null | 등록 일시 |
| processed_at | datetime | null 허용 | 처리 완료 일시 |
| processed_by | bigint | FK → admin.id, null 허용 | 처리한 운영자 |

### admin (운영자)

가입 기능은 없다. 서버가 켜질 때 `.env`의 `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD`로 첫 계정을 만든다.

| 칼럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | bigint | PK, 자동 증가 | 운영자 번호 |
| login_id | varchar(50) | not null, unique | 로그인 아이디 |
| password | varchar(100) | not null | BCrypt 암호화 값만 저장 |
| failed_login_count | int | not null, 기본 0 | 연속으로 틀린 로그인 횟수 |
| locked_until | datetime | null 허용 | 이 시각까지 로그인 잠금 |
| created_at | datetime | not null | 등록 일시 |

### daily_visit (일별 방문 기록)

한 브라우저가 그날 처음 들어왔을 때 한 줄만 남긴다. 다른 테이블과 관계가 없어 ERD 그림에는 넣지 않았다.

| 칼럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | bigint | PK, 자동 증가 | 번호 |
| visit_date | date | not null | 방문한 날 (한국 시간) |
| visitor_key | varchar(36) | not null | 브라우저 식별값 (`X-Rater-Key`와 같은 값) |
| created_at | datetime | not null | 그날 처음 들어온 시각 |

## 상태 값과 전이

```mermaid
stateDiagram-v2
  direction LR
  state "image.status" as img {
    [*] --> PENDING
    PENDING --> APPROVED : 운영자 승인
    APPROVED --> PENDING : 승인 취소
    PENDING --> DELETED : 운영자 삭제 / 본인 삭제
    APPROVED --> DELETED : 운영자 삭제 / 본인 삭제
  }
  state "inquiry.status" as inq {
    [*] --> I_PENDING
    I_PENDING --> DONE : 처리 완료
    DONE --> I_PENDING : 되돌리기
    I_PENDING : PENDING
  }
```

사진은 PENDING으로 들어와 운영자가 승인하면 APPROVED, 운영자나 본인이 삭제하면 DELETED가 된다. 승인은 취소해서 PENDING으로 되돌릴 수 있지만, DELETED는 사진 파일까지 지우므로 되돌릴 수 없다. 운영자가 처리하면 `reviewed_at`, `reviewed_by`가 채워지고, 문의는 DONE이 될 때 `processed_at`, `processed_by`가 채워진다. 되돌리면 두 값은 비워진다.

## 도메인 규칙

### 노출

- 승인 전(PENDING) 사진도 올리자마자 목록, 랜덤 평가, 랭킹에 노출한다. 조회 조건은 `status ≠ DELETED`.
- 운영자는 새로 올라온 사진을 사후에 확인해 승인하거나 삭제한다. 부적절한 사진이 잠시 노출될 수 있으므로 새 이미지 목록을 자주 확인한다.

### 업로드

사진은 `POST /api/images`에 multipart/form-data(image, nickname, password)로 올린다. 아래 제한을 위에서부터 차례로 검사한다.

| 순서 | 항목 | 제한 | 넘거나 어기면 | 정의된 곳 |
| --- | --- | --- | --- | --- |
| 1 | 파일 용량 | 파일 10MB, 요청 전체 12MB | `IMAGE_TOO_LARGE` (413) | `application.yml`의 `spring.servlet.multipart` |
| 2 | 닉네임 | 한글, 영문, 숫자, 밑줄(_)로 2~20자. 앞뒤 공백은 잘라 낸다 | `INVALID_NICKNAME` (400) | `ImageService` |
| 3 | 비밀번호 | 4~50자, UTF-8 기준 72바이트 이하(BCrypt 한계) | `INVALID_PASSWORD` (400) | `ImageService` |
| 4 | 파일 첨부 | 필수 | `IMAGE_REQUIRED` (400) | `ImageService` |
| 5 | 닉네임 중복 | 삭제된 사진의 닉네임 포함, 중복 불가 | `NICKNAME_DUPLICATED` (409) | `ImageService`, `nickname` 유니크 제약 |
| 6 | 파일 형식 | JPEG, PNG, WebP. 확장자가 아니라 파일 앞부분의 고유 바이트로 판별 | `UNSUPPORTED_IMAGE_TYPE` (400) | `ImageFormat` |
| 7 | 이미지 여부 | 실제로 이미지로 읽혀야 한다 | `INVALID_IMAGE` (400) | `ImageProcessor` |
| 8 | 픽셀 수 | 가로×세로 5천만 픽셀 이하 | `INVALID_IMAGE` (400) | `ImageProcessor.MAX_PIXELS` |

검사를 통과한 사진은 그대로 저장하지 않고 다시 만든다.

- 긴 변이 1080px을 넘으면 비율을 유지하며 줄인다. 작은 사진은 키우지 않는다. (`ImageProcessor.MAX_SIDE`)
- 형식과 관계없이 JPEG(품질 85)로 저장한다. 투명한 부분은 흰색으로 채운다. (`ImageProcessor.JPEG_QUALITY`)
- 픽셀만 새로 저장하므로 원본의 EXIF(촬영 위치, 기기 정보)는 남지 않는다. 회전 정보는 지우기 전에 픽셀에 반영한다.
- 파일 이름은 사용자가 보낸 이름을 쓰지 않고 서버가 `UUID.jpg`로 만든다.
- 응답에는 id, 닉네임, 사진 주소만 담는다. 비밀번호는 담지 않는다.
- DB 저장에 실패하면 방금 올린 파일을 지운다.

### 조회

닉네임으로 사진 한 장을 조회한다: `GET /api/images/nickname/{nickname}`. 로그인 없이 누구나 쓸 수 있다.

- 응답: id, nickname, imageUrl, avgScore, ratingCount, createdAt. 비밀번호와 운영자 처리 정보(status, reviewed_at, reviewed_by)는 담지 않는다.
- 닉네임이 없거나 삭제된 사진이면 `IMAGE_NOT_FOUND` (404).
- 등수는 여기에 담지 않는다. 등수가 필요하면 랭킹의 닉네임 상세 조회(`GET /api/rankings/nickname/{nickname}`)를 쓴다.

### 목록 조회

최신순 사진 목록을 페이지 단위로 준다: `GET /api/images?page=0`.

- 대상: `status ≠ DELETED` (승인 전 포함). 정렬: `created_at` 최신순, 같으면 `id` 큰 순.
- 한 페이지 6장 고정. `page`는 0부터 시작하고, 음수는 0으로 본다. 숫자가 아니면 `INVALID_INPUT` (400).
- 응답: `content`(닉네임 조회와 같은 형식의 목록), `page`, `size`, `totalElements`, `totalPages`.
- 목록용 작은 사진은 따로 만들지 않는다. 저장된 사진(긴 변 1080px 이하)을 그대로 쓴다.

### 랜덤 조회

평가할 사진 한 장을 무작위로 준다: `GET /api/images/random?exclude=12,35`, 헤더 `X-Rater-Key`.

- `X-Rater-Key`는 브라우저가 처음 접속할 때 만들어 저장해 두는 UUID다. UUID 형식이 아니면 `INVALID_RATER_KEY` (400).
- 고르는 조건: `status ≠ DELETED`, 이 평가자가 아직 평가하지 않음, `exclude`에 없음. 그중 완전 무작위(`ORDER BY RAND()`).
- `exclude`는 화면이 방금 넘긴 사진 번호들이다. 최근 50개까지만 쓰고, 숫자가 아닌 값은 무시한다.
- 응답은 닉네임 조회와 같다(닉네임, 평균 점수, 평가 수 포함). 평가 전에도 점수를 보여 준다.
- 더 보여 줄 사진이 없으면 204.
- `ORDER BY RAND()`는 사진이 아주 많아지면 느려진다. 응답 속도를 보다가 필요해지면 방식을 바꾼다.

### 평가

사진에 점수를 준다: `POST /api/images/{imageId}/ratings`, 본문 `{"score": 4}`, 헤더 `X-Rater-Key`. 성공하면 201.

- 응답: imageId, score(내가 준 점수), avgScore(내 점수가 반영된 평균), ratingCount. 화면은 평가 직후 이 값으로 결과를 보여 준다.
- 삭제되지 않은 사진이면 승인 전이어도 평가할 수 있다.
- 한 번 준 점수는 고치거나 취소할 수 없다.
- 자기 사진 평가는 막지 않는다. 로그인이 없어 사진의 주인을 알 수 없기 때문이다.

| 상황 | 응답 |
| --- | --- |
| `X-Rater-Key`가 없거나 UUID 형식이 아님 | `INVALID_RATER_KEY` (400) |
| 점수가 없거나 1~5를 벗어남 | `INVALID_SCORE` (400) |
| 사진이 없거나 삭제됨 | `IMAGE_NOT_FOUND` (404) |
| 같은 평가자가 같은 사진을 다시 평가 | `ALREADY_RATED` (409) |

`X-Rater-Key`는 브라우저가 만드는 값이라 바꿔 가며 보내면 여러 번 평가할 수 있다. 로그인이 없는 구조의 한계이며, 출시 전에 IP당 요청 횟수 제한을 검토한다. 평가 기록에 시각이 남으므로 이상한 평가는 나중에 골라내 지우고 집계를 다시 계산할 수 있다.

처리 규칙:

1. 점수는 1~5만 허용한다. 화면 버튼과 별개로 서버에서도 검사한다.
2. 같은 `rater_key`는 한 사진에 한 번만 평가한다. 코드 검사와 함께 `(image_id, rater_key)` 유니크 제약으로 막는다.
3. 평가 저장과 집계 반영은 한 트랜잭션으로 묶는다. 하나만 성공하면 점수가 어긋난다.
4. 집계는 UPDATE 한 번으로 데이터베이스가 직접 더한다. 읽어서 더한 뒤 저장하면 동시에 들어온 평가가 사라진다.

```sql
UPDATE image
   SET avg_score    = ROUND((rating_sum + :score) / (rating_count + 1), 2),
       rating_sum   = rating_sum + :score,
       rating_count = rating_count + 1
 WHERE id = :imageId
```

`avg_score`를 맨 앞에 두는 이유: MySQL은 SET을 왼쪽부터 적용하므로, 합계와 개수가 바뀌기 전 값으로 평균을 계산해야 한다.

5. 넘기기는 서버에 저장하지 않는다. 넘긴 사진 번호를 브라우저에 기억해 두고, 랜덤 조회의 `exclude`로 보낸다.

### 랭킹

랭킹 TOP 20: `GET /api/rankings`. 로그인 없이 누구나 쓸 수 있다.

- 대상: `status ≠ DELETED`이고 `rating_count`가 최소 평가 수 이상인 사진(승인 전 포함). 최소 평가 수는 설정 값 `app.ranking.min-rating-count`(현재 5).
- 정렬: `avg_score` 높은 순 → `rating_count` 많은 순 → 먼저 올린 순(`created_at`, `id`). 상위 20개.
- 순위 번호는 동점이어도 1, 2, 3으로 이어서 매긴다. 공동 순위는 쓰지 않는다.
- 응답: rank, id, nickname, imageUrl, avgScore, ratingCount의 목록.
- 랭킹은 저장하지 않는다. 요청할 때마다 image 테이블에서 계산하고, 화면이 일정 간격으로 다시 불러와 실시간처럼 보여 준다.
- 닉네임 상세 조회: `GET /api/rankings/nickname/{nickname}`. 응답 모양은 TOP 20의 한 줄과 같다.
  - 등수 = 랭킹 정렬 기준으로 나보다 앞에 있는 사진 수 + 1. 기준을 목록과 똑같이 맞춰서 목록의 순위와 항상 일치한다. 20위 밖도 계산한다.
  - 최소 평가 수를 채우지 못한 사진은 랭킹 대상이 아니므로 `rank`가 null이다.
  - 닉네임이 없거나 삭제된 사진이면 `IMAGE_NOT_FOUND` (404).

추후 계획:

- 응답 속도가 느려지면 결과를 잠깐 저장해 두는 캐시를 추가한다.
- 화면이 주기적으로 불러오는 방식에서, 서버가 바뀐 순위를 밀어 주는 방식(SSE 또는 웹소켓)으로 바꾼다.

### 랭킹 카드

본인의 순위를 인스타그램 등에 공유하는 이미지다. 서버는 본인 확인과 값 제공만 하고, 이미지는 화면(브라우저)에서 그린다. 서버에 저장하지 않는다.

- 값 조회: `POST /api/rankings/card`에 JSON 본문(nickname, password). 비밀번호가 맞는 본인만 받을 수 있다.
- 응답: rank, nickname, imageUrl, avgScore, ratingCount, tier, tierName, asOf(기준 날짜, 한국 날짜).
- 오류: 비어 있으면 `INVALID_INPUT` (400), 사진이 없으면 `IMAGE_NOT_FOUND` (404), 비밀번호가 틀리면 `PASSWORD_MISMATCH` (403). 시도 횟수 제한은 없다.
- 최소 평가 수를 채우지 못한 사진도 카드를 만들 수 있다. `rank`가 null이면 화면은 순위 자리에 "집계 중"을 표시한다.

카드 구성 (화면에서 그림):

- 크기: 1080×1920 (인스타그램 스토리) 한 가지.
- 배경 그림: 본인이 올린 사진 또는 기본 이미지 중 사용자가 고른다.
- 들어가는 값: 닉네임, 평균 점수, 평가자 수, 순위, 구간 이름, 기준 날짜, 서비스 이름과 주소.
- 저장과 공유: PNG로 저장, 공유 버튼은 기기의 공유 창을 띄운다.

점수 구간과 기본 이미지 (테마 구분 없이 5장을 함께 쓴다, `docs/rank-card-images/macho/`):

| tier | 조건 | 이름 | 기본 이미지 |
| --- | --- | --- | --- |
| 0 | 평가 0개 | 입문 | `tier0-beginner.svg` 빈 바벨 봉 |
| 1 | 평균 1.00~1.99 | 헬린이 | `tier1-rookie.svg` 작은 덤벨 |
| 2 | 평균 2.00~2.99 | 쇠질 중 | `tier2-lifting.svg` 원판 하나 끼운 바벨 |
| 3 | 평균 3.00~3.99 | 헬창 | `tier3-gymrat.svg` 원판 여러 장 낀 바벨 |
| 4 | 평균 4.00~5.00 | 상남자 | `tier4-alpha.svg` 불꽃이 붙은 풀 원판 바벨과 왕관 |

점수는 1~5점만 줄 수 있어 평균이 1.00 미만일 수 없으므로, tier 0은 아직 평가가 없는 사진 전용이다. 구간은 평균의 소수점을 버려서 정한다(`RankTier`).

### 비밀번호와 삭제

- 사진 비밀번호와 운영자 비밀번호 모두 BCrypt로 암호화해 저장하고, 서버에서만 검증한다.
- 본인 삭제는 `POST /api/images/delete`에 JSON 본문(nickname, password)으로 요청한다. 비밀번호가 주소나 로그에 남지 않도록 본문으로 받는다. 성공하면 204.

| 상황 | 응답 |
| --- | --- |
| 닉네임이나 비밀번호가 비어 있음, 본문이 깨짐 | `INVALID_INPUT` (400) |
| 닉네임이 없거나 이미 삭제된 사진 | `IMAGE_NOT_FOUND` (404) |
| 비밀번호가 틀림 | `PASSWORD_MISMATCH` (403) |

- 본인이 삭제하면 행은 남기고 상태만 DELETED로 바꾼다. 평가 기록도 그대로 남고, 같은 닉네임은 다시 쓸 수 없다.
- 실제 사진 파일은 저장소에서 지운다. 삭제 후에는 사진 주소로도 볼 수 없다.
- 파일 삭제에 실패하면 상태 변경도 되돌린다. 삭제됐다고 나오는데 사진은 계속 보이는 상태를 만들지 않기 위해서다.
- 비밀번호를 틀린 횟수는 제한하지 않는다. 닉네임이 공개돼 있어 비밀번호를 반복해서 넣어 볼 수 있으므로, 운영 중 이상 요청이 보이면 요청 횟수 제한을 추가한다.

### 문의

- 요청: `POST /api/inquiries`, 본문 `{"content": "문의 내용"}` (JSON). 로그인 없이 누구나 남길 수 있다.
- 내용은 앞뒤 공백을 잘라 낸 뒤 1~1000자여야 한다. 줄바꿈은 그대로 저장한다. 비었거나 넘으면 `INVALID_INQUIRY`(400).
- 저장되면 `201`과 접수 번호 `{"id": 1}`만 돌려준다. 상태는 `PENDING`(미처리)으로 시작한다.
- 답변은 하지 않으므로 연락처를 받지 않는다. 운영자가 읽고 처리 상태만 바꾼다.
- 요청 횟수 제한은 아직 없다. 같은 사람이 여러 번 남길 수 있다.

### 운영자와 보안

- 운영자 기능은 모두 `/api/admin/**` 아래에 두고 ROLE_ADMIN 인증을 요구한다. 그 밖의 API는 로그인 없이 쓴다.
- 인증 없이(또는 틀린 토큰으로) 운영자 API를 부르면 로그인 페이지로 보내지 않고 401 `UNAUTHORIZED`를 돌려준다.
- 오류 응답 형식: `{"code": "ALREADY_RATED", "message": "이미 평가한 사진입니다."}`

### 운영자 로그인

- 요청: `POST /api/admin/login`, 본문 `{"loginId", "password"}`. 이 주소만 토큰 없이 부를 수 있다.
- 성공하면 `{"accessToken", "tokenType": "Bearer", "expiresAt"}`을 돌려준다. 이후 요청은 `Authorization: Bearer <토큰>` 헤더로 보낸다.
- 토큰은 JWT(HS256) 하나만 쓰고 12시간 뒤 만료된다. 재발급 토큰은 없고, 만료되면 다시 로그인한다. 로그아웃은 화면이 토큰을 버리는 것으로 한다.
- 서버는 세션을 만들지 않는다. 쿠키를 쓰지 않으므로 CSRF 보호는 꺼 둔다.
- 서명 키는 `.env`의 `JWT_SECRET`(영문 32자 이상)이다. 비워 두면 서버가 켜질 때마다 임시 키를 만들어서, 다시 켜면 이전 토큰이 모두 무효가 된다.
- 첫 계정: 서버가 켜질 때 `ADMIN_LOGIN_ID`의 계정이 없으면 `ADMIN_PASSWORD`로 만든다. 이미 있으면 그대로 둔다 (나중에 `.env`의 비밀번호를 바꿔도 기존 계정은 바뀌지 않는다).

| 상황 | 응답 |
| --- | --- |
| 아이디나 비밀번호가 비어 있음, 본문이 깨짐 | `INVALID_INPUT` (400) |
| 아이디가 없음, 비밀번호가 틀림 (구분하지 않는다) | `ADMIN_LOGIN_FAILED` (401) |
| 잠긴 계정 (맞는 비밀번호도 받지 않는다) | `ADMIN_LOGIN_LOCKED` (429) |

- 잠금: 5회 연속 틀리면 10분 동안 잠근다. 중간에 로그인에 성공하면 횟수는 0으로 돌아간다. 잠금이 풀리면 다시 5회를 시도할 수 있다.

### 운영자의 사진 관리

- 목록: `GET /api/admin/images?status=PENDING&page=0`. 상태별로 보고(기본은 PENDING), 먼저 올라온 순으로 한 페이지 20장이다.
- 응답 항목은 공개 정보에 `status`, `reviewedAt`, `reviewedBy`(운영자 아이디)를 더한 것이다.
- 상태 변경: `PATCH /api/admin/images/{id}/status`, 본문 `{"status": "APPROVED"}`. 바뀐 사진 정보를 돌려준다.
  - PENDING ↔ APPROVED는 양쪽으로 바꿀 수 있다. 승인을 취소하면 처리 기록도 지운다.
  - DELETED는 PENDING이든 APPROVED든 가능하고, 실제 사진 파일도 함께 지운다. 새 사진 삭제와 부적절한 사진 삭제가 이 API 하나다.
  - 이미 삭제된 사진(본인 삭제 포함)은 어떤 상태로도 바꿀 수 없다: `IMAGE_ALREADY_DELETED` (409).
  - 없는 사진은 `IMAGE_NOT_FOUND` (404), 잘못된 상태 값은 `INVALID_INPUT` (400).

### 운영자의 문의 관리

- 목록: `GET /api/admin/inquiries?status=PENDING&page=0`. 상태별로 보고(기본은 PENDING), 먼저 들어온 순으로 한 페이지 20개다.
- 상태 변경: `PATCH /api/admin/inquiries/{id}/status`, 본문 `{"status": "DONE"}`. PENDING ↔ DONE을 양쪽으로 바꿀 수 있다.
- 없는 문의는 `INQUIRY_NOT_FOUND` (404), 잘못된 상태 값은 `INVALID_INPUT` (400).

### 모니터링

Prometheus가 측정값을 모으고 Grafana로 본다. 대시보드는 `monitoring/grafana/dashboards/body-check.json`에 있다.

| 항목 | 기준 | 출처 |
| --- | --- | --- |
| 접속자 수 | 일별 방문자 수. `X-Rater-Key`가 같으면 하루에 한 명으로 센다 | daily_visit 테이블 (Grafana가 DB를 직접 읽음) |
| 이미지 업로드 수 | image의 `created_at`으로 날짜별 개수. 삭제된 사진도 포함 | image 테이블 (Grafana가 DB를 직접 읽음) |
| API별 응답 속도 | 호출 수, 평균, 최대 시간. 주소 틀(`/api/images/nickname/{nickname}`) 단위 | 서버 메모리 → `/actuator/prometheus` → Prometheus |

- 방문 기록은 공개 API(`/api/**`) 요청에서 남긴다. 운영자 API, `/api/health`, 사진 파일(`/files/**`)은 세지 않는다.
- 화면은 모든 요청에 `X-Rater-Key`를 보내야 한다. 값이 없거나 UUID 형식이 아니면 요청은 그대로 처리하고 방문자로만 세지 않는다.
- 응답 시간은 서버 메모리에 누적하고 서버를 다시 켜면 0부터 센다. Prometheus가 15초마다 읽어 가 따로 쌓아 두므로, 다시 켜기 전의 기록도 Grafana에서는 볼 수 있다.
- 측정값 주소는 서비스(8080)와 다른 관리용 포트(8081)로 연다. `health`와 `prometheus`만 열고, 배포할 때 이 포트는 밖에서 접속하지 못하게 막는다.
- 대시보드의 응답 시간 표에서는 운영자 API를 뺀다.

## 인덱스와 제약

조회가 많은 세 화면(랭킹, 최신순 목록, 운영자 목록)과 중복 방지에 맞춰 건다.

| 테이블 | 이름 | 칼럼 | 종류 | 쓰이는 곳 |
| --- | --- | --- | --- | --- |
| image | (자동) | nickname | 유니크 | 닉네임 조회, 중복 확인 |
| image | idx_image_ranking | status, avg_score, rating_count | 인덱스 | 랭킹 TOP 20 |
| image | idx_image_recent | status, created_at | 인덱스 | 최신순 목록, 운영자의 새 이미지 목록 |
| rating | uk_rating_image_rater | image_id, rater_key | 유니크 | 중복 평가 방지 |
| rating | idx_rating_rater | rater_key | 인덱스 | 평가한 사진 제외 |
| inquiry | idx_inquiry_status | status, created_at | 인덱스 | 운영자의 새 문의 목록 |
| daily_visit | uk_daily_visit | visit_date, visitor_key | 유니크 | 하루 한 번만 기록, 날짜별 방문자 수 |
| admin | (자동) | login_id | 유니크 | 운영자 로그인 |

## 결정 사항

| 항목 | 결정 | 영향 |
| --- | --- | --- |
| 승인 전 사진 노출 | 노출한다 | 목록, 랜덤 평가, 랭킹 조회 조건이 `status ≠ DELETED` |
| 사용자 삭제 방식 | 상태만 DELETED로 변경, 사진 파일은 삭제 | 행과 평가 기록 유지, 닉네임 재사용 불가 |
| 삭제 비밀번호 시도 제한 | 두지 않는다 | 잠금 없음. 이상 요청이 보이면 추가 |
| 신고 기능 | 넣지 않는다 | report 테이블 없음 |
| 문의 답변 | 하지 않는다 | inquiry에 연락처, 대상 사진 칼럼 없음 |
| 랭킹 최소 평가 수 | 5 | 설정 값 `app.ranking.min-rating-count` |
| 운영자 로그인 | JWT, 접근 토큰 하나(12시간), 재발급 없음 | 만료되면 다시 로그인. 세션 없음, CSRF 끔 |
| 첫 운영자 계정 | `.env` 값으로 서버 시작 때 생성 | 계정이 없을 때만 만든다 |
| 운영자 로그인 실패 제한 | 5회 연속 실패 시 10분 잠금 | admin에 `failed_login_count`, `locked_until` 칼럼 |
| 사진 상태 되돌리기 | 미처리 ↔ 승인만 가능, 삭제는 되돌릴 수 없음 | 삭제된 사진의 상태 변경은 409 |
| 운영자 삭제 방식 | 본인 삭제와 같이 사진 파일까지 삭제 | 복구 불가 |
| 운영자 목록 | 상태별(기본 미처리), 오래된 순, 20개 | 사진과 문의 공통 |
| 모니터링 도구 | Prometheus + Grafana | compose에 컨테이너 두 개 추가, 관리용 포트 8081 |
| 접속자 구분 | 브라우저 식별값(`X-Rater-Key`), 일별 방문자 수 | 화면이 모든 요청에 헤더를 보내야 함. daily_visit 테이블 |
| 업로드 수 집계 | 따로 쌓지 않고 image에서 날짜별로 셈 | 삭제된 사진도 포함 |
| 응답 속도 기록 | 호출 수, 평균, 최대를 서버 메모리에 누적 | 재시작하면 0부터. 이력은 Prometheus가 보관 |
| 사진 저장소 | AWS S3 (개발과 테스트는 서버 폴더) | `IMAGE_STORAGE_TYPE`으로 고른다. 설정 방법은 `docs/S3.md` |

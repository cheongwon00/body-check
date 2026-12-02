# 몸평 도메인 설계서

2026-12-02 기준

## 개요

몸평은 얼굴을 뺀 몸 사진을 올리면 다른 사용자가 1~5점으로 평가하고, 평균 점수로 랭킹을 매기는 서비스다. 도메인은 사진(image), 평가(rating), 문의(inquiry), 운영자(admin) 네 개다.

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

가입 기능은 없고 계정은 직접 넣어 둔다.

| 칼럼 | 타입 | 제약 | 설명 |
| --- | --- | --- | --- |
| id | bigint | PK, 자동 증가 | 운영자 번호 |
| login_id | varchar(50) | not null, unique | 로그인 아이디 |
| password | varchar(100) | not null | BCrypt 암호화 값만 저장 |
| created_at | datetime | not null | 등록 일시 |

## 상태 값과 전이

```mermaid
stateDiagram-v2
  direction LR
  state "image.status" as img {
    [*] --> PENDING
    PENDING --> APPROVED : 운영자 승인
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

사진은 PENDING으로 들어와 운영자가 승인하면 APPROVED, 운영자나 본인이 삭제하면 DELETED가 된다. 운영자가 처리하면 `reviewed_at`, `reviewed_by`가 채워지고, 문의는 DONE이 될 때 `processed_at`, `processed_by`가 채워진다. 되돌리면 두 값은 비워진다.

## 도메인 규칙

### 노출

- 승인 전(PENDING) 사진도 올리자마자 목록, 랜덤 평가, 랭킹에 노출한다. 조회 조건은 `status ≠ DELETED`.
- 운영자는 새로 올라온 사진을 사후에 확인해 승인하거나 삭제한다. 부적절한 사진이 잠시 노출될 수 있으므로 새 이미지 목록을 자주 확인한다.

### 평가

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

5. 넘기기는 서버에 저장하지 않는다. 본 사진 번호를 브라우저에 기억해 두고 랜덤 조회에서 뺀다.

### 랭킹

- 대상: `status ≠ DELETED`이고 `rating_count`가 최소 평가 수 이상인 사진. 최소 평가 수는 설정 값 `app.ranking.min-rating-count`(현재 5).
- 정렬: `avg_score` 높은 순, 동점이면 `rating_count` 많은 순. 상위 20개.
- 내 등수: 나보다 `avg_score`가 높은 대상 사진 수 + 1.
- 랭킹 카드는 저장하지 않고 화면에서 그려 이미지로 저장한다.

### 비밀번호와 삭제

- 사진 비밀번호와 운영자 비밀번호 모두 BCrypt로 암호화해 저장하고, 서버에서만 검증한다.
- 사진 삭제는 닉네임과 비밀번호가 맞을 때만 한다. 비밀번호를 틀린 횟수를 제한한다.

본인이 삭제하면 행은 남기고 상태만 DELETED로 바꾼다. 평가 기록도 그대로 남고, 같은 닉네임은 다시 쓸 수 없다.

### 운영자와 보안

- 운영자 기능은 모두 `/api/admin/**` 아래에 두고 ROLE_ADMIN 인증을 요구한다. 그 밖의 API는 로그인 없이 쓴다.
- 인증 없이 운영자 API를 부르면 로그인 페이지로 보내지 않고 401을 돌려준다.
- 오류 응답 형식: `{"code": "ALREADY_RATED", "message": "이미 평가한 사진입니다."}`

운영자 로그인은 JWT로 한다. `/api/admin/login`에서 토큰을 내려주고, 운영자 요청은 `Authorization: Bearer <토큰>` 헤더로 보낸다. 세션을 쓰지 않으므로 CSRF 보호는 꺼 둔다.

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
| admin | (자동) | login_id | 유니크 | 운영자 로그인 |

## 결정 사항

| 항목 | 결정 | 영향 |
| --- | --- | --- |
| 승인 전 사진 노출 | 노출한다 | 목록, 랜덤 평가, 랭킹 조회 조건이 `status ≠ DELETED` |
| 사용자 삭제 방식 | 상태만 DELETED로 변경 | 행과 평가 기록 유지, 닉네임 재사용 불가 |
| 신고 기능 | 넣지 않는다 | report 테이블 없음 |
| 문의 답변 | 하지 않는다 | inquiry에 연락처, 대상 사진 칼럼 없음 |
| 랭킹 최소 평가 수 | 5 | 설정 값 `app.ranking.min-rating-count` |
| 운영자 로그인 | JWT | 토큰 발급 API와 검증 필터 필요, CSRF 끔 |
| 사진 저장소 | 미정 | `image_url`이 가리킬 곳. 후보 비교 중 |

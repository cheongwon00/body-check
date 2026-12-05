# 백엔드를 "이미지"로 만드는 방법을 적은 파일.
# 이미지 = 프로그램과 그 실행에 필요한 것(Java 등)을 한 덩어리로 묶은 것. 어느 컴퓨터에서나 똑같이 실행된다.
#
# 두 단계로 나눈다 (멀티 스테이지 빌드).
#   1단계(build): 소스 코드를 jar 파일로 만든다. 빌드 도구(JDK, Gradle)가 필요해서 크다.
#   2단계: 만든 jar 만 가져와 실행한다. 빌드 도구가 빠져서 최종 이미지가 작고 안전하다.

# ---------- 1단계: 빌드 ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# 빌드 설정 파일만 먼저 복사해서 라이브러리를 내려받는다.
# 도커는 "바뀌지 않은 단계"의 결과를 다시 쓰기 때문에, 소스만 고쳤을 때는 이 느린 단계를 건너뛴다.
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null

# 소스를 복사해 실행용 jar 를 만든다. 테스트는 CI(GitHub Actions)가 이미 돌렸으므로 여기서는 뺀다.
COPY src src
RUN ./gradlew --no-daemon bootJar -x test

# ---------- 2단계: 실행 ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# 관리자(root)가 아닌 일반 사용자로 실행한다. 프로그램이 뚫려도 할 수 있는 일이 줄어든다.
RUN useradd --system --no-create-home app
USER app

COPY --from=build /workspace/build/libs/*.jar app.jar

# 8080: 서비스 API. (8081 모니터링 포트는 밖에 알리지 않는다)
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

# 배포용 이미지. 호스팅별 설정은 docs/deploy.md
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
# 빌드 설정만 먼저 복사: src 만 고치면 아래 의존성 레이어는 캐시를 그대로 씀
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# gradlew 는 git 에 실행 권한이 없고 Windows 체크아웃에선 CRLF 라서 그대로는 실행이 안 됨
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
# resolve 까지 해야 jar 를 실제로 받아 둠. 실패를 숨기지 않음
RUN printf '%s\n' \
      'allprojects { tasks.register("warmDeps") { doLast {' \
      '  ["compileClasspath", "annotationProcessor", "productionRuntimeClasspath"].each { configurations[it].files }' \
      '} } }' > /tmp/warm.gradle \
 && ./gradlew -I /tmp/warm.gradle warmDeps --no-daemon -q
COPY src src
RUN ./gradlew bootJar --no-daemon -x test

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app
COPY --from=build /app/build/libs/*-SNAPSHOT.jar app.jar
# TZ: 하루 제한·독서 기록이 LocalDate.now() 라서 UTC 로 두면 날짜가 오전 9시에 바뀜
# JAVA_TOOL_OPTIONS: 호스팅에서 같은 이름의 환경변수로 덮어쓸 수 있음
ENV TZ=Asia/Seoul \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

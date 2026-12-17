# 빌드: 테스트는 CI(verify.sh)에서 돌리므로 이미지 빌드에서는 생략한다
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test && cp build/libs/*.jar app.jar

# 실행: JRE만 담고 root가 아닌 사용자로 실행. amd64·arm64(Oracle Ampere 등) 모두 지원하는 베이스 이미지
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 llowa && mkdir -p /data/uploads && chown llowa /data/uploads
USER llowa
WORKDIR /app
COPY --from=build /app/app.jar app.jar
ENV TZ=Asia/Seoul \
    STORAGE_LOCAL_DIR=/data/uploads \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]

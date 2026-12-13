FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

COPY gradlew build.gradle.kts settings.gradle.kts gradle.properties gradle.lockfile ./
COPY gradle ./gradle
COPY src ./src
COPY application.properties ./
RUN ./gradlew --no-daemon installDist

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

COPY --from=build /build/build/install/LinkShortenerJava/lib ./lib
COPY --from=build /build/build/install/LinkShortenerJava/application.properties ./
RUN useradd --uid 10001 --user-group appuser \
    && mkdir data \
    && chown appuser:appuser data
USER appuser

EXPOSE 8080
ENTRYPOINT ["java", "-cp", "lib/*", "ru.linkshortener.Main"]
CMD ["--http"]

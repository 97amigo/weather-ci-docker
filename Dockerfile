FROM --platform=$BUILDPLATFORM maven:3-eclipse-temurin-25-noble AS build
WORKDIR /build
COPY pom.xml .
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp clean verify

FROM eclipse-temurin:25-jre-noble AS runtime
WORKDIR /app
COPY --from=build /build/target/weather.jar .
USER 10001:10001
ENTRYPOINT ["java", "-jar", "weather.jar"]

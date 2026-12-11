FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /app
COPY src ./src
RUN mkdir -p out && javac -encoding UTF-8 -d out $(find src -name '*.java')

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /app/out ./out
COPY --from=build /app/src/web ./src/web
EXPOSE 8080
CMD ["java", "-cp", "out", "main.Main", "web"]

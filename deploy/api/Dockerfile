# Backend container for the Vercel project "streetproof-api" (Root Directory: deploy/api).
# Vercel's Docker build context is this folder only, so the build downloads the backend
# source from the team repository's main branch, which is the branch Vercel deploys.
FROM maven:3.9.9-eclipse-temurin-21 AS build
ARG SOURCE_URL=https://codeload.github.com/imranmali/streetproof/tar.gz/refs/heads/main
ADD ${SOURCE_URL} /tmp/source.tar.gz
WORKDIR /app
RUN tar -xzf /tmp/source.tar.gz --strip-components=1 \
    && mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/streetproof-0.1.0-SNAPSHOT.jar /app/streetproof.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/streetproof.jar"]

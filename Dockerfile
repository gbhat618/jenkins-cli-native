FROM maven:3.9-eclipse-temurin-21 AS mvn-build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -q
COPY src/ src/
RUN mvn package -DskipTests -q

FROM ghcr.io/graalvm/native-image-community:21 AS native-build
WORKDIR /build
COPY --from=mvn-build /app/target/jenkins-cli-native-*.jar /build/jenkins-cli.jar
RUN native-image \
        --no-fallback \
        --initialize-at-build-time=io.jenkins.cli.shaded.org.slf4j,io.jenkins.cli.shaded.org.bouncycastle \
        --enable-http --enable-https \
        -jar /build/jenkins-cli.jar

FROM scratch
COPY --from=native-build /build/jenkins-cli /jenkins-cli
# native-image names output after the jar (jenkins-cli from jenkins-cli.jar)

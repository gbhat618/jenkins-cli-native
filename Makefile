JAR = target/jenkins-cli-native-1.0.0-SNAPSHOT.jar
GRAALVM_HOME ?= /Library/Java/JavaVirtualMachines/graalvm-25.jdk/Contents/Home
NATIVE_IMAGE = $(GRAALVM_HOME)/bin/native-image

NATIVE_IMAGE_FLAGS = \
	--no-fallback \
	--initialize-at-build-time=io.jenkins.cli.shaded.org.slf4j,io.jenkins.cli.shaded.org.bouncycastle \
	--enable-http --enable-https

# Native binary for local platform (requires GraalVM with native-image)
build/jenkins-cli: $(JAR)
	mkdir -p build
	$(NATIVE_IMAGE) $(NATIVE_IMAGE_FLAGS) -jar $(JAR) -o build/jenkins-cli

# Native binary via Docker (produces Linux binary for container/CI use)
.PHONY: docker
docker: Dockerfile pom.xml $(shell find src -type f 2>/dev/null)
	DOCKER_BUILDKIT=1 docker build -o build .

# JVM-mode jar (works on any platform with Java 21+)
$(JAR): pom.xml $(shell find src -type f 2>/dev/null)
	mvn package -DskipTests -q

.PHONY: dev
dev: $(JAR)
	@echo "Run with: java -jar $(JAR)"

.PHONY: test
test:
	mvn test

.PHONY: clean
clean:
	mvn clean -q
	rm -rf build/

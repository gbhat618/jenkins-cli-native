# jenkins-cli-native

The official [Jenkins CLI](https://www.jenkins.io/doc/book/managing/cli/) with built-in multi-server context management, packaged as a [GraalVM](https://www.graalvm.org/) native executable for near-instant startup.

Unlike tools such as [`jenkins-zh/jenkins-cli`](https://github.com/jenkins-zh/jenkins-cli) the set of commands is extensible by Jenkins plugins
(mainly by the [`CLICommand`](https://www.jenkins.io/doc/developer/extensions/jenkins-core/#clicommand) extension point, though occasionally by [`@CLIMethod`](https://javadoc.jenkins.io/hudson/cli/declarative/class-use/CLIMethod.html)).

## Building

You will need a reasonably recent version of Docker.

```bash
make
./build/jenkins-cli context help
```

**JVM mode** (for development):

```bash
make dev
java -jar target/jenkins-cli-native-*.jar context help
```

## Context Management

Manage multiple Jenkins servers with `context` subcommands, similar to `kubectx`.

**Add a server** (API token is prompted interactively — never passed as a flag):

```bash
jenkins-cli context add --name prod --url https://jenkins.example.com --user admin
# API Token: (hidden input)
```

**Switch between servers:**

```bash
jenkins-cli context use prod
jenkins-cli context list
```

**View context details:**

```bash
jenkins-cli context show
jenkins-cli context current
```

**Remove a context:**

```bash
jenkins-cli context delete staging
```

## Running Jenkins Commands

Once a context is active, run any Jenkins CLI command directly:

```bash
jenkins-cli help
jenkins-cli list-jobs
jenkins-cli build my-job -s -v
jenkins-cli console my-job
```

**One-shot context override** (without switching):

```bash
jenkins-cli --context staging list-jobs
```

## Authentication

Credentials are read from the active context's config file and injected securely in-memory.
They never appear in process arguments or shell history.

If no context is configured, the standard Jenkins CLI environment variables are used as fallback:

```bash
export JENKINS_URL=https://jenkins.example.com
export JENKINS_USER_ID=admin
export JENKINS_API_TOKEN=your-token
jenkins-cli help
```

## Configuration

Contexts are stored in `~/.config/jenkins/config.json`. Override the path with the `JENKINS_CONFIG` environment variable.

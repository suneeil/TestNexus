# Build and Publish TestNexus as a Maven Package

This guide explains how to build `testNexus`, publish it to GitHub Packages, and use it as a normal Maven dependency in another project.

## Package coordinates

The package is published with these Maven coordinates:

```xml
<groupId>org.sun.testnexus</groupId>
<artifactId>testNexus</artifactId>
<version>1.0.0</version>
```

The GitHub Packages Maven registry is:

```text
https://maven.pkg.github.com/suneeil/testNexus
```

## 1. Build the JAR locally

Java 27 and Maven must be installed. Consumers of artifacts compiled from this checkout also need Java 27.

Check the installed versions:

```bash
java -version
mvn -version
```

Run the tests and build the JAR:

```bash
mvn clean verify
```

The generated JAR is placed under `target/`, for example:

```text
target/testNexus-1.1-SNAPSHOT.jar
```

To build without running tests temporarily:

```bash
mvn clean package -DskipTests
```

Releases should normally be published only after `mvn clean verify` succeeds.

## 2. Configure the publishing repository

The project `pom.xml` must contain a `distributionManagement` entry whose server ID is `github`:

```xml
<distributionManagement>
    <repository>
        <id>github</id>
        <name>GitHub Packages</name>
        <url>https://maven.pkg.github.com/suneeil/testNexus</url>
    </repository>
</distributionManagement>
```

The repository owner and repository name in the URL are case-sensitive in some tooling. Keep them consistent with the GitHub repository.

## 3. Configure the GitHub Actions workflow

The publishing workflow is stored at:

```text
.github/workflows/publish-package.yml
```

It runs whenever a GitHub release is published. The workflow:

1. Checks out the release source.
2. Installs the JDK configured in the workflow. A workflow building this checkout requires Java 27.
3. Configures Maven authentication for the `github` server.
4. Derives the Maven version from the release tag.
5. Runs the tests and publishes the JAR and POM to GitHub Packages.

The workflow requires these permissions:

```yaml
permissions:
  contents: read
  packages: write
```

No custom publishing secret is needed. GitHub Actions supplies `GITHUB_TOKEN`, and the workflow grants it `packages: write` permission.

## 4. Commit and push the configuration

Commit the POM, workflow, and documentation:

```bash
git add pom.xml .github/workflows/publish-package.yml README.md JAR_BUILD.md
git commit -m "Configure Maven publishing to GitHub Packages"
git push origin main
```

Review unrelated or untracked files before adding them. Avoid using `git add .` unless every file should be committed.

## 5. Create and publish a release

On GitHub:

1. Open the `suneeil/testNexus` repository.
2. Select **Releases**.
3. Select **Draft a new release**.
4. Create a tag such as `v1.0.0` from the desired commit on `main`.
5. Enter the release title and notes.
6. Select **Publish release**.

The tag must contain a Maven-compatible version. Examples:

```text
v1.0.0
v1.1.0
v2.0.0-beta.1
```

The workflow removes the optional leading `v`, so `v1.0.0` publishes Maven version `1.0.0`.

Follow the workflow under the repository's **Actions** tab. When it succeeds, the package will appear under the repository or account's **Packages** section.

Published package versions are immutable. If `1.0.0` was already published, fix any issue and create a new version such as `v1.0.1`.

## 6. Authenticate a consuming Maven project

GitHub requires authentication to download Maven packages. For a private package, first give the consumer's GitHub account read access to the `suneeil/testNexus` repository under **Repository settings > Collaborators**. The consumer must accept the invitation.

Each consumer must create and use their own token; the repository owner must not share a personal token. From the consumer's GitHub profile, open **Settings > Developer settings > Personal access tokens > Tokens (classic)**, generate a classic token, and select only `read:packages`. Set an expiration date and copy the token immediately because GitHub will not display it again.

Add the credentials to the consuming user's `~/.m2/settings.xml`:

```xml
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0 https://maven.apache.org/xsd/settings-1.0.0.xsd">
    <servers>
        <server>
            <id>github</id>
            <username>YOUR_GITHUB_USERNAME</username>
            <password>YOUR_GITHUB_TOKEN</password>
        </server>
    </servers>
</settings>
```

Important:

- The server ID must be `github`, matching the repository ID in the consuming POM.
- The username and token must belong to the same GitHub account.
- The account must have access to the private `testNexus` repository; token scopes cannot grant repository access the account does not have.
- Do not share the token or commit `settings.xml` to source control.
- If a token is lost or exposed, revoke it, generate a replacement, and update `settings.xml`. Republishing the package is unnecessary.

## 7. Add `testNexus` to another Maven project

Add the GitHub repository to the consuming project's `pom.xml`:

```xml
<repositories>
    <repository>
        <id>github</id>
        <name>GitHub testNexus Packages</name>
        <url>https://maven.pkg.github.com/suneeil/testNexus</url>
    </repository>
</repositories>
```

Add the dependency:

```xml
<dependencies>
    <dependency>
        <groupId>org.sun.testnexus</groupId>
        <artifactId>testNexus</artifactId>
        <version>1.0.0</version>
    </dependency>
</dependencies>
```

Download dependencies and build the consuming project:

```bash
mvn clean verify
```

To verify credentials and package access without relying on an existing local Maven cache, download the artifact into a new temporary repository:

```bash
CONSUMER_MAVEN_REPO=$(mktemp -d)

mvn --batch-mode \
  --settings ~/.m2/settings.xml \
  -Dmaven.repo.local="$CONSUMER_MAVEN_REPO" \
  dependency:get \
  -Dartifact=org.sun.testnexus:testNexus:1.0.0 \
  -DremoteRepositories=github::default::https://maven.pkg.github.com/suneeil/testNexus
```

A successful download ends with `BUILD SUCCESS`. Confirm that the JAR and POM exist:

```bash
ls "$CONSUMER_MAVEN_REPO/org/sun/testnexus/testNexus/1.0.0"
```

## 8. Consume the package from another GitHub Actions workflow

This example uses Java 27 for artifacts built from this checkout. If your project resolves a different TestNexus release, check its Java requirement and your build's compiler and toolchain settings before choosing the CI JDK. Use the Maven server ID from the consuming POM.

```yaml
permissions:
  contents: read
  packages: read

steps:
  - name: Set up Java
    uses: actions/setup-java@v4
    with:
      distribution: temurin
      java-version: '27'
      server-id: github
      server-username: GITHUB_ACTOR
      server-password: GITHUB_TOKEN

  - name: Build
    run: mvn --batch-mode clean verify
    env:
      GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}
```

Grant the consuming repository read access from the package settings on GitHub. Its workflow can then use the automatically generated `GITHUB_TOKEN`; do not commit a personal token. If repository-based access cannot be granted, store a consumer-owned classic PAT with `read:packages` as an encrypted Actions secret and use that secret as the Maven password.

## Troubleshooting

### `401 Unauthorized`

- Confirm the username is the GitHub username that owns the token.
- Confirm the consumer used a classic token with `read:packages`.
- Confirm the `<server><id>` in `settings.xml` matches the repository ID `github`.

### `403 Forbidden`

- Confirm the workflow has `packages: write` permission when publishing.
- Confirm the consumer's account has read access to the private source repository.
- For GitHub Actions consumption, confirm the consuming repository has package access and `packages: read` permission.

### `404 Not Found`

- Confirm the URL contains the correct owner and repository: `suneeil/testNexus`.
- Confirm the requested version was published successfully.
- A permissions problem can also appear as a `404`, so verify authentication.

### `422 Unprocessable Entity`

- Ensure `artifactId` contains only lowercase letters, numbers, and hyphens.
- Ensure the same version has not already been published.

### Release workflow fails during tests

Run the same lifecycle locally:

```bash
mvn clean verify
```

Fix the failing tests before creating a new release. Do not reuse a version that was already published.

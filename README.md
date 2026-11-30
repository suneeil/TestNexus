# TestNexus

Reusable Java 27 utilities published as a Maven package through GitHub Packages.

For UI automation, see the [optional Playwright module](testnexus-playwright/README.md).

## Publishing a release

1. Push these files to the `suneeil/testNexus` GitHub repository.
2. Create and publish a GitHub release whose tag is a Maven-compatible version, for example `v1.0.0`.
3. The `Publish Maven package` workflow runs the tests, changes the package version to `1.0.0`, and deploys it to GitHub Packages.

No repository secret is required for publishing. The workflow uses its automatically generated `GITHUB_TOKEN` with `packages: write` permission. Published versions are immutable, so use a new tag for every release.

## Using the package from another Maven project

Add the GitHub Packages repository and dependency to the consuming project's `pom.xml`:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/suneeil/testNexus</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>org.sun.testnexus</groupId>
        <artifactId>testNexus</artifactId>
        <version>1.0.0</version>
    </dependency>
</dependencies>
```

GitHub requires authentication when downloading Maven packages, including public packages. Create a personal access token (classic) with `read:packages`, then add this server entry to `~/.m2/settings.xml`. The server ID must match the `github` repository ID above.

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

Do not commit the token. In a GitHub Actions workflow belonging to another repository, use that repository's `GITHUB_TOKEN` only after granting the repository read access to this package; otherwise store a read-only classic PAT as a repository secret.

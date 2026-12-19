# Quality gate: formatting, a locked build with warnings as errors, then the unit tests.
.PHONY: check help clean format run install test-format test-build test-unit android-test android-install

check: test-format test-build test-unit  ## Run full quality gate (default)

.DEFAULT_GOAL := check

help:  ## Show available targets
	@grep -hE '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) | sort | awk 'BEGIN {FS = ":.*?## "}; {printf "\033[36m%-20s\033[0m %s\n", $$1, $$2}'

clean:  ## Remove build output
	dotnet clean DiscordAgentHubApp.sln -nologo
	rm -rf publish bin obj tests/bin tests/obj tests/TestResults

format:  ## Rewrite sources with dotnet format
	dotnet format DiscordAgentHubApp.sln

run:  ## Run the app (pass ARGS="--url https://...")
	dotnet run --project DiscordAgentHubApp.csproj -- $(ARGS)

install:  ## Publish a single-file exe (needs the .NET 10 desktop runtime) to publish/
	dotnet publish DiscordAgentHubApp.csproj -c Release -r win-x64 --self-contained false -p:PublishSingleFile=true -o publish

test-format:  ## Check formatting
	dotnet format DiscordAgentHubApp.sln --verify-no-changes

test-build:  ## Locked build, warnings are errors
	dotnet build DiscordAgentHubApp.sln -p:RestoreLockedMode=true -nologo

test-unit:  ## Unit tests with coverage (run after test-build)
	dotnet test DiscordAgentHubApp.sln --no-build --verbosity normal --collect:"XPlat Code Coverage"

android-test:  ## Android: unit tests and lint (needs JDK 17, the Android SDK and Gradle; see android/README.md)
	cd android && ./gradlew --no-daemon testDebugUnitTest lintDebug

android-install:  ## Android: build the release APK to android/app/build/outputs/apk/release/
	cd android && ./gradlew --no-daemon assembleRelease

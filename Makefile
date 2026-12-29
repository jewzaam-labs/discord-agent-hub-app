# Quality gate: Android unit tests and lint.
.PHONY: check help android-test android-install

check: android-test  ## Run full quality gate (default)

.DEFAULT_GOAL := check

help:  ## Show available targets
	@grep -hE '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) | sort | awk 'BEGIN {FS = ":.*?## "}; {printf "\033[36m%-20s\033[0m %s\n", $$1, $$2}'

android-test:  ## Android: unit tests and lint (needs JDK 17, the Android SDK and Gradle; see android/README.md)
	cd android && ./gradlew --no-daemon testDebugUnitTest lintDebug

android-install:  ## Android: build the release APK to android/app/build/outputs/apk/release/
	cd android && ./gradlew --no-daemon assembleRelease

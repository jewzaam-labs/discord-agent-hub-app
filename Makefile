# Quality gate: build with warnings as errors, then the logic tests.
.PHONY: check help build test publish

check: build test  ## Run full quality gate (default)

.DEFAULT_GOAL := check

help:  ## Show available targets
	@grep -hE '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) | sort | awk 'BEGIN {FS = ":.*?## "}; {printf "\033[36m%-20s\033[0m %s\n", $$1, $$2}'

build:  ## Build the app (locked restore)
	dotnet build DiscordAgentHubApp.csproj -p:RestoreLockedMode=true -nologo

test:  ## Run the logic tests
	dotnet run --project tests/Tests.csproj -nologo

publish:  ## Self-contained single-file exe in publish/
	dotnet publish DiscordAgentHubApp.csproj -c Release -r win-x64 --self-contained false -p:PublishSingleFile=true -o publish

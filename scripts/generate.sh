#!/usr/bin/env bash
# Regenerates the client from openapi.json. The hand-written files (SocialApi,
# Webhooks, tests, pom.xml, README.md) are left alone. Needs Java, curl and
# sha256sum; runs on Linux x64 and in Git Bash on Windows.
set -euo pipefail
cd "$(dirname "$0")/.."

OAG_VERSION=7.28.0
OAG_SHA256=5790e99b92fb0d3c423aebe524222fbb7b835e7088bafcc4f241f93f73845b00
JQ_VERSION=1.8.2
case "$(uname -s)" in
  Linux)
    jq_file=jq-linux-amd64
    jq_sha256=b1c22172dd303f3be49e935aa56aa48a8b7a46e0bc838b4997d3bb451495870f
    ;;
  *)
    jq_file=jq-windows-amd64.exe
    jq_sha256=a6fc67fedaf9128a3309a1e2ebb8b986aeccf70122ee46d2cb4849e423f0c627
    ;;
esac

# fetch <url> <file> <sha256>: downloads the file when missing, checks it every time.
fetch() {
  if [ ! -f "$2" ]; then
    curl -sSfL -o "$2.part" "$1"
    mv "$2.part" "$2"
  fi
  echo "$3  $2" | sha256sum -c --quiet -
}

mkdir -p .tools
jar=.tools/openapi-generator-cli-$OAG_VERSION.jar
jq=.tools/$JQ_VERSION-$jq_file
fetch "https://repo1.maven.org/maven2/org/openapitools/openapi-generator-cli/$OAG_VERSION/openapi-generator-cli-$OAG_VERSION.jar" "$jar" "$OAG_SHA256"
fetch "https://github.com/jqlang/jq/releases/download/jq-$JQ_VERSION/$jq_file" "$jq" "$jq_sha256"
chmod +x "$jq"

java=$(command -v java || command -v java.exe) # java.exe: WSL without its own JDK

# Configuration.VERSION carries the package version, so it is read from the pom.
version=$(sed -n 's:^  <version>\(.*\)</version>.*:\1:p' pom.xml)

"$jq" -f scripts/java-spec.jq openapi.json >.tools/spec.json
rm -rf src/main/java/ai/socialapi/api src/main/java/ai/socialapi/model
"$java" -jar "$jar" generate -i .tools/spec.json -g java --library native -t templates -o . \
  --group-id ai.social-api --artifact-id socialapi --artifact-version "$version" \
  --invoker-package ai.socialapi --api-package ai.socialapi.api --model-package ai.socialapi.model \
  --global-property apiTests=false,modelTests=false,apiDocs=false,modelDocs=false \
  --additional-properties=hideGenerationTimestamp=true,enumUnknownDefaultCase=true,openApiNullable=true,containerDefaultToNull=true,useSingleRequestParameter=static

#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p .tools/core-tests
javac -d .tools/core-tests app/src/main/java/com/papanotes/capture/Endpoint.java app/src/main/java/com/papanotes/capture/Wav.java tests/CaptureCoreTest.java
java -cp .tools/core-tests com.papanotes.capture.CaptureCoreTest

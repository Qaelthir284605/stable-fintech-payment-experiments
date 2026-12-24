#!/bin/sh
set -eu
rm -rf build/classes build/test-classes
mkdir -p build/classes build/test-classes
find src/main/java -name '*.java' -print > build/main-sources.txt
javac -d build/classes @build/main-sources.txt
find src/test/java -name '*.java' -print > build/test-sources.txt
javac -cp build/classes -d build/test-classes @build/test-sources.txt
java -cp build/classes:build/test-classes com.infrai.fintech.service.PaymentExperimentServiceTest

#!/bin/sh
set -eu
mkdir -p build/classes
find src/main/java -name '*.java' -print > build/main-sources.txt
javac -d build/classes @build/main-sources.txt
exec java -cp build/classes com.infrai.fintech.controller.PaymentDecisionServer

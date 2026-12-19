#!/bin/sh
# Tests du cœur logique, sans Minecraft. Usage : sh tests/lancer.sh /chemin/vers/gson.jar
GSON="${1:-gson.jar}"
OUT=build/tests-coeur
mkdir -p "$OUT"
javac -encoding UTF-8 -cp "$GSON" -d "$OUT" src/main/java/fr/citizen/carte/core/*.java tests/TestsCoeur.java && \
java -cp "$OUT:$GSON" TestsCoeur

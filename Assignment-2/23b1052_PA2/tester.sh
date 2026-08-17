#!/bin/bash

javac -cp .:soot-4.6.0-jar-with-dependencies.jar PA2.java

mkdir -p outputs

for dir in testcases/*/; do
    testname=$(basename "$dir")

    echo "Running $testname..."

    rm -f "$dir"/*.class

    javac "$dir"/*.java

    java -cp .:soot-4.6.0-jar-with-dependencies.jar PA2 "$testname" > "outputs/$testname.txt"

    echo "Output stored in outputs/$testname.txt"
    echo "------------------------"
done
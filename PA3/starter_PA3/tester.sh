#!/bin/bash

rm *.class
javac -cp .:soot-4.6.0-jar-with-dependencies.jar PA3.java

mkdir -p outputs

for dir in testcases/*/; do
    testname=$(basename "$dir")

    echo "Running $testname..."

    rm -f "$dir"/*.class

    javac "$dir"/*.java

    java -cp .:soot-4.6.0-jar-with-dependencies.jar PA3 "$testname"

    # echo "Output stored in outputs/$testname.txt"
    # echo "------------------------"
done
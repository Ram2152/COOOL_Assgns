#!/bin/bash

if [ -z "$1" ]; then
  echo "Usage: ./run.sh <test-number>"
  exit 1
fi

TEST_NUM=$1
TEST_DIR="testcases/Test${TEST_NUM}"

if [ ! -d "$TEST_DIR" ]; then
  echo "Error: $TEST_DIR does not exist."
  exit 1
fi

echo "Compiling $TEST_DIR/Test.java..."
javac "$TEST_DIR/Test.java"

echo "Compiling PA2..."
javac -cp .:soot-4.6.0-jar-with-dependencies.jar PA2.java

echo "Running Test${TEST_NUM}..."
java -cp .:soot-4.6.0-jar-with-dependencies.jar PA2 "Test${TEST_NUM}"
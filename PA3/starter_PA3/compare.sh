#!/bin/bash

for dir in testcases/*/; do
    testname=$(basename "$dir")

    if ! diff -Bw <(tail -n +4 "outputs/$testname.txt") "$dir"/"$testname"; then
        echo "$testname failed"
    else
        echo "$testname passed"
    fi
done
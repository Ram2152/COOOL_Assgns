#!/bin/bash
# ============================================================
#  PA2 Validation & Final Submission Script
# ============================================================


# ------------------------------------------------------------
#  Colors
# ------------------------------------------------------------
GREEN="\033[0;32m"
RED="\033[0;31m"
NC="\033[0m"      # No Color


# ------------------------------------------------------------
#  Helpers
# ------------------------------------------------------------
die() {
    echo -e "${RED}Error:${NC} $1"
    if [ -n "$2" ]; then
        echo -e "${RED}Details:${NC}"
        echo "$2"
    fi
    exit 1
}

ok() {
    printf "  %-45s ${GREEN}✔${NC}\n" "$1"
}


# ------------------------------------------------------------
#  Usage & Roll Number Validation
# ------------------------------------------------------------
check_usage_and_rollnum() {
    if [ "$#" -ne 1 ] || [[ ! "$1" =~ ^[0-9] ]]; then
        die "Invalid usage" "Usage: $0 <rollnum>"
    fi
}


# ------------------------------------------------------------
#  Directory & Structure Checks
# ------------------------------------------------------------
check_PA2_directory() {
    [ -d "$PA2_DIR" ] \
        || die "directory '${ROLLNUM}_PA2' not found in script location"
}

check_testcases_dir() {
    [ -d "$PA2_DIR/testcases" ] \
        || die "'testcases/' directory missing inside ${ROLLNUM}_PA2"
}

compile_testcases() {
    (
        err=$(javac "$PA2_DIR/testcases/Test1/Test.java" 2>&1) \
            || die "Compilation failed (javac error)" "$err"
        
        err=$(javac "$PA2_DIR/testcases/Test2/Test.java" 2>&1) \
            || die "Compilation failed (javac error)" "$err"
    )
}

check_PA2_java() {
    [ -f "$PA2_DIR/PA2.java" ] \
        || die "'PA2.java' not found inside ${ROLLNUM}_PA2"
}


# ------------------------------------------------------------
#  Dependency Handling
# ------------------------------------------------------------
copy_soot_jar() {
    [ -f "$SOOT_JAR_SRC" ] \
        || die "Required soot jar '$SOOT_JAR_NAME' not found"

    err=$(cp "$SOOT_JAR_SRC" "$SCRIPT_DIR/" 2>&1) \
        || die "Failed to copy soot jar" "$err"
}


# ------------------------------------------------------------
#  Compilation & Runtime Checks
# ------------------------------------------------------------
check_compilation() {
    (
        cd "$PA2_DIR" || exit 1

        err=$(javac -cp ".:$SOOT_JAR_NAME" PA2.java 2>&1) \
            || die "Compilation failed (javac error)" "$err"
    )
}

check_runtime() {
    (
        cd "$PA2_DIR" || exit 1

        echo "==> Running Test 1"
        javac testcases/Test1/Test.java 2>/dev/null
        err=$(java -cp ".:$SOOT_JAR_NAME" PA2 Test1 2>&1) \
            || die "Runtime check failed (Test 1)" "$err"
        ok "Ran Test 1"

        echo "==> Running Test 2"
        javac testcases/Test2/Test.java 2>/dev/null
        err=$(java -cp ".:$SOOT_JAR_NAME" PA2 Test2 2>&1) \
            || die "Runtime check failed (Test 2)" "$err"
        ok "Ran Test 2"
    )
}


# ------------------------------------------------------------
#  Cleanup
# ------------------------------------------------------------
cleanup_artifacts() {
    (
        cd "$PA2_DIR" || exit 1

        err=$(find . -type f \( -name "*.class" -o -name "*.jar" \) -delete 2>&1) \
            || die "Cleanup failed" "$err"
    )
}


# ------------------------------------------------------------
#  Tar Generation
# ------------------------------------------------------------
check_tar_available() {
    command -v tar >/dev/null 2>&1 \
        || die "'tar' command not found"
}

generate_tar() {
    local tar_name="${ROLLNUM}_PA2.tar.gz"

    (
        cd "$SCRIPT_DIR" || exit 1

        err=$(tar -czf "$tar_name" "${ROLLNUM}_PA2" 2>&1) \
            || die "Failed to create tar archive" "$err"
    )
    echo "========================================="
    ok "Created archive ${tar_name}"
    echo "========================================="
}


# ------------------------------------------------------------
#  Main Flow
# ------------------------------------------------------------
check_usage_and_rollnum "$@"
ok "Usage and roll number validated"

ROLLNUM="$1"

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PA2_DIR="${SCRIPT_DIR}/${ROLLNUM}_PA2"

SOOT_JAR_NAME="soot-4.6.0-jar-with-dependencies.jar"
SOOT_JAR_SRC="${SCRIPT_DIR}/${ROLLNUM}_PA2/${SOOT_JAR_NAME}"

check_PA2_directory
ok "Found ${ROLLNUM}_PA2 directory"

check_testcases_dir
ok "testcases/ directory exists"

compile_testcases
ok "Compiled Testcases"

check_PA2_java
ok "PA2.java found"

copy_soot_jar
ok "Soot jar copied"

check_compilation
ok "Compilation successful"

check_runtime
ok "Runtime checks passed"

cleanup_artifacts
ok "Cleanup completed"

ok "Validation successful"

check_tar_available
ok "tar command available"

generate_tar


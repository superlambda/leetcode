# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

A single-module Maven project containing LeetCode solutions, interview coding exercises, Java language/concurrency demos, and Effective Java examples. There is no application entry point: correctness is verified through JUnit tests, and many demo classes are runnable through `main`.

## Commands

```bash
mvn clean test                                          # compile and run every test
mvn -Dtest=peter.liu.twosum.SolutionTest test           # one test class (preferred)
mvn -Dtest=SolutionTest test                            # EVERY class named SolutionTest, across all packages
mvn -Dtest=peter.liu.maxconsecutiveones3.SolutionTest#testLongestOnes test   # one test method
mvn -q compile                                          # compile only
java -cp target/classes peter.liu.binarytreeinordertraversal.Solution        # run a dependency-free main() demo
python3 python/test_aggregate_quotes.py                 # Python self-tests (custom runner, not pytest)
python3 python/aggregate_quotes.py                      # run the Python demo
```

Requires JDK 26+ (`pom.xml` sets `<release>26</release>`) and Maven 3.10+. No linter or formatter plugin is configured.

## Structure

- `src/main/java/peter/liu/<problem>/` — one package per LeetCode problem, named after the lowercased problem title (e.g. `twosum`, `maxconsecutiveones3`). The entry point is `Solution`; a few design problems expose their own class instead (`LRUCache`, `MinStack`, `BSTIterator`, `VersionControl`).
- `src/test/java/<same package>/SolutionTest.java` — tests mirror the main source package path exactly. Roughly half of the problem packages currently have tests; place new tests at the mirrored path.
- Solution packages are deliberately self-contained: helper types such as `TreeNode` and `ListNode` are redefined inside each package rather than shared, so don't extract them into a common package.
- `src/main/java/interview/<company|topic>/` — interview tasks (`nomura`, `tesla`) and Java language/concurrency demos. Some packages have mirrored tests.
- `src/main/java/effect/java/` — Effective Java examples grouped by chapter/item (`item34`, `item78`, ...), mostly `main` demos with no tests.
- `python/` — standalone Python practice scripts. `test_aggregate_quotes.py` uses a hand-rolled `main()` runner based on plain `test_*` functions and asserts, not pytest or unittest.
- Non-Java files under `src/main/java` are packaged as resources by `pom.xml`, so `.properties`, `.csv`, and `.txt` fixtures live next to the classes that use them.

## Commit messages

- Do not append `Co-Authored-By: Claude Code` or any other Claude attribution trailer to commit messages. The message should contain only the subject and body.

## Notes

- Match the existing tab indentation; nearly all Java sources use tabs.
- `interview.nomura.task3.PropertiesFileHelper` hardcodes a developer-specific absolute path (`/Users/liuyingjie/...`) that does not exist in this checkout. `CsvFileTest` catches the resulting exception, so that test passes without actually exercising CSV I/O.

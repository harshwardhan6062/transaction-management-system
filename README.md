# Transaction Management System

Requires JDK 17+. No build tool or dependencies.

```bash
# compile
javac --release 17 -d out $(find src -name '*.java')

# run all scenarios (prints PASS/FAIL per check; exit code 1 if any check fails)
java -cp out com.aspora.txn.Main
```

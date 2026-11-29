#!/usr/bin/env python3
"""Verify the Room migrations against the exported schemas.

The script builds the database of every supported old version from the exported schema, applies
the migration statements that the Kotlin source really runs, and compares the result with the
exported schema of the new version using the same rules that Room uses to validate a schema.
It also checks the data: the old rows survive, the foreign keys stay intact, the unique indexes
reject duplicates and the duplicate cleanup of a migration really removes the older duplicates.

Usage: scripts/verify-room-migration.py [fromVersion ...]
Exit code 0 means every checked migration passed, any other exit code means at least one failed.
"""

import json
import os
import re
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCHEMA_DIR = os.path.join(ROOT, "app", "schemas", "com.fittrack.app.data.AppDatabase")
MIGRATIONS = os.path.join(ROOT, "app", "src", "main", "java", "com", "fittrack", "app", "data")


def exported_versions():
    versions = []
    for name in os.listdir(SCHEMA_DIR):
        if name.endswith(".json"):
            versions.append(int(name[:-5]))
    return sorted(versions)


def load_schema(version):
    with open(os.path.join(SCHEMA_DIR, "%d.json" % version)) as handle:
        return json.load(handle)["database"]


def kotlin_triple_quoted_statements(path):
    source = open(path).read()
    statements = []
    for match in re.finditer(r'"""(.*?)"""', source, re.S):
        block = match.group(1)
        lines = [line for line in block.split("\n") if line.strip()]
        if not lines:
            continue
        indent = min(len(line) - len(line.lstrip()) for line in lines)
        statements.append("\n".join(line[indent:] for line in lines))
    return statements


def migration_statements(from_version, to_version):
    marker = "MIGRATION_%d_%d" % (from_version, to_version)
    source = open(os.path.join(MIGRATIONS, "FitTrackMigrations.kt")).read()
    start = source.index("val " + marker)
    following = re.search(r"\n    val MIGRATION_", source[start + 1:])
    end = start + 1 + following.start() if following else len(source)
    block = source[start:end]
    statements = extract_exec_sql_statements_from_text(block)
    if "WorkoutPlanSchema.CREATE_STATEMENTS" in block:
        statements.extend(kotlin_triple_quoted_statements(os.path.join(MIGRATIONS, "WorkoutPlanSchema.kt")))
    return statements


def extract_exec_sql_statements_from_text(source):
    """Read the SQL of every `db.execSQL(...)` call.

    A Kotlin string is concatenated with `+`. The parts are joined with a single space, so a word
    at the end of a part and a word at the start of the next part never run into each other.
    """
    statements = []
    for match in re.finditer(r"db\.execSQL\(", source):
        index = match.end()
        depth = 1
        buffer = []
        fragments = []
        while index < len(source) and depth > 0:
            char = source[index]
            if char == '"':
                if source.startswith('"""', index):
                    end = source.index('"""', index + 3)
                    buffer.append(source[index + 3:end])
                    index = end + 3
                    continue
                end = index + 1
                while end < len(source):
                    if source[end] == "\\":
                        end += 2
                        continue
                    if source[end] == '"':
                        break
                    end += 1
                buffer.append(source[index + 1:end])
                index = end + 1
                continue
            if char == "(":
                depth += 1
            elif char == ")":
                depth -= 1
                if depth == 0:
                    break
            if char == "+" and depth == 1:
                fragments.append("".join(buffer))
                buffer = []
                index += 1
                continue
            buffer.append(char)
            index += 1
        fragments.append("".join(buffer))
        parts = [part.strip() for part in fragments if part.strip()]
        literal = " ".join(parts).replace("\\\"", "\"")
        if literal.strip():
            statements.append(literal.strip())
    return statements


def build_schema(connection, schema):
    for entity in schema["entities"]:
        connection.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            connection.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))


def describe(connection):
    tables = {}
    cursor = connection.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table'"
    )
    for (name,) in cursor.fetchall():
        columns = []
        primary_key = []
        for row in connection.execute("PRAGMA table_info(`%s`)" % name):
            column, column_type, not_null, default, pk = row[1], row[2], row[3], row[4], row[5]
            columns.append((column, column_type.upper(), bool(not_null), default, pk))
            if pk:
                primary_key.append((pk, column))
        foreign_keys = set()
        for row in connection.execute("PRAGMA foreign_key_list(`%s`)" % name):
            foreign_keys.add((row[3], row[2], row[4], row[5], row[6]))
        indices = set()
        for row in connection.execute("PRAGMA index_list(`%s`)" % name):
            index_name = row[1]
            if index_name.startswith("sqlite_autoindex"):
                continue
            columns_of_index = tuple(
                entry[2] for entry in connection.execute("PRAGMA index_info(`%s`)" % index_name)
            )
            indices.add((index_name, columns_of_index, bool(row[2])))
        tables[name] = {
            "columns": sorted(columns),
            "primary_key": [name for _, name in sorted(primary_key)],
            "foreign_keys": sorted(foreign_keys),
            "indices": sorted(indices),
        }
    return tables


def seed(connection, old_schema):
    """Write the rows of a user that already used the app."""
    tables = [entity["tableName"] for entity in old_schema["entities"]]
    for table in ("daily_activity", "sensor_state", "weekly_schedule", "exercise_completion"):
        if table in tables:
            columns = [field["columnName"] for field in
                       next(e for e in old_schema["entities"] if e["tableName"] == table)["fields"]]
            values = ["?" for _ in columns]
            for index in range(3):
                connection.execute(
                    "INSERT INTO `%s` (%s) VALUES (%s)" % (table, ", ".join("`%s`" % c for c in columns), ", ".join(values)),
                    [index + 1] * len(columns),
                )
    if "pending_workout_submission" in tables:
        columns = ["submissionId", "planName", "durationWeeks", "source", "submittedAt",
                   "status", "contentHash"]
        rows = [
            ("s1", "Plan", 4, "SHARE", 1, "PENDING_VALID", "hash-a"),
            ("s2", "Plan", 4, "SHARE", 2, "PENDING_VALID", "hash-a"),
            ("s3", "Other plan", 4, "FILE_PICKER", 3, "PENDING_VALID", "hash-b"),
            ("s4", "Approved plan", 4, "FILE_PICKER", 4, "APPROVED", "hash-c"),
        ]
        for row in rows:
            connection.execute(
                "INSERT INTO pending_workout_submission (%s) VALUES (%s)"
                % (", ".join("`%s`" % c for c in columns), ", ".join(["?"] * len(columns))),
                row,
            )
    connection.commit()


def foreign_key_violations(connection):
    return connection.execute("PRAGMA foreign_key_check").fetchall()


def unique_index_violations(connection):
    """Every unique index has to reject a second row with the same value."""
    violations = []
    cursor = connection.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"
    )
    for (table,) in cursor.fetchall():
        for row in connection.execute("PRAGMA index_list(`%s`)" % table):
            index_name, unique = row[1], bool(row[2])
            if not unique:
                continue
            columns = [entry[2] for entry in connection.execute("PRAGMA index_info(`%s`)" % index_name)]
            if not columns:
                continue
            where = " AND ".join("`%s` IS NOT NULL" % column for column in columns)
            duplicate = connection.execute(
                "SELECT `%s` FROM `%s` WHERE %s GROUP BY %s HAVING COUNT(*) > 1 LIMIT 1"
                % (columns[0], table, where, ", ".join("`%s`" % column for column in columns))
            ).fetchone()
            if duplicate is not None:
                violations.append("%s.%s holds the duplicate %s" % (table, index_name, duplicate[0]))
    return violations


def verify(from_version):
    to_version = from_version + 1
    old_schema = load_schema(from_version)
    new_schema = load_schema(to_version)
    if old_schema.get("version") != from_version:
        print("FAIL %d->%d: the exported schema of %d reports version %s"
              % (from_version, to_version, from_version, old_schema.get("version")))
        return False
    if new_schema.get("version") != to_version:
        print("FAIL %d->%d: the exported schema of %d reports version %s"
              % (from_version, to_version, to_version, new_schema.get("version")))
        return False

    statements = migration_statements(from_version, to_version)
    if not statements:
        print("FAIL %d->%d: no migration statements found" % (from_version, to_version))
        return False

    migrated = sqlite3.connect(":memory:")
    build_schema(migrated, old_schema)
    migrated.execute(
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
    )
    seed(migrated, old_schema)
    before = migrated.execute("SELECT COUNT(*) FROM daily_activity").fetchone()[0]

    try:
        for statement in statements:
            migrated.execute(statement)
    except sqlite3.Error as error:
        print("FAIL %d->%d: migration failed: %s" % (from_version, to_version, error))
        return False
    migrated.commit()

    expected = sqlite3.connect(":memory:")
    build_schema(expected, new_schema)

    actual_tables = describe(migrated)
    expected_tables = describe(expected)
    if actual_tables != expected_tables:
        for name in sorted(set(actual_tables) | set(expected_tables)):
            if actual_tables.get(name) != expected_tables.get(name):
                print("FAIL %d->%d: table '%s' differs" % (from_version, to_version, name))
                print("   actual:  %s" % actual_tables.get(name))
                print("   expected:%s" % expected_tables.get(name))
        return False

    after = migrated.execute("SELECT COUNT(*) FROM daily_activity").fetchone()[0]
    if before != after:
        print("FAIL %d->%d: existing rows were lost (%d -> %d)" % (from_version, to_version, before, after))
        return False

    violations = foreign_key_violations(migrated)
    if violations:
        print("FAIL %d->%d: foreign key violations: %s" % (from_version, to_version, violations))
        return False

    duplicates = unique_index_violations(migrated)
    if duplicates:
        print("FAIL %d->%d: unique index violations: %s" % (from_version, to_version, duplicates))
        return False

    if from_version == 5:
        pending = migrated.execute(
            "SELECT contentHash, COUNT(*) FROM pending_workout_submission "
            "WHERE status IN ('PENDING_VALID', 'PENDING_INVALID') GROUP BY contentHash"
        ).fetchall()
        if any(count > 1 for _, count in pending):
            print("FAIL 5->6: the duplicate pending submissions were not removed: %s" % pending)
            return False
        without_hash = migrated.execute(
            "SELECT COUNT(*) FROM pending_workout_submission "
            "WHERE status IN ('PENDING_VALID', 'PENDING_INVALID') AND pendingHash IS NULL"
        ).fetchone()[0]
        if without_hash:
            print("FAIL 5->6: %d pending submissions have no pending hash" % without_hash)
            return False
        approved_with_hash = migrated.execute(
            "SELECT COUNT(*) FROM pending_workout_submission WHERE status = 'APPROVED' AND pendingHash IS NOT NULL"
        ).fetchone()[0]
        if approved_with_hash:
            print("FAIL 5->6: %d approved submissions still hold a pending hash" % approved_with_hash)
            return False

    migrated.close()
    expected.close()
    print("OK   %d->%d: schema matches, %d existing rows survived, no foreign key or unique index violation"
          % (from_version, to_version, after))
    return True


def main():
    versions = exported_versions()
    if not versions:
        print("FAIL: no exported schema was found in %s" % SCHEMA_DIR)
        return 1
    requested = [int(value) for value in sys.argv[1:]]
    if requested:
        sources = requested
    else:
        sources = versions[:-1]
    ok = True
    for version in sources:
        if version + 1 not in versions:
            print("FAIL %d->%d: no exported schema of the new version" % (version, version + 1))
            ok = False
            continue
        ok = verify(version) and ok
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())

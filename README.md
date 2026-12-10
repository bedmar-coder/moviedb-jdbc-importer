# moviedb-jdbc-importer

A Java command-line application that imports an IMDb-based CSV of **45,505 movies** into a normalized **MariaDB** database using plain **JDBC**, then runs five SQL queries and prints their results and execution times.

The focus is on doing bulk loading correctly and efficiently without an ORM: streaming CSV parsing, batched `PreparedStatement`s, a single transaction with rollback, and a schema with real foreign keys that stay enabled during the import.

## Tech stack

- **Java 17**
- **Maven** (build, `exec-maven-plugin` to run)
- **JDBC** with the **MariaDB Connector/J** driver (3.5)
- **MariaDB 11.4** (InnoDB, `utf8mb4`, `utf8mb4_uca1400_ai_ci` collation)
- **OpenCSV** 5.9 for CSV parsing
- **JUnit 5** for unit tests

## Results

- **About 1.1 million rows (1,093,993) imported in about 9.5 s** (9.70 s and 9.51 s in two consecutive runs), in a single transaction.
- The import is repeatable: every run empties the database first and both runs produced the same row counts.

| Table | Rows |
|---|---:|
| `movie` | 45,505 |
| `genre` | 23 |
| `actor` | 269,421 |
| `director` | 25,075 |
| `movie_genre` | 91,738 |
| `movie_actor` | 613,652 |
| `movie_director` | 48,579 |

Timings from the two runs:

| Phase | Run 1 | Run 2 |
|---|---:|---:|
| Empty database | 0.16 s | 0.17 s |
| Import | 9.70 s | 9.51 s |
| Query 1 | 4.68 ms | 5.82 ms |
| Query 2 | 23.45 ms | 22.94 ms |
| Query 3 | 56.20 ms | 51.08 ms |
| Query 4 | 2.07 ms | 2.76 ms |
| Query 5 | 14.99 ms | 17.65 ms |

## How it works

Execution flow (`Main`):

1. Resolve the CSV path (first argument, or `resources/IMDb_movies_limpio.csv` by default). If the file does not exist, print a message and exit before connecting.
2. Open the shared database connection using `db.properties`.
3. Empty the 7 tables (`TRUNCATE`), which also resets the `AUTO_INCREMENT` counters.
4. Stream the CSV row by row and insert everything in batches inside one transaction.
5. Print the row count of each table.
6. Run the 5 queries, printing results and time in milliseconds.
7. Close the connection.

Classes (package `io.github.bedmarcoder.moviedb`):

| Class | Responsibility |
|---|---|
| `Main` | Entry point: runs the phases in order, measures times and closes the connection at the end. |
| `DatabaseConnection` | Reads `db.properties` and holds a single shared connection (singleton); `close()` is called only from `Main`. |
| `Movie` | One CSV row. `fromRow(String[])` converts fields to their types, turns empty fields into `null` and splits genres, directors and actors into ordered sets without duplicates. |
| `CsvMovieReader` | Reads the CSV with OpenCSV one row at a time; `readNext()` returns a `Movie` or `null` at the end. Implements `AutoCloseable`. |
| `MovieImporter` | `truncateAll()` empties the tables, `importCsv()` loads the CSV in batches inside one transaction, `printSummary()` prints row counts. |
| `MovieQueries` | The 5 queries, one method each; each prints its title, results and query time. |

Database schema ([db/schema.sql](db/schema.sql)): `movie` is the main table, `genre`, `actor` and `director` are catalogs (id + unique name), and `movie_genre`, `movie_actor` and `movie_director` are N:M join tables with composite primary keys and foreign keys (`ON DELETE CASCADE` towards `movie`, `ON DELETE RESTRICT` towards the catalogs).

## Key design decisions

### Emptying the database: `TRUNCATE` with `FOREIGN_KEY_CHECKS`
- The tables are emptied with `TRUNCATE` instead of dropping and recreating the database, so the schema script only runs once. `TRUNCATE` also resets `AUTO_INCREMENT`, so ids start again at 1.
- MariaDB refuses to `TRUNCATE` a table referenced by a foreign key (see *Problems solved*), so the app runs `SET FOREIGN_KEY_CHECKS = 0`, the 7 `TRUNCATE`s in one batch, and `SET FOREIGN_KEY_CHECKS = 1` in a `finally` block so the checks are re-enabled even if a `TRUNCATE` fails. Everything uses the same connection because that variable is per session.
- Foreign key checks are **only** disabled while emptying. During the import they stay on, so MariaDB still validates referential integrity.

### Row-by-row CSV reading with OpenCSV
- OpenCSV with `;` as separator, UTF-8 and the header skipped. A plain `split(";")` does not work because many fields contain `;` inside quotes.
- `CsvMovieReader` reads one row, converts it into a `Movie` and hands it over. The whole file is never held in memory. Reading the full file takes about 0.46 s.

### Ids assigned in Java with `HashMap`s
- Since the tables start empty, each catalog (genre, actor, director) has a `HashMap<String, Integer>` (name → id) and a counter.
- A new name gets the next id, is stored in the map and added to its table's batch; a known name reuses its id. Either way the relation is added to the join table's batch.
- This avoids querying the database to know whether an actor already exists, and lets all inserts go in batches.

### Reused `PreparedStatement`s, batches of 1000, parent-to-child order
- One `PreparedStatement` per table, created once outside the loop and reused for every row.
- `addBatch()` for each row and `executeBatch()` every 1,000 movies (`BATCH_SIZE`), plus a final send for the remainder.
- Batches are always sent parents first (`movie`, `genre`, `actor`, `director`) and then the join tables, because a join row cannot reference an id that does not exist yet.
- Duplicates are removed in Java before reaching the database. Empty country, language and description fields are stored as `NULL` with `setNull(n, Types.VARCHAR)`.

### Single transaction with rollback
- `setAutoCommit(false)` and a single `commit()` at the end.
- Any error (reading, conversion or a batch) triggers `rollback()` and the exception is rethrown, so the database is either fully loaded or left empty, never half-imported.
- Auto-commit is restored in a `finally` block because the same connection is then used for the queries.

### One SQL statement per query
- Each query is solved with a single SQL statement: one round-trip to the server, with grouping and ordering done by MariaDB.
- Query values are passed as parameters from `Main`, as if they came from a user. Queries that can return many rows use `LIMIT 10`.
- Time is measured from `executeQuery()` until the `ResultSet` has been fully read. Results are stored in a list and printed afterwards, so console output is not included in the measurement.

### `PreparedStatement` vs `Statement`

| Use | Type | Reason |
|---|---|---|
| Emptying | `Statement` with batch | Fixed statements with no parameters. |
| Inserts | Reused `PreparedStatement` with batch | Same statement with different values: prepared once and sent in batches. |
| Queries | `PreparedStatement` | Values come from the user: prevents SQL injection. In `LIKE` the `%` goes in the value. |
| Summary | `Statement` | A table name cannot be a `?` parameter. The names come from a fixed list in the code, not from the user. |

## Problems solved

- **MariaDB error 1701 on `TRUNCATE`.** `TRUNCATE TABLE movie` fails with *Cannot truncate a table referenced in a foreign key constraint*, even when the child tables are empty. Truncating the join tables first does not help (the parents are still referenced), and `ON DELETE CASCADE` does not apply because `TRUNCATE` does not delete row by row. Solved by disabling `FOREIGN_KEY_CHECKS` on the same connection and re-enabling it in a `finally`.
- **`;` and quotes inside CSV fields.** 446 rows have a `;` inside a field and about 2,000 contain quotes escaped as `""`. With `split(";")` the columns shifted. OpenCSV parses them correctly (covered by a unit test on the sample file).
- **Duplicated names inside a movie.** Some movies list the same actor or director twice. Inserting them as-is causes a *Duplicate entry* on the join table's primary key and aborts the batch. Solved by storing names in a `LinkedHashSet`, which removes duplicates and keeps the CSV order. Without it, `movie_actor` would have 613,829 rows instead of 613,652.
- **Batch order and foreign keys.** Sending a join table's batch before its parent table's batch breaks the foreign key. `executeBatches()` receives the statements in parent-to-child order.
- **Cartesian product in `GROUP_CONCAT`.** In query 2, a movie with 2 genres, 2 directors and 15 actors produces 60 joined rows, so each genre would appear 30 times. Solved with `DISTINCT` inside `GROUP_CONCAT`.
- **Accent- and case-insensitive collation.** Searching titles `LIKE '%Matrix%'` also returns *Buhera mátrix*, because `utf8mb4_uca1400_ai_ci` ignores accents and case. This is expected behaviour of the chosen collation, and it is visible in the results of query 2.

## The 5 queries and their results

**1. Sci-Fi movies from the 90s.** Counts the movies in genre `Sci-Fi` released between 1990 and 1999 (`JOIN` through `movie_genre`).

- Result: **69 movies**.

**2. Movies whose title contains "Matrix".** Full details of each movie with its genres, directors and actors in one row, using `LEFT JOIN` (so movies without actors, directors or genres are not lost) and `GROUP_CONCAT(DISTINCT ... ORDER BY ...)`.

| IMDb | Title | Year | Rating | Directors |
|---|---|---:|---:|---|
| tt0133093 | The Matrix | 1999 | 8.7 | Lana Wachowski, Lilly Wachowski |
| tt0234215 | The Matrix Reloaded | 2003 | 7.2 | Lana Wachowski, Lilly Wachowski |
| tt0242653 | The Matrix Revolutions | 2003 | 6.7 | Lana Wachowski, Lilly Wachowski |
| tt0970173 | Buhera mátrix | 2007 | 6.1 | István Márton |

**3. Most prolific directors (top 10).** `COUNT(*)` grouped by director, ties broken by name.

| Director | Movies |
|---|---:|
| Takashi Miike | 52 |
| Jing Wong | 36 |
| Ram Gopal Varma | 35 |
| Johnnie To | 34 |
| Priyadarshan | 30 |
| David DeCoteau | 28 |
| Puri Jagannadh | 28 |
| Andrew Lau | 26 |
| Sion Sono | 26 |
| Herman Yau | 25 |

**4. Movies with Javier Bardem and Penélope Cruz together.** Uses `movie_actor` twice (two aliases), one for each actor.

| Year | Title |
|---:|---|
| 1997 | Carne trémula |
| 2013 | The Counselor |
| 2017 | Loving Pablo |
| 2018 | Todos lo saben |

**5. Best Spanish movies (at least 10,000 votes, top 10).** `country LIKE '%Spain%'`, ordered by `avg_vote DESC, votes DESC` so ties are broken by number of votes.

| Title | Year | Rating | Votes | Directors |
|---|---:|---:|---:|---|
| Pan's Labyrinth | 2006 | 8.2 | 583,872 | Guillermo del Toro |
| El secreto de sus ojos | 2009 | 8.2 | 177,420 | Juan José Campanella |
| Relatos salvajes | 2014 | 8.1 | 156,843 | Damián Szifron |
| Contratiempo | 2016 | 8.1 | 93,696 | Oriol Paulo |
| The Bourne Ultimatum | 2007 | 8.0 | 585,160 | Paul Greengrass |
| Blade Runner 2049 | 2017 | 8.0 | 399,963 | Denis Villeneuve |
| Mar adentro | 2004 | 8.0 | 73,829 | Alejandro Amenábar |
| Hable con ella | 2002 | 7.9 | 99,017 | Pedro Almodóvar |
| Todo sobre mi madre | 1999 | 7.8 | 82,741 | Pedro Almodóvar |
| El hijo de la novia | 2001 | 7.8 | 13,963 | Juan José Campanella |

(The `LIKE` on a free-text country column also matches co-productions, which is why *The Bourne Ultimatum* and *Blade Runner 2049* appear.)

## How to run

Requirements: JDK 17+, Maven, and a MariaDB server (11.4 or later, for the `utf8mb4_uca1400_ai_ci` collation).

1. **Create the database** (this drops any existing `moviedb` database):
   ```bash
   mariadb -u your_user -p < db/schema.sql
   ```
2. **Configure the connection:**
   ```bash
   cp db.properties.example db.properties
   ```
   Then edit `db.url`, `db.user` and `db.password`. `db.properties` is git-ignored.
3. **Provide the data.** Either put the full dataset at `resources/IMDb_movies_limpio.csv` (not included in the repository because of its size, ~22 MB), or use the included 100-movie sample `resources/sample_movies.csv`.
4. **Run:**
   ```bash
   # full dataset (default path)
   mvn compile exec:java

   # sample or any other CSV
   mvn compile exec:java -Dexec.args="resources/sample_movies.csv"
   ```

Run the unit tests (no database needed):
```bash
mvn test
```

## Demo video

[Watch the demo](VIDEO_LINK_HERE)

---

Developed with the help of Claude Code, which generated code from my own design decisions.

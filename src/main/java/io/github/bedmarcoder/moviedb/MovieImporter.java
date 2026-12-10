package io.github.bedmarcoder.moviedb;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;


public class MovieImporter {

    // Rows are sent in batches of 1000; the size can be changed here to
    // compare which value performs best
    private static final int BATCH_SIZE = 1000;

    // SQL statement for the movie PreparedStatement
    private static final String SQL_MOVIE =
            "INSERT INTO movie (movie_id, imdb_code, title, original_title, "
            + "release_year, duration, country, language, description, avg_vote, votes, budget) "
            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)";

    // Statements for the catalog tables (id + name)
    private static final String SQL_GENRE = "INSERT INTO genre (genre_id, name) VALUES (?, ?)";
    private static final String SQL_ACTOR = "INSERT INTO actor (actor_id, name) VALUES (?, ?)";
    private static final String SQL_DIRECTOR = "INSERT INTO director (director_id, name) VALUES (?, ?)";

    // Statements for the join tables
    private static final String SQL_MOVIE_GENRE =
            "INSERT INTO movie_genre (movie_id, genre_id) VALUES (?, ?)";
    private static final String SQL_MOVIE_ACTOR =
            "INSERT INTO movie_actor (movie_id, actor_id) VALUES (?, ?)";
    private static final String SQL_MOVIE_DIRECTOR =
            "INSERT INTO movie_director (movie_id, director_id) VALUES (?, ?)";

    // Tables in the summary, in the order they are printed
    private static final String[] SUMMARY_TABLES = {
            "movie", "genre", "actor", "director",
            "movie_genre", "movie_actor", "movie_director"
    };

    // Single shared connection (singleton): it is not closed here
    private final Connection con;

    public MovieImporter(Connection con) {
        this.con = con;
    }

    // Empties the 7 tables and resets the AUTO_INCREMENT counters
    public void truncateAll() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            try {
                // join tables first
                st.addBatch("TRUNCATE TABLE movie_genre");
                st.addBatch("TRUNCATE TABLE movie_actor");
                st.addBatch("TRUNCATE TABLE movie_director");
                // then the main tables
                st.addBatch("TRUNCATE TABLE genre");
                st.addBatch("TRUNCATE TABLE actor");
                st.addBatch("TRUNCATE TABLE director");
                st.addBatch("TRUNCATE TABLE movie");
                st.executeBatch();
            } finally {
                st.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
        }
    }

    // Imports the whole CSV in a single transaction.
    // The connection is shared (singleton), so it is not closed here
    public void importCsv(Path csvPath) throws SQLException, IOException {
        // Disable auto-commit so everything runs as one transaction
        con.setAutoCommit(false);
        try (CsvMovieReader reader = new CsvMovieReader(csvPath);
             PreparedStatement psMovie = con.prepareStatement(SQL_MOVIE);
             PreparedStatement psGenre = con.prepareStatement(SQL_GENRE);
             PreparedStatement psActor = con.prepareStatement(SQL_ACTOR);
             PreparedStatement psDirector = con.prepareStatement(SQL_DIRECTOR);
             PreparedStatement psMovieGenre = con.prepareStatement(SQL_MOVIE_GENRE);
             PreparedStatement psMovieActor = con.prepareStatement(SQL_MOVIE_ACTOR);
             PreparedStatement psMovieDirector = con.prepareStatement(SQL_MOVIE_DIRECTOR)) {

            // name -> id of every name already added to a batch. They are local so
            // each import starts from scratch
            Map<String, Integer> genreIds = new HashMap<>();
            Map<String, Integer> actorIds = new HashMap<>();
            Map<String, Integer> directorIds = new HashMap<>();
            // Last id assigned in each table (the first one will be 1)
            int lastGenreId = 0;
            int lastActorId = 0;
            int lastDirectorId = 0;

            // The table is empty because truncateAll() is called first
            int movieId = 0;
            // Movies added to the batch and not sent yet
            int pending = 0;

            Movie m;
            // readNext() returns null when there are no rows left
            while ((m = reader.readNext()) != null) {
                // Assign the next id
                movieId++;
                // Insert the movie with our own id. Since the table starts empty and
                // the counter starts at 0, the ids stay in sync with the database
                fillMovie(psMovie, movieId, m);
                // Add the insert to the batch
                psMovie.addBatch();
                // Add the genre, actor and director rows and their join rows to their batches
                lastGenreId = addRelations(m.getGenres(), movieId, genreIds, lastGenreId,
                        psGenre, psMovieGenre);
                lastDirectorId = addRelations(m.getDirectors(), movieId, directorIds, lastDirectorId,
                        psDirector, psMovieDirector);
                lastActorId = addRelations(m.getActors(), movieId, actorIds, lastActorId,
                        psActor, psMovieActor);


                // When the batch is full, send it and reset the counter
                pending++;
                if (pending == BATCH_SIZE) {
                    // The order is required by the foreign keys: first the main
                    // tables, then the join tables that reference them
                    executeBatches(psMovie, psGenre, psActor, psDirector,
                            psMovieGenre, psMovieActor, psMovieDirector);
                    pending = 0;
                }
            }
            // Send the remaining rows that did not fill a whole batch,
            // in the same order required by the foreign keys
            executeBatches(psMovie, psGenre, psActor, psDirector,
                    psMovieGenre, psMovieActor, psMovieDirector);

            con.commit();
        } catch (Exception e) {
            // If anything fails, roll back the whole import
            con.rollback();
            throw e;
        } finally {
            // Restore auto-commit
            con.setAutoCommit(true);
        }
    }

    // For each name (genre, actor or director): if it is new, assign it the next id,
    // store it in the map and add it to the catalog batch. In every case, add the
    // (movie_id, id) relation to the join table batch.
    // Returns the last assigned id, which the caller keeps in its counter
    private int addRelations(Set<String> names, int movieId, Map<String, Integer> ids,
            int lastId, PreparedStatement psCatalog, PreparedStatement psJoin) throws SQLException {
        for (String name : names) {
            Integer id = ids.get(name);
            if (id == null) {
                lastId++;
                id = lastId;
                ids.put(name, id);
                psCatalog.setInt(1, id);
                psCatalog.setString(2, name);
                psCatalog.addBatch();
            }
            psJoin.setInt(1, movieId);
            psJoin.setInt(2, id);
            psJoin.addBatch();
        }
        return lastId;
    }

    // Sets the 12 parameters of the movie INSERT
    private void fillMovie(PreparedStatement ps, int movieId, Movie m) throws SQLException {
        ps.setInt(1, movieId);
        ps.setString(2, m.getImdbCode());
        ps.setString(3, m.getTitle());
        ps.setString(4, m.getOriginalTitle());
        ps.setInt(5, m.getReleaseYear());
        ps.setInt(6, m.getDuration());
        setTextOrNull(ps, 7, m.getCountry());
        setTextOrNull(ps, 8, m.getLanguage());
        setTextOrNull(ps, 9, m.getDescription());
        ps.setBigDecimal(10, m.getAvgVote());
        ps.setInt(11, m.getVotes());
        ps.setBigDecimal(12, m.getBudget());
    }

    private static void setTextOrNull(PreparedStatement ps, int n, String value) throws SQLException {
        if (value == null) {
            ps.setNull(n, Types.VARCHAR);
        } else {
            ps.setString(n, value);
        }
    }

    // Sends the accumulated batches to the database in the order received:
    // first the main tables (movie, genre, actor, director), then the join tables
    private void executeBatches(PreparedStatement... statements) throws SQLException {
        for (PreparedStatement ps : statements) {
            ps.executeBatch();
        }
    }

    // Prints the row count of each table. A table name cannot be a parameter (?)
    // of a PreparedStatement, so a Statement is used with a fixed list of names
    // (they never come from the user, so there is no injection risk)
    public void printSummary() throws SQLException {
        try (Statement st = con.createStatement()) {
            for (String table : SUMMARY_TABLES) {
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    rs.next();
                    System.out.println("  " + table + ": " + rs.getLong(1));
                }
            }
        }
    }
}

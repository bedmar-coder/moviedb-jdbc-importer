package io.github.bedmarcoder.moviedb;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class MovieQueries {

    // Maximum rows for the queries that can return many
    private static final int LIMIT = 10;

    // Shared connection (singleton): it is not closed here
    private final Connection con;

    // 1. Counts the movies of a genre between two years
    private static final String SQL_GENRE_BETWEEN_YEARS =
            "SELECT COUNT(*) FROM movie m "
            + "JOIN movie_genre mg ON mg.movie_id = m.movie_id "
            + "JOIN genre g ON g.genre_id = mg.genre_id "
            + "WHERE g.name = ? AND m.release_year BETWEEN ? AND ?";

    // 2. Full details of the movies whose title contains a text.
    // LEFT JOIN: a plain JOIN would drop movies with no actors, directors or
    // genres; with LEFT JOIN they are still returned (with NULL).
    //
    // DISTINCT: the three JOINs multiply each other (2 genres x 2 directors
    // x 15 actors = 60 rows per movie), so each genre would appear 30 times,
    // each director 30 and each actor 4. DISTINCT keeps every name once
    private static final String SQL_MOVIES_BY_TITLE =
            "SELECT m.imdb_code, m.title, m.original_title, m.release_year, m.duration, "
            + "m.country, m.language, m.avg_vote, m.votes, m.budget, m.description, "
            + "GROUP_CONCAT(DISTINCT g.name ORDER BY g.name SEPARATOR ', ') AS genres, "
            + "GROUP_CONCAT(DISTINCT d.name ORDER BY d.name SEPARATOR ', ') AS directors, "
            + "GROUP_CONCAT(DISTINCT a.name ORDER BY a.name SEPARATOR ', ') AS actors "
            + "FROM movie m "
            + "LEFT JOIN movie_genre mg ON mg.movie_id = m.movie_id "
            + "LEFT JOIN genre g ON g.genre_id = mg.genre_id "
            + "LEFT JOIN movie_director md ON md.movie_id = m.movie_id "
            + "LEFT JOIN director d ON d.director_id = md.director_id "
            + "LEFT JOIN movie_actor ma ON ma.movie_id = m.movie_id "
            + "LEFT JOIN actor a ON a.actor_id = ma.actor_id "
            + "WHERE m.title LIKE ? "
            + "GROUP BY m.movie_id "
            + "ORDER BY m.release_year, m.title "
            + "LIMIT ?";

    // 3. Directors with the most movies
    private static final String SQL_PROLIFIC_DIRECTORS =
            "SELECT d.name, COUNT(*) AS movie_count "
            + "FROM director d "
            + "JOIN movie_director md ON md.director_id = d.director_id "
            + "GROUP BY d.director_id, d.name "
            + "ORDER BY movie_count DESC, d.name ASC "
            + "LIMIT ?";

    // 4. Movies in which two given actors appear together.
    // movie_actor is joined twice (ma1 and ma2): each alias is a different
    // row of the table, one for each actor of the same movie
    private static final String SQL_ACTOR_PAIR =
            "SELECT m.title, m.release_year "
            + "FROM movie m "
            + "JOIN movie_actor ma1 ON ma1.movie_id = m.movie_id "
            + "JOIN actor a1 ON a1.actor_id = ma1.actor_id "
            + "JOIN movie_actor ma2 ON ma2.movie_id = m.movie_id "
            + "JOIN actor a2 ON a2.actor_id = ma2.actor_id "
            + "WHERE a1.name = ? AND a2.name = ? "
            + "ORDER BY m.release_year, m.title "
            + "LIMIT ?";

    // 5. Best movies of a country with a minimum number of votes.
    // votes DESC breaks ties between movies with the same rating
    private static final String SQL_BEST_BY_COUNTRY =
            "SELECT m.title, m.release_year, m.avg_vote, m.votes, "
            + "GROUP_CONCAT(d.name ORDER BY d.name SEPARATOR ', ') AS directors "
            + "FROM movie m "
            + "LEFT JOIN movie_director md ON md.movie_id = m.movie_id "
            + "LEFT JOIN director d ON d.director_id = md.director_id "
            + "WHERE m.country LIKE ? AND m.votes >= ? "
            + "GROUP BY m.movie_id "
            + "ORDER BY m.avg_vote DESC, m.votes DESC "
            + "LIMIT ?";

    public MovieQueries(Connection con) {
        this.con = con;
    }

    public void genreBetweenYears(String genre, int fromYear, int toYear) throws SQLException {
        List<String> lines = new ArrayList<>();
        long start;
        long end;

        try (PreparedStatement ps = con.prepareStatement(SQL_GENRE_BETWEEN_YEARS)) {
            ps.setString(1, genre);
            ps.setInt(2, fromYear);
            ps.setInt(3, toYear);

            start = System.nanoTime();
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    lines.add("Total movies: " + rs.getInt(1));
                }
            }
            end = System.nanoTime();
        }

        print("1. Sci-Fi movies from the 90s", lines, start, end);
    }

    public void moviesByTitle(String text) throws SQLException {
        List<String> lines = new ArrayList<>();
        int total = 0;
        long start;
        long end;

        try (PreparedStatement ps = con.prepareStatement(SQL_MOVIES_BY_TITLE)) {
            ps.setString(1, "%" + text + "%");
            ps.setInt(2, LIMIT);

            start = System.nanoTime();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    total++;
                    lines.add(rs.getString("imdb_code") + " - " + rs.getString("title")
                            + " (" + rs.getInt("release_year") + ")");
                    lines.add("  Original title: " + rs.getString("original_title"));
                    lines.add("  Duration: " + rs.getInt("duration") + " min"
                            + " | Country: " + text(rs.getString("country"))
                            + " | Language: " + text(rs.getString("language")));
                    lines.add("  Rating: " + rs.getBigDecimal("avg_vote").toPlainString()
                            + " (" + rs.getInt("votes") + " votes)"
                            + " | Budget: " + rs.getBigDecimal("budget").toPlainString() + " $");
                    lines.add("  Genres: " + text(rs.getString("genres")));
                    lines.add("  Directors: " + text(rs.getString("directors")));
                    lines.add("  Actors: " + text(rs.getString("actors")));
                    lines.add("  Description: " + text(rs.getString("description")));
                }
            }
            end = System.nanoTime();
        }

        lines.add("Total movies: " + total);
        print("2. Matrix movies", lines, start, end);
    }

    public void prolificDirectors(int limit) throws SQLException {
        List<String> lines = new ArrayList<>();
        long start;
        long end;

        try (PreparedStatement ps = con.prepareStatement(SQL_PROLIFIC_DIRECTORS)) {
            ps.setInt(1, limit);

            start = System.nanoTime();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lines.add("  " + text(rs.getString("name")) + ": "
                            + rs.getInt("movie_count") + " movies");
                }
            }
            end = System.nanoTime();
        }

        print("3. Most prolific directors", lines, start, end);
    }

    public void actorPair(String actor1, String actor2) throws SQLException {
        List<String> lines = new ArrayList<>();
        int total = 0;
        long start;
        long end;

        try (PreparedStatement ps = con.prepareStatement(SQL_ACTOR_PAIR)) {
            ps.setString(1, actor1);
            ps.setString(2, actor2);
            ps.setInt(3, LIMIT);

            start = System.nanoTime();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    total++;
                    lines.add("  " + rs.getInt("release_year") + " - " + rs.getString("title"));
                }
            }
            end = System.nanoTime();
        }

        lines.add("Total movies: " + total);
        print("4. Actor pair: " + actor1 + " and " + actor2, lines, start, end);
    }

    public void bestByCountry(String country, int minVotes, int limit) throws SQLException {
        List<String> lines = new ArrayList<>();
        long start;
        long end;

        try (PreparedStatement ps = con.prepareStatement(SQL_BEST_BY_COUNTRY)) {
            ps.setString(1, "%" + country + "%");
            ps.setInt(2, minVotes);
            ps.setInt(3, limit);

            start = System.nanoTime();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lines.add("  " + rs.getString("title") + " (" + rs.getInt("release_year") + ")"
                            + " | " + rs.getBigDecimal("avg_vote").toPlainString()
                            + " (" + rs.getInt("votes") + " votes)"
                            + " | Directors: " + text(rs.getString("directors")));
                }
            }
            end = System.nanoTime();
        }

        print("5. Best Spanish movies", lines, start, end);
    }

    // Prints the title, the result lines and the elapsed time
    // (called after the timer has already been stopped)
    private void print(String title, List<String> lines, long start, long end) {
        System.out.println("=== " + title + " ===");
        for (String line : lines) {
            System.out.println(line);
        }
        System.out.printf("Query time: %.2f ms%n", (end - start) / 1_000_000.0);
        System.out.println();
    }

    // A NULL text or list from the database is shown as "-"
    private static String text(String value) {
        if (value == null) {
            return "-";
        }
        return value;
    }
}
